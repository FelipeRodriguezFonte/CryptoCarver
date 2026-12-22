package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextInputControl;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** After a result: take it to another operation, and see step by step how it came out. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ResultFollowUpUITest {
    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;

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
        });
        settle();
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            if (root != null) ((Stage) root.getScene().getWindow()).close();
        });
    }

    @Test
    void theResultGoesToAnotherOperationWithoutCopyingIt() throws Exception {
        hash("hola");
        fx(() -> {
            root.setUserData(visible("hashOutputArea").getText().strip());
            useIn().stream().filter(item -> item.getText().startsWith("Convertirlo")).findFirst()
                    .orElseThrow(() -> new AssertionError(useIn().stream().map(MenuItem::getText).toList())).fire();
        });
        settle();
        fx(() -> {
            assertEquals(root.getUserData(), visible("manualInputArea").getText().strip());
            assertFalse(root.lookup("#resultSummaryBar").isVisible());
        });
    }

    /** A conversion keeps the same bytes; what the user wants to take away is how they are written. */
    @Test
    void aConversionIsTakenAsItWasWritten() throws Exception {
        page("Manual Conversion", Map.of("manualInputArea", "Texto que convertir"));
        choose("manualOutputFormatCombo", "Hexadecimal");
        run("genericContainerController", "handleManualConvert");
        fx(() -> assertEquals("Hexadecimal", useIn().get(0).getText()));
    }

    @Test
    void aHiddenResultIsNotOfferedAnywhere() throws Exception {
        encrypt("Mensaje de prueba", "CBC");
        choose("inputFormatCombo", "Hexadecimal");
        fx(() -> visible("cipherInputArea").setText(visible("cipherOutputArea").getText()));
        run("cipherContainerController", "handleSymmetricDecrypt");
        fx(() -> {
            assertTrue(useIn().size() > 1);
            AppSettings.getInstance().setSecretVisibilityProfile(SecretVisibilityProfile.MASKED);
            assertEquals(List.of("Oculto por la visibilidad elegida"), useIn().stream().map(MenuItem::getText).toList());
            explain().fire();
            assertFalse(panel().isVisible());
        });
    }

    @Test
    void theStepsAreShownInSpanishFollowTheLanguageAndLeaveWithThePage() throws Exception {
        hash("abc");
        fx(() -> {
            assertTrue(explain().isVisible());
            explain().fire();
            assertTrue(panel().isVisible());
            List<String> texts = texts();
            assertTrue(texts.contains("Rellenar hasta bloques enteros"), texts.toString());
            assertEquals(List.of(), texts.stream().filter(text -> text.contains("explain.") || text.matches("(?s).*\\{\\d}.*")).toList());
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            assertTrue(texts().contains("Fill up to whole blocks"));
            // The explanation follows the message while it is being typed.
            visible("hashInputArea").setText("abcd");
        });
        settle();
        run("genericContainerController", "handleCalculateHash");
        fx(() -> {
            assertTrue(panel().isVisible());
            assertTrue(texts().contains("61 62 63 64"), texts().toString());
            controller.navigateToModule("Check Digits");
        });
        settle();
        fx(() -> {
            assertFalse(panel().isVisible());
            assertTrue(texts().stream().noneMatch(text -> text.contains("61 62 63 64")));
        });
    }

    @Test
    void theKeyIsReadFromItsFieldAndAnotherOneIsNotAccepted() throws Exception {
        for (String mode : List.of("ECB", "CBC", "CTR", "GCM")) {
            encrypt("Un mensaje de mas de dieciseis bytes", mode);
            fx(() -> {
                explain().fire();
                assertTrue(panel().isVisible(), mode);
                ((Button) root.lookup("#explanationCloseButton")).fire();
                assertFalse(panel().isVisible());
                visible("symmetricKeyField").setText("FF112233445566778899AABBCCDDEEFF");
                explain().fire();
                assertFalse(panel().isVisible(), mode);
                assertTrue(((Label) root.lookup("#statusLabel")).getText().contains("ya no corresponden"));
            });
        }
    }

    @Test
    void theOtherOperationsAreExplainedFromTheirOwnPages() throws Exception {
        List<String> wrong = new ArrayList<>();
        Map<String, String> card = Map.of("cvkAField", "0123456789ABCDEF", "cvkBField", "FEDCBA9876543210",
                "panFieldCvv", "4123456789012345", "expiryDateField", "8701", "serviceCodeField", "101");
        page("CVV Operations", card);
        run("paymentsContainerController", "handleGenerateCvv");
        opens("CVV", wrong);
        page("PIN Block Operations", Map.of("pinField", "1234", "panFieldEncode", "4123456789012345"));
        run("paymentsContainerController", "handleEncodePinBlock");
        opens("PIN block", wrong);
        page("Message Authentication Codes", Map.of("authMacKeyField", "00112233445566778899AABBCCDDEEFF", "authInputArea", "hola"));
        choose("authMacAlgorithmCombo", "CMAC-AES");
        run("authenticationContainerController", "handleGenerateMAC");
        opens("MAC", wrong);
        page("Check Digits", Map.of("checkDigitInput", "7992739871"));
        run("genericContainerController", "handleCalculateCheckDigit");
        opens("Luhn", wrong);
        page("Validation & KCV", Map.of("keyInputField", "0123456789ABCDEFFEDCBA9876543210"));
        run("keysContainerController", "handleValidateKey");
        opens("KCV", wrong);
        page("Manual Conversion", Map.of("manualInputArea", "hola"));
        run("genericContainerController", "handleManualConvert");
        opens("conversion", wrong);
        assertEquals(List.of(), wrong);
    }

    // ---- Helpers -----------------------------------------------------------------------------

    private void opens(String what, List<String> wrong) throws Exception {
        settle();
        fx(() -> {
            if (!explain().isVisible()) wrong.add(what + ": no button");
            explain().fire();
            if (!panel().isVisible()) wrong.add(what + ": " + ((Label) root.lookup("#statusLabel")).getText());
        });
    }

    private void hash(String text) throws Exception {
        page("Hashing", Map.of("hashInputArea", text));
        choose("hashAlgorithmCombo", "SHA-256");
        run("genericContainerController", "handleCalculateHash");
    }

    private void encrypt(String text, String mode) throws Exception {
        page("Symmetric Ciphers", Map.of());
        choose("symmetricAlgorithmCombo", "AES-128");
        choose("cipherModeCombo", mode);
        page("Symmetric Ciphers", Map.of("symmetricKeyField", "00112233445566778899AABBCCDDEEFF", "cipherInputArea", text));
        if (!mode.equals("ECB")) {
            fx(() -> visible("ivField").setText("000102030405060708090A0B" + (mode.equals("GCM") ? "" : "0C0D0E0F")));
        }
        run("cipherContainerController", "handleSymmetricEncrypt");
    }

    private void page(String operation, Map<String, String> values) throws Exception {
        fx(() -> controller.navigateToModule(operation));
        settle();
        fx(() -> values.forEach((id, value) -> {
            TextInputControl field = visible(id);
            if (field == null) throw new AssertionError(operation + " has no " + id);
            field.setText(value);
        }));
    }

    @SuppressWarnings("unchecked")
    private void choose(String id, String value) throws Exception {
        fx(() -> {
            ComboBox<String> combo = (ComboBox<String>) ModuleHelpInstaller.nodesById(root).get(id).get(0);
            assertTrue(combo.getItems().contains(value), id + " " + combo.getItems());
            combo.setValue(value);
        });
        settle();
    }

    private void run(String module, String handler) throws Exception {
        fx(() -> {
            java.lang.reflect.Field field = ModernMainController.class.getDeclaredField(module);
            field.setAccessible(true);
            Object target = field.get(controller);
            java.lang.reflect.Method method = target.getClass().getDeclaredMethod(handler);
            method.setAccessible(true);
            method.invoke(target);
        });
        settle();
    }

    /** What the menu offers now; it is made when it is about to open. */
    private List<MenuItem> useIn() {
        MenuButton button = (MenuButton) root.lookup("#resultUseInButton");
        button.getOnShowing().handle(null);
        return List.copyOf(button.getItems());
    }

    private Button explain() {
        return (Button) root.lookup("#resultExplainButton");
    }

    private Node panel() {
        return root.lookup("#explanationContainer");
    }

    private List<String> texts() {
        return panel().lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
    }

    private TextInputControl visible(String id) {
        for (Node node : ModuleHelpInstaller.nodesById(root).getOrDefault(id, List.of())) {
            boolean shown = node.getScene() != null;
            for (Node up = node; up != null && shown; up = up.getParent()) shown = up.isVisible();
            if (shown && node instanceof TextInputControl field && field.getHeight() > 0) return field;
        }
        return null;
    }

    private static void settle() throws Exception {
        for (int turn = 0; turn < 4; turn++) fx(() -> { });
    }

    private interface Action { void run() throws Exception; }

    private static void fx(Action action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable thrown) {
                failure.set(thrown);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
