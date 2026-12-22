package com.cryptocarver.ui;

import com.cryptocarver.crypto.AsymmetricKeyOperations;
import com.cryptocarver.crypto.CertificateGenerator;
import com.cryptocarver.crypto.RevocationOperations;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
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
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Certificates module: an ECDSA key type used to keep the RSA-only signature list, so
 * every ECDSA certificate failed; and "Revoke & Update CRL" failed when the optional
 * existing CRL was left empty.
 */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class CertificateEcdsaAndCrlUITest {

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
    void ecdsaKeyTypeSelectsEcdsaSignatureAndGeneratesCertificate() throws Exception {
        AtomicReference<String> selectedAlgorithm = new AtomicReference<>();
        AtomicReference<String> output = new AtomicReference<>();
        String log = captureErrors(() -> runAndWait(() -> {
            CertificatesController certificates = openCertificates();
            ComboBox<String> keyType = field(certificates, "certKeyTypeCombo");
            ComboBox<String> signature = field(certificates, "certSignAlgoCombo");
            keyType.setValue("ECDSA-P256");
            selectedAlgorithm.set(signature.getValue());
            ((TextField) field(certificates, "certCNField")).setText("ecdsa.lab.cryptocarver.local");
            KeysController keys = field(certificates, "keysController");
            keys.handleGenerateCertificate();
            output.set(((TextArea) field(certificates, "certOutputArea")).getText());
        }));

        assertEquals("SHA256withECDSA", selectedAlgorithm.get());
        assertFalse(log.contains("SHOW_ERROR"), "Generation reported an error: " + log);
        assertTrue(output.get().contains("SELF-SIGNED X.509 CERTIFICATE"), output.get());
        assertTrue(output.get().contains("SHA256WITHECDSA"), output.get());
    }

    @Test
    void revokeWithoutExistingCrlCreatesOne() throws Exception {
        KeyPair caPair = AsymmetricKeyOperations.generateRSAKeyPair(2048);
        CertificateGenerator.CertificateConfig config = new CertificateGenerator.CertificateConfig();
        config.commonName = "CryptoCarver Lab Root CA";
        X509Certificate ca = CertificateGenerator.generateRootCA(caPair, config, 1);
        String caPem = CertificateGenerator.exportCertificatePEM(ca);
        String keyPem = AsymmetricKeyOperations.exportPrivateKeyPEM(caPair.getPrivate());

        AtomicReference<String> result = new AtomicReference<>();
        String log = captureErrors(() -> runAndWait(() -> {
            CertificatesController certificates = openCertificates();
            ((TextArea) field(certificates, "crlIssuerCertArea")).setText(caPem);
            ((TextArea) field(certificates, "crlIssuerKeyArea")).setText(keyPem);
            ((TextArea) field(certificates, "crlExistingCrlArea")).setText("");
            ((TextField) field(certificates, "crlRevokeSerialField")).setText("9C4BA87AB9A084F2");
            KeysController keys = field(certificates, "keysController");
            keys.handleRevokeCrl();
            result.set(((TextArea) field(certificates, "crlResultArea")).getText());
        }));

        assertFalse(log.contains("SHOW_ERROR"), "Revocation reported an error: " + log);
        X509CRL crl = RevocationOperations.parseCrl(result.get());
        assertNotNull(crl.getRevokedCertificate(new BigInteger("9C4BA87AB9A084F2", 16)));
    }

    private static CertificatesController openCertificates() throws Exception {
        FXMLLoader loader = UiTestFxml.loader(CertificateEcdsaAndCrlUITest.class.getResource("/fxml/main-view-modern.fxml"));
        Parent root = loader.load();
        assertNotNull(root);
        ModernMainController main = loader.getController();
        main.handleItemSelected("Generate Certificate");
        CertificatesController certificates = field(main, "certificatesContainerController");
        assertNotNull(certificates, "Certificates module");
        return certificates;
    }

    private static String captureErrors(FxAction action) throws Exception {
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        PrintStream originalErr = System.err;
        System.setErr(new PrintStream(errors, true, StandardCharsets.UTF_8));
        try {
            action.run();
        } finally {
            System.setErr(originalErr);
        }
        return errors.toString(StandardCharsets.UTF_8);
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
