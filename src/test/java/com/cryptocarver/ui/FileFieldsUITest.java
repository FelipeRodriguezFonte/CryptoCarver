package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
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

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A file goes in a field as the operation reads it, and a whole document stays a file: the field only names it. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class FileFieldsUITest {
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

    /** Everything that comes in a file can be opened from one. */
    @Test
    void everyFieldOfTheCatalogueTakesAFile() throws Exception {
        java.util.Set<String> missing = new java.util.TreeSet<>(FileFields.catalogue());
        for (com.cryptocarver.model.OperationDescriptor operation : com.cryptocarver.model.OperationRegistry.getInstance().getAll()) {
            fx(() -> { controller.navigateToModule(operation.getTitle()); return null; });
            fx(() -> {
                MainAction.visit(node("contentContainer"), node -> {
                    if (node instanceof TextInputControl field && field.getProperties().containsKey("cryptocarver.fileField")) missing.remove(field.getId());
                });
                return null;
            });
            if (missing.isEmpty()) break;
        }
        assertEquals(java.util.Set.of(), missing);
    }

    @ParameterizedTest
    @CsvSource({"Parse Certificate, certInputArea", "Certificate Chain, chainInputArea", "Validate Certificate, valCertInput",
            "eIDAS Certificate Profiles, eidasCertArea", "Compare Certificates, certCompareLeftArea"})
    void aBinaryCertificateGivesTheSameAsItsPem(String page, String input) throws Exception {
        open(page);
        example();
        String pem = fx(() -> field(input).getText()).strip();
        run();
        String expected = fx(this::result);
        assertFalse(expected.isBlank());
        Path file = Files.write(temporaryDirectory.resolve("one.cer"), der(pem));
        if (pem.indexOf("BEGIN CERT") != pem.lastIndexOf("BEGIN CERT")) Files.writeString(file, pem.replace("\n", "\r\n"));
        fx(() -> { field(input).clear(); return null; });
        openFile(input, file);
        assertEquals(pem.replaceAll("\\s", ""), fx(() -> field(input).getText()).replaceAll("\\s", ""));
        run();
        assertEquals(expected, fx(this::result));
    }

    @Test
    void asn1KnowsHowTheFileIsWritten() throws Exception {
        open("Decode ASN.1");
        byte[] der = {0x30, 0x03, 0x02, 0x01, 0x05};
        fx(() -> { this.<String>list("asn1InputFormatCombo").setValue("Base64"); return null; });
        openFile("asn1InputArea", Files.write(temporaryDirectory.resolve("one.der"), der));
        assertEquals("Hexadecimal", fx(() -> this.<String>list("asn1InputFormatCombo").getValue()));
        assertEquals("3003020105", fx(() -> field("asn1InputArea").getText()));
        openFile("asn1InputArea", Files.writeString(temporaryDirectory.resolve("one.pem"), "-----BEGIN X-----\nMAMCAQU=\n-----END X-----\n"));
        assertEquals("Base64 (PEM)", fx(() -> this.<String>list("asn1InputFormatCombo").getValue()));
    }

    /** The document is validated from its own bytes, without going through the field. */
    @Test
    void aSignedDocumentIsValidatedFromItsFile() throws Exception {
        open("AdES Validation");
        example();
        byte[] document = Base64.getMimeDecoder().decode(fx(() -> field("adesDocumentArea").getText()));
        String name = fx(() -> field("adesFileNameField").getText());
        run();
        String expected = fx(this::result);
        clear();
        openFile("adesDocumentArea", Files.write(temporaryDirectory.resolve(name), document));
        fx(() -> {
            assertFalse(field("adesDocumentArea").isEditable());
            assertTrue(field("adesDocumentArea").getText().startsWith(name));
            assertEquals(name, field("adesFileNameField").getText());
            assertArrayEquals(document, FileFields.bytesOf(field("adesDocumentArea")));
            return null;
        });
        run();
        assertEquals(expected, fx(this::result));
        clear();
        fx(() -> {
            assertNull(FileFields.documentOf(field("adesDocumentArea")));
            assertTrue(field("adesDocumentArea").isEditable());
            return null;
        });
        undo();
        assertArrayEquals(document, fx(() -> FileFields.bytesOf(field("adesDocumentArea"))));
        example();
        fx(() -> {
            assertNull(FileFields.documentOf(field("adesDocumentArea")), "The example is what is validated now");
            assertTrue(field("adesDocumentArea").isEditable());
            return null;
        });
    }

    @Test
    void aTrustedListIsReadFromItsFile() throws Exception {
        open("Trusted List");
        example();
        String xml = fx(() -> field("trustedListXmlArea").getText());
        run();
        String expected = fx(this::result);
        fx(() -> { field("trustedListXmlArea").clear(); return null; });
        openFile("trustedListXmlArea", Files.writeString(temporaryDirectory.resolve("list.xml"), xml));
        run();
        assertEquals(expected, fx(this::result));
        fx(() -> {
            Button remove = button("trustedListXmlArea");
            assertEquals(I18nService.getInstance().text("file.putAway"), remove.getText());
            remove.fire();
            assertEquals("", field("trustedListXmlArea").getText());
            assertTrue(field("trustedListXmlArea").isEditable());
            return null;
        });
    }

    @Test
    void whatDoesNotFitLeavesTheFieldAsItWas() throws Exception {
        open("CMS/PKCS#7 Operations");
        Path windows = Files.writeString(temporaryDirectory.resolve("windows.txt"), "one\r\ntwo");
        Path picture = Files.write(temporaryDirectory.resolve("one.png"), new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
        fx(() -> {
            field("cmsVerifyDataArea").setText("before");
            assertFalse(FileFields.open(field("cmsVerifyDataArea"), windows.toFile()));
            assertEquals("before", field("cmsVerifyDataArea").getText());
            assertTrue(problem("cmsVerifyDataArea").contains("windows.txt"));
            field("cmsVerifyDataArea").setText("after");
            assertEquals("", problem("cmsVerifyDataArea"));
            field("cmsSignCertArea").setText("before");
            assertFalse(FileFields.open(field("cmsSignCertArea"), picture.toFile()));
            assertFalse(FileFields.open(field("cmsSignCertArea"), temporaryDirectory.toFile()));
            assertEquals("before", field("cmsSignCertArea").getText());
            return null;
        });
    }

    /** As what is written by hand. */
    @Test
    void openingAFileCanBeUndoneInTheField() throws Exception {
        open("Parse Certificate");
        fx(() -> { field("certInputArea").setText(""); field("certInputArea").appendText("mine"); return null; });
        openFile("certInputArea", Files.writeString(temporaryDirectory.resolve("any.pem"), "another"));
        fx(() -> {
            assertEquals("another", field("certInputArea").getText());
            field("certInputArea").undo();
            assertEquals("mine", field("certInputArea").getText());
            return null;
        });
    }

    // ------------------------------------------------------------------------------------------------

    private void openFile(String id, Path file) throws Exception {
        assertTrue(fx(() -> FileFields.open(field(id), file.toFile())), fx(() -> problem(id)));
        settle();
    }

    private Button button(String id) {
        return (Button) ShownNodes.first(field(id).getParent(), node -> node.getStyleClass().contains("open-file-button"));
    }

    private String problem(String id) {
        List<Node> under = field(id).getParent().getChildrenUnmodifiable();
        return ((javafx.scene.control.Label) under.get(under.size() - 1)).getText();
    }

    private static byte[] der(String pem) {
        return Base64.getMimeDecoder().decode(pem.substring(pem.indexOf('\n'), pem.indexOf("-----END")));
    }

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

    private boolean offered() {
        try {
            return ((PageUndoOffer) value(controller, "pageUndo")).isOpen();
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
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
