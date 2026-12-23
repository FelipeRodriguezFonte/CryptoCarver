package com.cryptocarver.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cryptocarver.model.AppSettings;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

/** What stays on screen after reusing a result, after an error and after changing operation. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class OperationFeedbackUITest {
    private static final String KEY = "000102030405060708090A0B0C0D0E0F101112131415161718191A1B1C1D1E1F";
    private static final String WRONG_KEY = KEY.replace("1F", "20");

    @TempDir
    static Path isolatedUserHome;

    private ModernMainController controller;
    private CipherController cipher;
    private Stage stage;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    @BeforeEach
    void loadShell() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(isolatedUserHome.resolve("settings.json")));
        runFx(() -> {
            try {
                FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
                Parent root = loader.load();
                controller = loader.getController();
                stage = new Stage();
                stage.setScene(new Scene(root, 1400, 900));
                stage.show();
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
    }

    @AfterEach
    void closeShell() throws Exception {
        runFx(() -> stage.close());
        AppSettings.resetInstanceForTesting();
    }

    @Test
    void reusedCiphertextDecryptsBack() throws Exception {
        runFx(() -> {
            for (String mode : List.of("CBC", "GCM")) {
                encrypt(mode, "hola ñ mundo");
                useResultAsInput();
                assertEquals("Hexadecimal", this.<ComboBox<String>>shell("inputFormatCombo").getValue(), mode);
                assertFalse(input().getText().contains("RESULT"), "The report is not a ciphertext");

                this.<ComboBox<String>>shell("outputFormatCombo").setValue("Text (UTF-8)");
                cipher.handleSymmetricDecrypt();
                assertTrue(output().getText().contains("hola ñ mundo"), mode + ": " + output().getText());
                assertFalse(visible("errorBanner"), mode);

                useResultAsInput();
                assertEquals("hola ñ mundo", input().getText(), mode);
                assertEquals("Text (UTF-8)", this.<ComboBox<String>>shell("inputFormatCombo").getValue(), mode);
            }
        });
    }

    @Test
    void failedDecryptionLeavesNoTraceOfTheEarlierSuccess() throws Exception {
        runFx(() -> {
            encrypt("GCM", "hola");
            ResultCard card = field(cipher, "cipherResultCard");
            assertTrue(card.hasResult());
            useResultAsInput();
            String ciphertext = input().getText();
            ((TextField) field(cipher, "symmetricKeyField")).setText(WRONG_KEY);
            cipher.handleSymmetricDecrypt();

            assertTrue(visible("errorBanner"));
            assertFalse(card.hasResult(), "What was said of the success must go");
            assertEquals("", output().getText());
            assertTrue(this.<Label>shell("statusLabel").getText().startsWith("×"),
                    this.<Label>shell("statusLabel").getText());

            useResultAsInput();
            assertEquals(ciphertext, input().getText(), "An empty result must not wipe the input");
        });
    }

    @Test
    void errorAndGuideStayWithTheirOperation() throws Exception {
        runFx(() -> {
            controller.startGuidedWorkflow(ModernMainController.GuidedOperation.HASH);
            controller.showError("Input Error", "Wrong value");
            assertTrue(visible("errorBanner"));
            assertTrue(visible("guidedFlowPanel"));

            controller.navigateToModule("Hashing");
            assertTrue(visible("errorBanner"), "Opening the same operation again keeps its error");
            assertTrue(visible("guidedFlowPanel"));

            controller.navigateToModule("Generate Certificate");
            assertFalse(visible("errorBanner"));
            assertFalse(visible("guidedFlowPanel"));
        });
    }

    @Test
    void keyTypesAreNotRepeatedAndTheChoiceSurvives() throws Exception {
        runFx(() -> {
            controller.navigateToModule("Generate Certificate");
            ComboBox<String> keyType = field(field(controller, "certificatesContainerController"), "certKeyTypeCombo");
            List<String> options = List.copyOf(keyType.getItems());
            keyType.setValue("ECDSA-P256");
            for (int visit = 0; visit < 2; visit++) {
                controller.navigateToModule("Key Generation");
                controller.navigateToModule("Generate Certificate");
            }
            assertEquals(options, keyType.getItems());
            assertEquals(options.size(), options.stream().distinct().count());
            assertEquals("ECDSA-P256", keyType.getValue());
        });
    }

    @Test
    void emptyInputHasADigest() throws Exception {
        runFx(() -> {
            controller.navigateToModule("Hashing");
            GenericController generic = field(controller, "genericContainerController");
            this.<ComboBox<String>>shell("inputFormatCombo").setValue("Text (UTF-8)");
            this.<ComboBox<String>>shell("outputFormatCombo").setValue("Hexadecimal");
            ComboBox<String> algorithm = field(generic, "hashAlgorithmCombo");
            algorithm.setValue("SHA-256");
            TextArea data = field(generic, "hashInputArea");
            data.clear();
            generic.handleCalculateHash();
            assertEquals("E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855",
                    ((TextArea) field(generic, "hashOutputArea")).getText());

            data.setText("  ");
            generic.handleCalculateHash();
            assertEquals(64, ((TextArea) field(generic, "hashOutputArea")).getText().length());
            assertFalse(((TextArea) field(generic, "hashOutputArea")).getText().startsWith("E3B0C442"),
                    "Blanks are data in a text");
        });
    }

    private void encrypt(String mode, String text) {
        controller.navigateToModule("Symmetric Ciphers");
        cipher = field(controller, "cipherContainerController"); // Loaded on the first visit.
        this.<ComboBox<String>>shell("inputFormatCombo").setValue("Text (UTF-8)");
        this.<ComboBox<String>>shell("outputFormatCombo").setValue("Hexadecimal");
        ComboBox<String> algorithm = field(cipher, "symmetricAlgorithmCombo");
        algorithm.setValue("AES-256");
        ComboBox<String> modes = field(cipher, "cipherModeCombo");
        modes.setValue(mode);
        ((TextField) field(cipher, "symmetricKeyField")).setText(KEY);
        ((TextField) field(cipher, "ivField")).setText("GCM".equals(mode)
                ? "000102030405060708090A0B" : "000102030405060708090A0B0C0D0E0F");
        input().setText(text);
        cipher.handleSymmetricEncrypt();
        assertFalse(output().getText().isEmpty(), mode);
    }

    private void useResultAsInput() {
        ((Button) stage.getScene().getRoot().lookup("#cipherUseResultButton")).fire();
    }

    private TextArea input() {
        return field(cipher, "cipherInputArea");
    }

    private TextArea output() {
        return field(cipher, "cipherOutputArea");
    }

    private <T> T shell(String name) {
        return field(controller, name);
    }

    private boolean visible(String name) {
        return this.<Node>shell(name).isVisible();
    }

    private static void runFx(Runnable action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable throwable) {
                failure.set(throwable);
            } finally {
                latch.countDown();
            }
        });
        if (!latch.await(30, TimeUnit.SECONDS)) {
            throw new IllegalStateException("JavaFX action timed out");
        }
        if (failure.get() != null) {
            throw new RuntimeException(failure.get());
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object instance, String name) {
        try {
            java.lang.reflect.Field field = instance.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(instance);
        } catch (ReflectiveOperationException exception) {
            throw new RuntimeException(exception);
        }
    }
}
