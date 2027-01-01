package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every field that takes bytes says, under it, what it holds. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ByteFieldsUITest {
    /** Fields that mention hexadecimal but have their own line, or take something else as well. */
    private static final Set<String> WITHOUT_LINE = Set.of(
            // Their screens keep a badge, because the size depends on the algorithm or the format chosen.
            "symmetricKeyField", "ivField", "gcmTagField", "aadField", "authMacKeyField", "kdfSaltField",
            "signatureVerifyField",
            // Two rows of a host dump, a serial number, one to four digits of a counter.
            "compressedHexInputArea", "crlRevokeSerialField", "atcField",
            // Words to look for, which may also be bytes.
            "asn1SearchField",
            // Several formats told apart by their own screen.
            "workbenchInputArea", "cmsInputArea", "icsfInspectInputArea",
            // A whole document, which is usually opened from a file.
            "adesDocumentArea",
            // The start page says what the content is in its own answer.
            "startInputArea",
            // A PAN and its sequence number, digits only, and a cryptogram that may carry a scheme letter.
            "smPanSeqField", "thalesCryptogramField", "thalesCheckValueField", "tr31KeyLengthField");

    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;
    private final List<TextInputControl> fieldsWithLine = new ArrayList<>();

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
    void openShellInSpanish() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 1500, 900));
            stage.show();
            controller.materializeModulesForTesting();
            controller.navigateToModule("SD-JWT VC");
        });
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            if (root != null) ((Stage) root.getScene().getWindow()).close();
        });
    }

    @Test
    void everyCataloguedFieldHasItsLineAndEmptyOnesTakeNoRoom() throws Exception {
        fx(() -> {
            Map<String, List<Node>> nodes = ModuleHelpInstaller.nodesById(root);
            List<String> without = new ArrayList<>();
            for (String id : ByteFields.catalogue()) {
                boolean found = nodes.getOrDefault(id, List.of()).stream()
                        .anyMatch(node -> node instanceof TextInputControl field && ByteFields.infoOf(field) != null);
                if (!found) without.add(id);
            }
            assertEquals(List.of(), without);
            TextInputControl field = field("dukptKsnField");
            field.clear();
            assertFalse(ByteFields.infoOf(field).isManaged());
        });
    }

    @Test
    void aHexadecimalFieldCannotBeAddedWithoutItsLine() throws Exception {
        fx(() -> {
            List<String> forgotten = new ArrayList<>();
            ModuleHelpInstaller.nodesById(root).forEach((id, found) -> found.forEach(node -> {
                if (!(node instanceof TextInputControl field) || !field.isEditable()) return;
                String prompt = field.getPromptText() == null ? "" : field.getPromptText();
                if (prompt.matches("(?is).*\\b(hex|hexadecimal|bytes?)\\b.*") && ByteFields.infoOf(field) == null
                        && !WITHOUT_LINE.contains(id)) forgotten.add(id + ": " + prompt);
            }));
            assertEquals(List.of(), forgotten);
        });
    }

    /** The lines add height: with all of them showing, every button of every page and tab is still whole. */
    @Test
    void theLinesDoNotPushAnyButtonOutOfSight() throws Exception {
        Set<String> clipped = new TreeSet<>();
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            fx(() -> controller.navigateToModule(operation.getTitle()));
            settle();
            List<ToggleButton> pages = new ArrayList<>();
            fx(() -> {
                collectEveryTab(operation.getTitle(), clipped);
                for (Node node : root.lookupAll(".operation-tab")) {
                    if (node instanceof ToggleButton tab && shown(tab) && !tab.isSelected()) pages.add(tab);
                }
            });
            for (ToggleButton page : pages) {
                fx(page::fire);
                settle();
                fx(() -> collectEveryTab(operation.getTitle() + " > " + page.getText(), clipped));
            }
        }
        assertEquals(Set.of(), clipped);
    }

    private void settle() throws Exception {
        for (int turn = 0; turn < 4; turn++) fx(() -> { });
    }

    private void collectEveryTab(String page, Set<String> clipped) {
        if (fillShownFields()) collectClippedButtons(page, clipped);
        for (Node node : root.lookupAll(".tab-pane")) {
            if (!(node instanceof TabPane pane) || !shown(pane) || "inspectorTabs".equals(pane.getId())) continue;
            Tab selected = pane.getSelectionModel().getSelectedItem();
            for (Tab tab : List.copyOf(pane.getTabs())) {
                pane.getSelectionModel().select(tab);
                if (fillShownFields()) collectClippedButtons(page + " / " + tab.getText(), clipped);
            }
            pane.getSelectionModel().select(selected);
        }
    }

    /** False when nothing shown has a line, so there is nothing to push. */
    private boolean fillShownFields() {
        boolean filled = false;
        for (TextInputControl field : fieldsWithLine()) {
            if (!shown(field)) continue;
            field.setText("123");
            filled = true;
        }
        if (filled) layout();
        return filled;
    }

    private List<TextInputControl> fieldsWithLine() {
        if (fieldsWithLine.isEmpty()) {
            Map<String, List<Node>> nodes = ModuleHelpInstaller.nodesById(root);
            for (String id : ByteFields.catalogue()) {
                for (Node node : nodes.getOrDefault(id, List.of())) {
                    if (node instanceof TextInputControl field) fieldsWithLine.add(field);
                }
            }
        }
        return fieldsWithLine;
    }

    private void layout() {
        for (int pass = 0; pass < 2; pass++) {
            root.applyCss();
            root.layout();
        }
    }

    private void collectClippedButtons(String page, Set<String> clipped) {
        for (Node button : root.lookupAll(".button")) {
            if (!(button instanceof Button) || !shown(button)) continue;
            Bounds bounds = button.localToScene(button.getBoundsInLocal());
            for (Node up = button.getParent(); up != null; up = up.getParent()) {
                // What a scroll pane hides can be scrolled to.
                if (up.getStyleClass().contains("viewport")) break;
                if (up.getClip() == null) continue;
                Bounds window = up.localToScene(up.getClip().getBoundsInParent());
                if (bounds.getMaxY() > window.getMaxY() + 2) {
                    clipped.add(page + ": " + ((Button) button).getText()
                            + " (" + Math.round(bounds.getMaxY() - window.getMaxY()) + " px)");
                }
            }
        }
    }

    private static boolean shown(Node node) {
        for (Node up = node; up != null; up = up.getParent()) {
            if (!up.isVisible()) return false;
        }
        return true;
    }

    @Test
    void theLineFollowsTheTextAndTheLanguage() throws Exception {
        fx(() -> {
            TextInputControl field = field("dukptKsnField");
            Label info = ByteFields.infoOf(field);
            field.setText("FFFF9876543210E00008");
            assertEquals("Hexadecimal · 10 bytes", info.getText());
            assertFalse(field.getStyleClass().contains("input-field-error"));

            field.setText("FFFF9876543210E000");
            assertEquals("Hexadecimal · 9 bytes, pero hacen falta 10 o 12", info.getText());
            assertTrue(field.getStyleClass().contains("input-field-error"));

            I18nService.getInstance().setPreference(LanguagePreference.EN);
            assertEquals("Hexadecimal · 9 bytes, but it needs 10 or 12", info.getText());
        });
    }

    @Test
    void theToolbarFormatIsTheOneTheLineReads() throws Exception {
        fx(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<String> format = (ComboBox<String>) root.lookup("#inputFormatCombo");
            assertNotNull(format);
            for (String id : List.of("cipherInputArea", "authInputArea")) {
                TextInputControl field = field(id);
                format.setValue("Hexadecimal");
                field.setText("CAFE");
                assertEquals("Hexadecimal · 2 bytes", ByteFields.infoOf(field).getText(), id);
                format.setValue("Text (UTF-8)");
                assertEquals("Texto (UTF-8) · 4 bytes", ByteFields.infoOf(field).getText(), id);
            }
        });
    }

    @Test
    void aKeyFieldSaysWhatItWasGiven() throws Exception {
        fx(() -> {
            TextInputControl field = field("jwtKeyArea");
            field.setText("-----BEGIN PRIVATE KEY-----\nMIIB");
            assertEquals("Falta la línea END del PEM", ByteFields.infoOf(field).getText());
            field.setText("{\"kty\":\"oct\",\"k\":\"AAAA\"}");
            assertEquals("JWK (oct)", ByteFields.infoOf(field).getText());
        });
    }

    @Test
    void aSecretIsReadInTheFormatThatWasChosen() throws Exception {
        fx(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<String> format = (ComboBox<String>) ModuleHelpInstaller.nodesById(root).get("jweKeyFormatCombo").get(0);
            TextInputControl field = field("jwePublicKeyArea");
            Label info = ByteFields.infoOf(field);
            field.setText("0123456789abcdef0123456789abcdef");
            format.setValue("UTF-8");
            assertEquals("Texto (UTF-8) · 32 bytes", info.getText());
            format.setValue("Hex");
            assertEquals("Hexadecimal · 16 bytes", info.getText());
            format.setValue("Base64 / Base64URL");
            assertEquals("Base64 · 24 bytes", info.getText());
            field.setText("AAECAwQFBgcICQoLDA0OD_8");
            assertEquals("Base64URL · 17 bytes", info.getText());
            // What says by itself that it is a key does not depend on how a secret would be written.
            field.setText("{\"kty\":\"oct\",\"k\":\"AAAA\"}");
            assertEquals("JWK (oct)", info.getText());
            field.setText("MCowBQYDK2VwAyEAGb9ECWmEzf6FQbrBZ9w7lshQhqowtrbLDFw4rXAxZuE=");
            assertTrue(info.getText().startsWith("Base64 · ~45"), info.getText());
        });
    }

    private TextInputControl field(String id) {
        return ModuleHelpInstaller.nodesById(root).get(id).stream()
                .filter(TextInputControl.class::isInstance).map(TextInputControl.class::cast).findFirst().orElseThrow();
    }

    private interface Action {
        void run() throws Exception;
    }

    private static void fx(Action action) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
