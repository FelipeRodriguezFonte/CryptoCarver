package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The application without the mouse, and enlarged for an audience. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
@ExtendWith(UiTestLifecycleExtension.class)
class KeyboardAndPresentationUITest {
    private static final boolean MAC = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");

    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;
    private Stage stage;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); started.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(15, TimeUnit.SECONDS));
    }

    @BeforeEach
    void openShell() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            var loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            stage = new Stage();
            stage.setScene(new Scene(root, 1600, 900));
            stage.show();
        });
        settle();
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            controller.shutdown();
            stage.close();
        });
    }

    @Test
    void theMainButtonIsPressedFromTheField() throws Exception {
        open("Hashing");
        fx(() -> {
            TextInputControl message = node("hashInputArea");
            message.setText("hola");
            message.requestFocus();
            press(message, KeyCode.ENTER, false, false);
            assertEquals("hola", message.getText(), "The keys are not typed in the field");
            assertEquals(64, this.<TextInputControl>node("hashOutputArea").getText().length());
            assertTrue(status().contains("Hash calculado"), status());
        });
        // Symmetric encryption keeps its buttons in a bar of their own, out of the page.
        open("Symmetric Ciphers");
        fx(() -> {
            this.<javafx.scene.control.ComboBox<String>>node("symmetricAlgorithmCombo").setValue("AES-128");
            this.<javafx.scene.control.ComboBox<String>>node("cipherModeCombo").setValue("ECB");
            this.<TextInputControl>node("symmetricKeyField").setText("00112233445566778899AABBCCDDEEFF");
            TextInputControl message = node("cipherInputArea");
            message.setText("hola");
            press(message, KeyCode.ENTER, false, false);
            assertEquals(32, this.<TextInputControl>node("cipherOutputArea").getText().strip().length());
        });
    }

    @Test
    void aPageWithoutMainButtonSaysSo() throws Exception {
        open("Recent Operations");
        fx(() -> {
            press(root, KeyCode.ENTER, false, false);
            assertTrue(status().contains("Esta página no tiene un botón principal que pulsar"), status());
        });
    }

    @Test
    void thePagesAreWalkedBackAndForwardWithWhatWasWrittenInThem() throws Exception {
        fx(() -> controller.showQuickStart());
        open("Hashing");
        fx(() -> this.<TextInputControl>node("hashInputArea").setText("sigue aquí"));
        open("Manual Conversion");
        fx(() -> press(root, KeyCode.LEFT, false, true));
        settle();
        fx(() -> {
            assertEquals("Hash y CRC32", page());
            assertEquals("sigue aquí", this.<TextInputControl>node("hashInputArea").getText());
            // The brackets do the same as the arrows.
            press(root, KeyCode.OPEN_BRACKET, false, false);
        });
        settle();
        fx(() -> {
            assertTrue(root.lookup("#quickStartContainer").isVisible());
            this.<Button>node("navigateForwardBtn").fire();
        });
        settle();
        fx(() -> {
            assertEquals("Hash y CRC32", page());
            press(root, KeyCode.CLOSE_BRACKET, false, false);
        });
        settle();
        fx(() -> {
            assertEquals("Conversión manual", page());
            assertTrue(this.<Button>node("navigateForwardBtn").isDisabled());
            assertFalse(this.<Button>node("navigateBackBtn").isDisabled());
        });
    }

    @Test
    void theFavouriteShortcutWorks() throws Exception {
        open("Hashing");
        fx(() -> {
            press(root, KeyCode.F, true, false);
            assertTrue(AppSettings.getInstance().isFavorite("Hashing"));
        });
    }

    @Test
    void presentingEnlargesEverythingAndLeavingPutsItBack() throws Exception {
        open("Hashing");
        fx(() -> controller.handleToggleInspector());
        settle();
        double inspectorDivider = AppSettings.getInstance().getWorkspaceInspectorDividerPosition();
        fx(() -> root.setUserData(this.<Node>node("inspectorPanel").isVisible()));
        fx(() -> press(root, KeyCode.P, true, false));
        settle();
        fx(() -> {
            assertFalse(root.lookup("#sidePanel").isVisible());
            assertFalse(root.lookup("#inspectorPanel").isVisible());
            Region main = node("mainPane");
            double window = root.getScene().getWidth();
            assertEquals(window / PresentationMode.scaleFor(window), main.getWidth(), 1);
            assertTrue(main.getWidth() < window * 0.85, "Larger: " + main.getWidth() + " of " + window);
            assertEquals(window, main.getWidth() * main.getLocalToParentTransform().getMxx(), 1, "It still fills the window");
            assertEquals(root.getScene().getHeight(), main.getHeight() * PresentationMode.scaleFor(window), 1);
            assertTrue(this.<CheckMenuItem>field("presentationModeMenuItem").isSelected());

            TextInputControl message = node("hashInputArea");
            press(message, KeyCode.H, false, false, false);
            assertFalse(keys().isVisible(), "What is typed is not shown");
            press(message, KeyCode.ENTER, false, false);
            assertTrue(keys().isVisible());
            assertTrue(keys().getText().endsWith("Ejecutar"), keys().getText());
            // The panels can be asked for while presenting.
            press(root, KeyCode.B, false, false);
            assertTrue(root.lookup("#sidebar").isVisible());
            assertTrue(root.lookup("#sidePanel").isVisible());
            press(root, KeyCode.P, true, false);
        });
        settle();
        fx(() -> {
            Region main = node("mainPane");
            assertEquals(root.getScene().getWidth(), main.getWidth(), 1);
            assertEquals(List.of(), main.getTransforms());
            assertTrue(root.lookup("#sidePanel").isVisible());
            assertTrue(root.lookup("#sidebar").isVisible());
            assertEquals(root.getUserData(), root.lookup("#inspectorPanel").isVisible());
            assertEquals(null, root.lookup(".presentation-keys"));
            assertEquals(inspectorDivider, AppSettings.getInstance().getWorkspaceInspectorDividerPosition(), "Its width too");
        });
    }

    @Test
    void theScaleFollowsTheWindowWithinReason() {
        assertEquals(1.25, PresentationMode.scaleFor(1000));
        assertEquals(1.5, PresentationMode.scaleFor(1650));
        assertEquals(2, PresentationMode.scaleFor(5000));
    }

    // ---- Helpers -----------------------------------------------------------------------------

    private void open(String operation) throws Exception {
        fx(() -> controller.navigateTo(operation));
        settle();
    }

    private void press(Node target, KeyCode code, boolean shift, boolean alt) { press(target, code, shift, alt, true); }

    private void press(Node target, KeyCode code, boolean shift, boolean alt, boolean shortcut) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, shortcut && !MAC, alt, shortcut && MAC));
    }

    private Label keys() { return (Label) root.lookup(".presentation-keys"); }

    private String page() { return this.<Label>node("breadcrumbOperationLabel").getText(); }

    private String status() { return this.<Label>node("statusLabel").getText(); }

    @SuppressWarnings("unchecked")
    private <T extends Node> T node(String id) { return (T) root.lookup("#" + id); }

    @SuppressWarnings("unchecked")
    private <T> T field(String name) throws Exception {
        Field field = ModernMainController.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(controller);
    }

    /** Lets the work that the shell leaves for the next turns run, and draws the page. */
    private void settle() throws Exception {
        for (int i = 0; i < 4; i++) fx(() -> { root.applyCss(); root.layout(); });
        Thread.sleep(150);
        fx(() -> { root.applyCss(); root.layout(); });
    }

    private void fx(ThrowingRunnable action) throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            try {
                action.run();
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        });
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
