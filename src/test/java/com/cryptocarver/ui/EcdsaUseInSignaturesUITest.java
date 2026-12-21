package com.cryptocarver.ui;

import com.cryptocarver.crypto.SharedMaterialParser;
import com.cryptocarver.crypto.SignatureOperations;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end check of Keys → ECDSA Key Generation → "Use in Digital Signatures" →
 * ECDSA-SHA256 → Sign. Keys from Bouncy Castle's ECDSA generator report the
 * algorithm "ECDSA"; the signer used to demand "EC" and answered Key Mismatch.
 */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class EcdsaUseInSignaturesUITest {

    @TempDir
    static Path isolatedUserHome;

    private String originalTestMode;

    @BeforeAll
    static void initJfx() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                latch.countDown();
            });
            assertTrue(latch.await(15, TimeUnit.SECONDS), "JavaFX toolkit did not start");
        } catch (IllegalStateException alreadyStarted) {
            Platform.setImplicitExit(false);
        }
    }

    @BeforeEach
    void isolateSettings() {
        originalTestMode = System.getProperty("test.mode");
        System.setProperty("test.mode", "true");
        com.cryptocarver.model.AppSettings.setInstanceForTesting(new com.cryptocarver.model.AppSettings(
                isolatedUserHome.resolve(".cryptocarver").resolve("settings.json")));
    }

    @AfterEach
    void restoreSettings() {
        com.cryptocarver.model.AppSettings.resetInstanceForTesting();
        if (originalTestMode != null) System.setProperty("test.mode", originalTestMode);
        else System.clearProperty("test.mode");
    }

    @Test
    void generatedEcdsaPairSignsAfterUseInDigitalSignatures() throws Exception {
        AtomicReference<String> signatureText = new AtomicReference<>();
        AtomicReference<KeyPair> pairRef = new AtomicReference<>();
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        PrintStream originalErr = System.err;
        System.setErr(new PrintStream(errors, true, StandardCharsets.UTF_8));
        try {
            runAndWait(() -> {
                FXMLLoader loader = UiTestFxml.loader(getClass().getResource("/fxml/main-view-modern.fxml"));
                Parent root = loader.load();
                assertNotNull(root);
                ModernMainController main = loader.getController();

                main.handleItemSelected("ECDSA Key Generation");
                KeysController keys = field(main, "keysContainerController");
                ComboBox<String> curve = field(keys, "ecdsaFpCurveCombo");
                curve.setValue("secp256r1");
                keys.handleGenerateECDSA();

                Button useInSignatures = field(keys, "ecdsaUseSignaturesBtn");
                assertNotNull(useInSignatures, "Use in Digital Signatures button");
                useInSignatures.fire();

                AuthenticationController auth = field(main, "authenticationContainerController");
                ComboBox<String> algorithm = field(auth, "signatureAlgorithmCombo");
                algorithm.setValue("ECDSA-SHA256");
                TextArea input = field(auth, "authInputArea");
                input.setText("Documento de laboratorio v1");
                auth.handleSign();

                TextArea output = field(auth, "authOutputArea");
                signatureText.set(output.getText());
                AuthenticationKeyState keyState = field(auth, "authenticationKeyState");
                pairRef.set(new KeyPair(keyState.publicKey(), null));
            });
        } finally {
            System.setErr(originalErr);
        }

        String log = errors.toString(StandardCharsets.UTF_8);
        assertFalse(log.contains("SHOW_ERROR"), "Signing reported an error: " + log);
        assertNotNull(signatureText.get());
        assertFalse(signatureText.get().isBlank(), "No signature in the result area");

        byte[] signature = SharedMaterialParser.parseBytesByFormat(signatureText.get().trim(), "Hex / Base64");
        assertTrue(signature.length >= 64 && signature.length <= 72,
                "Unexpected DER ECDSA signature length: " + signature.length);
        assertTrue(SignatureOperations.verify("Documento de laboratorio v1".getBytes(StandardCharsets.UTF_8),
                signature, pairRef.get().getPublic(), "ECDSA-SHA256"));
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field f = type.getDeclaredField(name);
                f.setAccessible(true);
                return (T) f.get(target);
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    @FunctionalInterface
    private interface FxAction { void run() throws Exception; }

    private static void runAndWait(FxAction action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(30, TimeUnit.SECONDS), "JavaFX action timed out");
        if (failure.get() instanceof Exception e) throw e;
        if (failure.get() != null) throw new RuntimeException(failure.get());
    }
}
