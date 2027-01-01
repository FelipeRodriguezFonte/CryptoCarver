package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TitledPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Clearing a page touches that page alone, and what was on it can be had back whole: an operation must never read half of it. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class PageUndoUITest {
    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;
    private Stage stage;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); latch.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
    }

    @BeforeEach
    void openShell() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            stage = new Stage();
            stage.setScene(new Scene(root, 1400, 868));
            stage.show();
            return null;
        });
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            stage.close();
            return null;
        });
        AppSettings.resetInstanceForTesting();
    }

    @ParameterizedTest
    @CsvSource({
            "CVV Operations, Clear PIN Blocks",
            "EMV Operations, EMV TLV Inspector",
            "Encrypt SOAP Body (WSS), Verify SOAP (WSS)",
            "Sign XML (XAdES), Verify XML (XAdES)",
            "JWE (Encrypted), JWT (Signed)",
            "COSE_Mac0, COSE_Sign1",
            "SD-JWT VC, CBOR Inspector",
            "TR-31 Key Blocks, RSA Key Exchange",
            "TR-34 Key Distribution, TR-31 Key Blocks",
            "Hashing, Manual Conversion"})
    void clearingAPageLeavesTheOthersAsTheyWere(String other, String cleared) throws Exception {
        open(other);
        Map<TextInputControl, String> kept = fx(this::fill);
        open(cleared);
        Map<TextInputControl, String> gone = fx(this::fill);
        assertFalse(kept.isEmpty());
        assertFalse(gone.isEmpty());
        fx(() -> { kept.keySet().forEach(field -> assertFalse(gone.containsKey(field), field.getId())); return null; });
        clear();
        fx(() -> {
            gone.forEach((field, text) -> assertEquals(PageTools.initialText(field), field.getText(), field.getId()));
            kept.forEach((field, text) -> assertEquals(text, field.getText(), field.getId()));
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"TR-31 Key Blocks", "RSA Key Exchange", "TR-34 Key Distribution", "Decode ASN.1"})
    void clearingATabLeavesTheOtherTabs(String page) throws Exception {
        open(page);
        TabPane tabs = fx(() -> (TabPane) ShownNodes.first(node("contentContainer"), TabPane.class::isInstance));
        fx(() -> { tabs.getSelectionModel().select(1); return null; });
        Map<TextInputControl, String> kept = fx(this::fill);
        fx(() -> { tabs.getSelectionModel().select(0); return null; });
        Map<TextInputControl, String> gone = fx(this::fill);
        clear();
        fx(() -> {
            kept.keySet().removeAll(gone.keySet());
            assertFalse(kept.isEmpty());
            gone.forEach((field, text) -> assertEquals(PageTools.initialText(field), field.getText(), field.getId()));
            kept.forEach((field, text) -> assertEquals(text, field.getText(), field.getId()));
            return null;
        });
    }

    /** What an option hides is of the page too: a key that nobody sees would go on being used. */
    @Test
    void clearingAPageAlsoReachesWhatItsOptionsHide() throws Exception {
        open("PAdES PDF Signatures");
        fx(() -> {
            TextInputControl user = field("padesVisibleTextField");
            assertNull(ShownNodes.first(node("contentContainer"), shown -> shown == user));
            user.setText("another one");
            return null;
        });
        clear();
        fx(() -> { assertEquals("Signed with CryptoCarver laboratory", field("padesVisibleTextField").getText()); return null; });
    }

    /** These pages work out their result by themselves, shortly after their data changes. */
    private static final List<String> RESULT_FOLLOWS_TYPING = List.of("Hashing", "Manual Conversion");

    /** The same operation, with what undoing gave back, has to give the same. */
    @ParameterizedTest
    @ValueSource(strings = {"CVV Operations", "DUKPT TDES / AES", "Message Authentication Codes", "Key Derivation (KDF)",
            "AES Key Wrap", "Hashing", "Manual Conversion", "Clear PIN Blocks", "Thales Variant LMK"})
    void theOperationGivesTheSameOnceItsDataIsBack(String page) throws Exception {
        open(page);
        example();
        run();
        String first = fx(this::result);
        assertFalse(first.isBlank());
        Map<Node, Object> given = fx(this::given);
        clear();
        assertNotEquals(given, fx(this::given));
        assertEquals("", fx(this::result));
        undo();
        backAre(given);
        if (RESULT_FOLLOWS_TYPING.contains(page)) {
            for (int wait = 0; wait < 100 && fx(this::result).isBlank(); wait++) Thread.sleep(20);
            assertEquals(first, fx(this::result), "It is worked out again from the data that is back");
        } else {
            assertEquals("", fx(this::result), "Nobody worked it out from what is on screen again");
        }
        run();
        assertEquals(first, fx(this::result));
    }

    @Test
    void theExampleGivesBackWhatItReplaced() throws Exception {
        open("CVV Operations");
        fx(() -> { assertNull(notice()); return null; });
        example();
        fx(() -> { assertNull(notice(), "There was nothing to lose"); return null; });
        fx(() -> {
            this.<String>list("cvvTypeCombo").getSelectionModel().selectLast();
            field("panFieldCvv").setText("4000001234567899");
            return null;
        });
        Map<Node, Object> given = fx(this::given);
        example();
        assertNotEquals(given, fx(this::given));
        undo();
        backAre(given);
    }

    @Test
    void theShortcutAndTheMenuUndoItToo() throws Exception {
        open("CVV Operations");
        example();
        Map<Node, Object> given = fx(this::given);
        MenuItem undo = fx(() -> ((javafx.scene.control.Menu) value(controller, "editMenu")).getItems().get(0));
        clear();
        fx(() -> {
            Node from = node("clearPageButton").isVisible() ? node("clearPageButton") : field("panFieldCvv");
            from.requestFocus();
            from.fireEvent(pressed(KeyCode.Z));
            return null;
        });
        backAre(given);
        clear();
        fx(() -> {
            assertTrue(((NativeTextEditMenuItem) undo).canPerform());
            undo.fire();
            assertFalse(((NativeTextEditMenuItem) undo).canPerform());
            return null;
        });
        backAre(given);
    }

    /** The field keeps its own shortcut for what was written in it after clearing. */
    @Test
    void writingInAFieldKeepsItsOwnUndo() throws Exception {
        open("CVV Operations");
        example();
        clear();
        fx(() -> {
            TextInputControl pan = field("panFieldCvv");
            pan.requestFocus();
            pan.replaceText(0, 0, "4");
            pan.appendText("5");
            assertTrue(pan.isUndoable());
            pan.fireEvent(pressed(KeyCode.Z));
            assertTrue(field("cvkAField").getText().isBlank());
            assertTrue(noticeIsShown());
            return null;
        });
    }

    @Test
    void goingOnWithSomethingElseEndsIt() throws Exception {
        open("CVV Operations");
        example();
        clear();
        assertTrue(fx(this::noticeIsShown));
        open("Clear PIN Blocks");
        assertFalse(fx(this::offered));
        open("CVV Operations");
        example();
        clear();
        assertTrue(fx(this::offered));
        fx(() -> { MainAction.find(node("cipherActionDock"), node("contentContainer")).orElseThrow().fire(); return null; });
        assertFalse(fx(this::offered), "The result that comes now is of what is on screen");
    }

    /** What was signed is kept beside the cryptogram to check it: it goes with its page, and only with it. */
    @Test
    void theCryptogramCanBeCheckedUntilItsOwnPageIsCleared() throws Exception {
        open("EMV Operations");
        Object emv = fx(() -> value(controller, "emvContainerController"));
        TitledPane cryptogram = fx(() -> (TitledPane) paneOf((Node) value(emv, "arqcResultArea")));
        Accordion pages = fx(() -> AccordionDefaults.find((Node) value(emv, "emvContainer")));
        fx(() -> { pages.setExpandedPane(cryptogram); return null; });
        example();
        fx(() -> { ((EMVController) emv).handleGenerateARQC(); return null; });
        String arqc = fx(() -> ((TextInputControl) value(emv, "arqcResultArea")).getText());
        assertFalse(arqc.isBlank());
        open("EMV TLV Inspector");
        clear();
        fx(() -> {
            assertEquals(arqc, ((TextInputControl) value(emv, "arqcResultArea")).getText());
            ((EMVController) emv).handleVerifyARQC();
            assertTrue(((TextInputControl) value(emv, "arqcResultArea")).getText().contains("ARQC IS VALID"));
            pages.setExpandedPane(cryptogram);
            return null;
        });
        settle();
        clear();
        fx(() -> {
            ((EMVController) emv).handleVerifyARQC();
            assertEquals("", ((TextInputControl) value(emv, "arqcResultArea")).getText());
            return null;
        });
    }

    private static Node paneOf(Node node) {
        Node pane = node;
        while (!(pane instanceof TitledPane)) pane = pane.getParent();
        return pane;
    }

    /** These pages keep files and keys that their fields only name. */
    @Test
    void theFilesAndKeysThatNoFieldHoldsComeBackToo() throws Exception {
        List<File> evidence = List.of(temporaryDirectory.resolve("a.crl").toFile());
        open("PAdES PDF Signatures");
        Object pades = certificates("padesContainerController");
        keep(pades, "padesCrlEvidence", evidence, "padesCrlEvidenceField");
        open("ASiC-S Containers");
        Object asic = certificates("asicContainerController");
        keep(asic, "asicRevocationFiles", evidence, "asicRevocationFilesField");
    }

    private void keep(Object page, String state, List<File> files, String named) throws Exception {
        fx(() -> { set(page, state, files); field(named).setText("1 file"); return null; });
        clear();
        fx(() -> {
            assertEquals(List.of(), value(page, state));
            assertEquals("", field(named).getText());
            return null;
        });
        undo();
        fx(() -> {
            assertEquals(files, value(page, state));
            assertEquals("1 file", field(named).getText());
            return null;
        });
    }

    @Test
    void theCmsInspectorReadsTheExampleAndNotTheFileLoadedBefore() throws Exception {
        open("CMS Inspector");
        Object page = certificates("cmsInspectorController");
        byte[] file = "a file".getBytes(StandardCharsets.UTF_8);
        fx(() -> {
            set(page, "cmsFileBytes", file);
            ((Label) value(page, "cmsFilePathLabel")).setText("one.p7m");
            TextInputControl input = (TextInputControl) value(page, "cmsInputArea");
            input.setText("one.p7m loaded (6 bytes)");
            input.setEditable(false);
            return null;
        });
        example();
        fx(() -> {
            assertNull(value(page, "cmsFileBytes"));
            assertTrue(((TextInputControl) value(page, "cmsInputArea")).isEditable());
            return null;
        });
        undo();
        theFileIsBack(page, file);
        clear();
        fx(() -> { assertNull(value(page, "cmsFileBytes")); return null; });
        undo();
        theFileIsBack(page, file);
    }

    private void theFileIsBack(Object page, byte[] file) throws Exception {
        fx(() -> {
            assertArrayEquals(file, (byte[]) value(page, "cmsFileBytes"));
            TextInputControl input = (TextInputControl) value(page, "cmsInputArea");
            assertEquals("one.p7m loaded (6 bytes)", input.getText());
            assertFalse(input.isEditable());
            assertEquals("one.p7m", ((Label) value(page, "cmsFilePathLabel")).getText());
            return null;
        });
    }

    @Test
    void theExampleGivesBackTheKeysItReplaced() throws Exception {
        open("PQC Sign/Verify");
        PostQuantumController page = (PostQuantumController) fx(() -> value(controller, "postQuantumContainerController"));
        example();
        var publicKey = fx(page::getCurrentPublicKey);
        var privateKey = fx(page::getCurrentPrivateKey);
        fx(() -> { field("pqcSignInputArea").setText("mine"); return null; });
        example();
        assertNotEquals(publicKey, fx(page::getCurrentPublicKey));
        undo();
        assertSame(publicKey, fx(page::getCurrentPublicKey));
        assertSame(privateKey, fx(page::getCurrentPrivateKey));
        assertEquals("mine", fx(() -> field("pqcSignInputArea").getText()));
    }

    /** An operation would go on without what its page proposes, also in what an option hides. */
    @ParameterizedTest
    @CsvSource({"Hashing, hashOutputLengthField", "Key Derivation (KDF), kdfIterationsField",
            "Message Authentication Codes, authMacNonceField", "mdoc / mDL, mdocDocTypeField",
            "AdES Validation, adesFileNameField", "SCA / OpenID4VP, scaCredentialIdsField",
            "CMS/PKCS#7 Operations, cmsCadesTsaUrlField"})
    void whatThePageProposesIsThereAgain(String page, String proposed) throws Exception {
        open(page);
        String first = fx(() -> field(proposed).getText());
        fx(() -> { field(proposed).setText("77"); return null; });
        clear();
        assertEquals(first, fx(() -> field(proposed).getText()));
        undo();
        assertEquals("77", fx(() -> field(proposed).getText()));
    }

    /** They have a button of their own to be forgotten. */
    @Test
    void clearingOpenPgpKeepsItsKeys() throws Exception {
        open("OpenPGP (GPG Compatible)");
        TabPane tabs = fx(() -> (TabPane) ShownNodes.first(node("contentContainer"), TabPane.class::isInstance));
        List<String> keys = List.of("openPgpPublicKeyArea", "openPgpSecretKeyArea", "openPgpPassphraseField");
        fx(() -> {
            for (String key : keys) field(key).setText("the " + key);
            field("openPgpInputArea").setText("a message");
            field("openPgpOutputArea").setText("a result");
            return null;
        });
        clear();
        fx(() -> {
            for (String key : keys) assertEquals("the " + key, field(key).getText());
            assertEquals("a message", field("openPgpInputArea").getText(), "It is in another tab");
            assertEquals("", field("openPgpOutputArea").getText());
            tabs.getSelectionModel().select(1);
            return null;
        });
        settle();
        clear();
        fx(() -> {
            for (String key : keys) assertEquals("the " + key, field(key).getText());
            assertEquals("", field("openPgpInputArea").getText());
            return null;
        });
    }

    @Test
    void aGeneratedKeyIsNotLost() throws Exception {
        open("RSA Key Generation");
        run();
        for (int wait = 0; wait < 200 && fx(() -> field("rsaPrivateKeyArea").getText()).isBlank(); wait++) Thread.sleep(50);
        String key = fx(() -> field("rsaPrivateKeyArea").getText());
        assertFalse(key.isBlank());
        clear();
        assertEquals("", fx(() -> field("rsaPrivateKeyArea").getText()));
        undo();
        assertEquals(key, fx(() -> field("rsaPrivateKeyArea").getText()));
    }

    // ------------------------------------------------------------------------------------------------

    private void open(String page) throws Exception {
        fx(() -> { controller.navigateToModule(page); return null; });
        settle();
    }

    private void settle() throws Exception {
        for (int turn = 0; turn < 3; turn++) fx(() -> { root.applyCss(); root.layout(); return null; });
    }

    /** Some of the material of the examples is made aside. */
    private void example() throws Exception {
        Button example = (Button) fx(() -> node("examplePageButton"));
        fx(() -> { example.fire(); return null; });
        for (int wait = 0; wait < 600 && fx(example::isDisabled); wait++) Thread.sleep(50);
        assertFalse(fx(example::isDisabled));
        settle();
    }

    private void clear() throws Exception {
        fx(() -> {
            Button own = (Button) ShownNodes.first(node("pageToolsDock"), node -> node.getStyleClass().contains(PageTools.CLEARS_STYLE_CLASS));
            (own == null ? (Button) node("clearPageButton") : own).fire();
            return null;
        });
        settle();
    }

    private void undo() throws Exception {
        fx(() -> {
            Node notice = notice();
            assertTrue(notice != null, "Nothing is offered");
            ((Button) ((HBox) notice).getChildren().get(1)).fire();
            return null;
        });
        settle();
    }

    private void run() throws Exception {
        fx(() -> { MainAction.find(node("cipherActionDock"), node("contentContainer")).orElseThrow().fire(); return null; });
        for (int wait = 0; wait < 100 && fx(this::result).isBlank(); wait++) Thread.sleep(20);
        settle();
    }

    private String result() {
        ResultCard card = ResultCard.findShown(node("contentContainer"));
        return card == null ? "" : card.getOutput().getText();
    }

    /** The notice that leaves fades out first, and is not one that can still be used. */
    private Node notice() {
        List<Node> notices = new ArrayList<>(root.getScene().getRoot().lookupAll(".cc-toast"));
        return notices.isEmpty() || !offered() ? null : notices.get(notices.size() - 1);
    }

    private boolean noticeIsShown() { return notice() != null; }

    private boolean offered() {
        try {
            return ((PageUndoOffer) value(controller, "pageUndo")).isOpen();
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    /** Writes something in every field that can be written in, each one its own. */
    private Map<TextInputControl, String> fill() {
        List<TextInputControl> fields = new ArrayList<>();
        ShownNodes.visit(node("contentContainer"), node -> {
            if (node instanceof TextInputControl field && field.isEditable() && !field.isDisabled() && !field.textProperty().isBound()
                    && !(field.getParent() instanceof ComboBoxBase<?>) && !(field.getParent() instanceof Spinner<?>)) fields.add(field);
        });
        for (int at = 0; at < fields.size(); at++) fields.get(at).setText("AB" + (10 + at));
        Map<TextInputControl, String> written = new LinkedHashMap<>();
        for (TextInputControl field : fields) written.put(field, field.getText());
        return written;
    }

    /** What the page on screen was given: fields, lists and boxes. */
    private Map<Node, Object> given() {
        Map<Node, Object> given = new LinkedHashMap<>();
        ShownNodes.visitPage(node("contentContainer"), node -> {
            if (node instanceof TextInputControl field && field.isEditable()) given.put(field, field.getText());
            else if (node instanceof ComboBox<?> list) given.put(list, String.valueOf(list.getValue()));
            else if (node instanceof CheckBox check) given.put(check, check.isSelected());
        });
        return given;
    }

    private Object certificates(String module) throws Exception {
        return fx(() -> value(value(controller, "certificatesContainerController"), module));
    }

    private void backAre(Map<Node, Object> given) throws Exception {
        List<String> different = new ArrayList<>();
        fx(this::given).forEach((node, now) -> {
            if (!now.equals(given.get(node))) different.add(node.getId() + ": " + given.get(node) + " -> " + now);
        });
        assertEquals(List.of(), different);
    }

    private static KeyEvent pressed(KeyCode code) {
        boolean mac = System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("mac");
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, !mac, false, mac);
    }

    private Node node(String id) {
        Node found = root.lookup("#" + id);
        if (found != null) return found;
        Node[] inside = {null};
        MainAction.visit(root, node -> { if (id.equals(node.getId())) inside[0] = node; });
        return inside[0];
    }

    private TextInputControl field(String id) { return (TextInputControl) node(id); }

    @SuppressWarnings("unchecked")
    private <T> ComboBox<T> list(String id) { return (ComboBox<T>) node(id); }

    private static Object value(Object holder, String name) throws ReflectiveOperationException {
        Field field = holder.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(holder);
    }

    private static void set(Object holder, String name, Object value) throws ReflectiveOperationException {
        Field field = holder.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(holder, value);
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        CompletableFuture<T> answer = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                answer.complete(action.call());
            } catch (Throwable thrown) {
                answer.completeExceptionally(thrown);
            }
        });
        try {
            return answer.get(30, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException failed) {
            if (failed.getCause() instanceof AssertionError wrong) throw wrong;
            throw failed;
        }
    }
}
