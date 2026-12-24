package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ScreenConfiguration;
import com.cryptocarver.model.ScreenConfigurationCodec;
import com.cryptocarver.model.ScreenConfigurationFiles;
import com.cryptocarver.model.SecretVisibilityProfile;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** Behavior locked before moving portable screen configuration out of ModernMainController. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ScreenConfigurationCharacterizationTest {
    private static boolean toolkitReady;
    @TempDir Path temp;

    @BeforeAll
    static void startToolkit() throws Exception {
        if (toolkitReady) return;
        CountDownLatch ready = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); ready.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            Platform.setImplicitExit(false);
            ready.countDown();
        }
        assertTrue(ready.await(15, TimeUnit.SECONDS));
        toolkitReady = true;
    }

    @BeforeEach
    void useIsolatedSettings() {
        AppSettings.setInstanceForTesting(new AppSettings(temp.resolve("settings.json")));
    }

    @AfterEach
    void resetSettings() { AppSettings.resetInstanceForTesting(); }

    @Test
    void productionFxmlLoadsAndPortableCipherConfigurationCapturesAndApplies() throws Exception {
        ModernMainController controller = loadController();
        assertNull(getField(controller, "cipherContainerController"),
                "Cipher is still unloaded when the main FXML has just been constructed");

        AtomicReference<ScreenConfiguration> captured = new AtomicReference<>();
        onFx(() -> {
            controller.navigateTo("Symmetric Ciphers");
            CipherController cipher = getField(controller, "cipherContainerController");
            ((javafx.scene.control.TextArea) getField(cipher, "cipherInputArea")).setText("synthetic portable input");
            ((javafx.scene.control.TextField) getField(cipher, "symmetricKeyField")).setText("SYNTHETIC-KEY-VALUE");
            ((javafx.scene.control.TextField) getField(cipher, "ivField")).setText("SYNTHETIC-IV");
            setCombo(cipher, "cipherModeCombo", "GCM");
            setCombo(controller, "inputFormatCombo", "Text (UTF-8)");
            setCombo(controller, "outputFormatCombo", "Hexadecimal");
            ((javafx.scene.control.TextArea) getField(cipher, "cipherOutputArea")).setText("SYNTHETIC-DERIVED-OUTPUT");
            captured.set(controller.captureActiveScreenConfiguration());

            ((javafx.scene.control.TextArea) getField(cipher, "cipherInputArea")).clear();
            ((javafx.scene.control.TextField) getField(cipher, "symmetricKeyField")).clear();
            ((javafx.scene.control.TextField) getField(cipher, "ivField")).clear();
            setCombo(cipher, "cipherModeCombo", "CBC");
            setCombo(controller, "inputFormatCombo", "Hexadecimal");
            setCombo(controller, "outputFormatCombo", "Text (UTF-8)");
            controller.navigateTo("Hashing");
            controller.applyScreenConfiguration(captured.get());
            return null;
        });

        CipherController cipher = getField(controller, "cipherContainerController");
        assertEquals("synthetic portable input", ((javafx.scene.control.TextArea) getField(cipher, "cipherInputArea")).getText());
        assertEquals("SYNTHETIC-KEY-VALUE", ((javafx.scene.control.TextField) getField(cipher, "symmetricKeyField")).getText());
        assertEquals("SYNTHETIC-IV", ((javafx.scene.control.TextField) getField(cipher, "ivField")).getText());
        assertEquals("GCM", ((javafx.scene.control.ComboBox<?>) getField(cipher, "cipherModeCombo")).getValue());
        assertEquals("Text (UTF-8)", ((javafx.scene.control.ComboBox<?>) getField(controller, "inputFormatCombo")).getValue());
        assertEquals("Hexadecimal", ((javafx.scene.control.ComboBox<?>) getField(controller, "outputFormatCombo")).getValue());
        assertFalse(captured.get().toState().containsKey("CipherController.cipherOutputArea"));
    }

    @Test
    void rejectsMismatchedModuleAndFieldsOutsideTheActiveScreenBeforeRestoring() throws Exception {
        ModernMainController controller = loadController();
        onFx(() -> {
            controller.navigateTo("Symmetric Ciphers");
            CipherController cipher = getField(controller, "cipherContainerController");
            ScreenConfiguration wrongModule = new ScreenConfiguration("Symmetric Ciphers", "GENERIC",
                    Map.of(), SecretVisibilityProfile.FULL_LAB);
            assertThrows(IllegalArgumentException.class, () -> controller.applyScreenConfiguration(wrongModule));

            ScreenConfiguration outsideScreen = new ScreenConfiguration("Symmetric Ciphers", "CIPHER",
                    Map.of("CipherController.symmetricKeyField", "SYNTHETIC-NO-APPLY",
                            "Unexpected.syntheticField", "SYNTHETIC-UNKNOWN"), SecretVisibilityProfile.FULL_LAB);
            assertThrows(IllegalArgumentException.class, () -> controller.applyScreenConfiguration(outsideScreen));
            assertEquals("", ((javafx.scene.control.TextField) getField(cipher, "symmetricKeyField")).getText());
            return null;
        });
    }

    @Test
    void v1MayRestoreModuleWideFieldsAndLegacyKeyGenerationNeedsGeneratedKey() throws Exception {
        ModernMainController controller = loadController();
        AtomicReference<ScreenConfiguration> legacy = new AtomicReference<>();
        onFx(() -> {
            controller.navigateTo("Key Generation");
            ScreenConfiguration v2 = controller.captureActiveScreenConfiguration();
            com.google.gson.JsonObject document = com.google.gson.JsonParser.parseString(v2.toJson()).getAsJsonObject();
            document.addProperty("version", 1);
            com.google.gson.JsonObject salt = new com.google.gson.JsonObject();
            salt.addProperty("type", "string");
            salt.addProperty("value", "SYNTHETIC-V1-SALT");
            document.getAsJsonObject("values").add("KeysController.kdfSaltField", salt);
            legacy.set(ScreenConfiguration.fromJson(document.toString()));
            controller.applyScreenConfiguration(legacy.get());
            return null;
        });
        KeysController keys = getField(controller, "keysContainerController");
        assertEquals("SYNTHETIC-V1-SALT", ((javafx.scene.control.TextField) getField(keys, "kdfSaltField")).getText());
        assertTrue(ModernMainController.isLegacyKeyGenerationConfiguration(legacy.get()));
    }

    @Test
    void plainAndEncryptedFilesRoundTripWithoutLeakingFailureValues() throws Exception {
        String synthetic = "SYNTHETIC-PORTABLE-SECRET";
        ScreenConfiguration configuration = new ScreenConfiguration("Symmetric Ciphers", "CIPHER",
                Map.of("CipherController.symmetricKeyField", synthetic,
                        "CipherController.cipherInputArea", "synthetic input"), SecretVisibilityProfile.FULL_LAB);

        Path plainFile = temp.resolve("portable.json");
        String plain = ScreenConfigurationCodec.encodePlain(configuration);
        ScreenConfigurationFiles.writeAtomic(plainFile, plain);
        assertFalse(ScreenConfigurationFiles.read(plainFile).contains(synthetic));
        assertEquals("[REDACTED_SECRET]", ScreenConfigurationCodec.decode(
                ScreenConfigurationFiles.read(plainFile), null).toState().get("CipherController.symmetricKeyField"));

        Path encryptedFile = temp.resolve("portable.ccconfig");
        String encrypted = ScreenConfigurationCodec.encodeEncrypted(configuration, "SYNTHETIC-PASSWORD".toCharArray());
        ScreenConfigurationFiles.writeAtomic(encryptedFile, encrypted);
        ScreenConfiguration decoded = ScreenConfigurationCodec.decode(
                ScreenConfigurationFiles.read(encryptedFile), "SYNTHETIC-PASSWORD".toCharArray());
        assertEquals(synthetic, decoded.toState().get("CipherController.symmetricKeyField"));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () ->
                ScreenConfigurationCodec.decode(ScreenConfigurationFiles.read(encryptedFile), "WRONG-SYNTHETIC".toCharArray()));
        assertFalse(failure.getMessage().contains(synthetic));
        assertFalse(failure.getMessage().contains("WRONG-SYNTHETIC"));
    }

    @Test
    void constructedCoordinatorDoesNotResolveAnUnloadedModuleUntilUse() throws Exception {
        ModernMainController controller = loadController();
        assertNull(getField(controller, "cipherContainerController"));
        ScreenConfigurationCoordinator coordinator = onFx(controller::screenConfigurationCoordinator);
        assertNull(getField(controller, "cipherContainerController"),
                "Constructing the coordinator must not load or retain the module controller");

        ScreenConfiguration configuration = new ScreenConfiguration("Symmetric Ciphers", "CIPHER",
                Map.of("CipherController.cipherInputArea", "SYNTHETIC-LAZY-TARGET"),
                SecretVisibilityProfile.FULL_LAB);
        onFx(() -> { coordinator.applyScreenConfiguration(configuration); return null; });
        CipherController cipher = getField(controller, "cipherContainerController");
        assertNotNull(cipher);
        assertEquals("SYNTHETIC-LAZY-TARGET",
                ((javafx.scene.control.TextArea) getField(cipher, "cipherInputArea")).getText());
    }

    @Test
    void coordinatorFilesystemBoundariesRoundTripAndWrongPasswordCannotReachApply() throws Exception {
        ModernMainController controller = loadController();
        ScreenConfigurationCoordinator coordinator = onFx(controller::screenConfigurationCoordinator);
        ScreenConfiguration configuration = new ScreenConfiguration("Symmetric Ciphers", "CIPHER",
                Map.of("CipherController.symmetricKeyField", "SYNTHETIC-FILE-SECRET"),
                SecretVisibilityProfile.FULL_LAB);

        Path plain = temp.resolve("coordinator.json");
        coordinator.exportTo(plain, configuration, false, null);
        assertFalse(java.nio.file.Files.readString(plain).contains("SYNTHETIC-FILE-SECRET"));
        assertEquals("[REDACTED_SECRET]", coordinator.importFrom(plain, null).toState()
                .get("CipherController.symmetricKeyField"));

        Path encrypted = temp.resolve("coordinator.ccconfig");
        coordinator.exportTo(encrypted, configuration, true, "SYNTHETIC-PASSWORD".toCharArray());
        assertEquals("SYNTHETIC-FILE-SECRET", coordinator.importFrom(encrypted,
                "SYNTHETIC-PASSWORD".toCharArray()).toState().get("CipherController.symmetricKeyField"));
        java.util.concurrent.atomic.AtomicBoolean applied = new java.util.concurrent.atomic.AtomicBoolean();
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () -> {
            ScreenConfiguration decoded = coordinator.importFrom(encrypted, "WRONG-SYNTHETIC".toCharArray());
            onFx(() -> { coordinator.applyScreenConfiguration(decoded); applied.set(true); return null; });
        });
        assertFalse(failure.getMessage().contains("SYNTHETIC-FILE-SECRET"));
        assertFalse(failure.getMessage().contains("WRONG-SYNTHETIC"));
        assertFalse(applied.get(), "Decode must fail before the import flow can invoke apply");
    }

    /** Exported from a page on screen, imported after a restart, when nothing has been drawn yet. */
    @Test
    void anExportedPageOpensInAnApplicationThatHasNotDrawnItYet() throws Exception {
        AppSettings.getInstance().setSecretVisibilityProfile(SecretVisibilityProfile.FULL_LAB);
        Map<String, String> pages = Map.of(
                "Decode ASN.1", "ASN1Controller.asn1InputArea",
                "OpenPGP (GPG Compatible)", "OpenPgpController.openPgpUserIdField",
                "Asymmetric Ciphers", "CipherController.asymmetricInputFormatCombo",
                "TR-31 Key Blocks", "KeysController.tr31KeyLengthField",
                "RSA Key Generation", "KeysController.rsaKeySizeCombo",
                "Key Generation", "KeysController.keyTypeCombo",
                "Decrypt SOAP Body (WSS)", "WssSecurityController.wssDecryptInputArea");
        for (var language : com.cryptocarver.model.LanguagePreference.values()) {
            if (language == com.cryptocarver.model.LanguagePreference.SYSTEM) continue;
            AppSettings.getInstance().setLanguagePreference(language);
            com.cryptocarver.service.I18nService.getInstance().refreshFromSettings();
            ModernMainController first = loadController();
            ModernMainController restarted = loadController();
            for (var page : pages.entrySet()) onFx(() -> {
                first.navigateTo(page.getKey());
                draw(first);
                ScreenConfiguration saved = ScreenConfiguration.fromJson(first.captureActiveScreenConfiguration().toJson());
                assertTrue(saved.toState().containsKey(page.getValue()), language + " " + page + " " + saved.toState().keySet());

                restarted.applyScreenConfiguration(saved);
                draw(restarted);
                assertEquals(saved.toState(), restarted.captureActiveScreenConfiguration().toState(), language + " " + page);
                return null;
            });
        }
    }

    /** Names as 2.4.0 wrote them. What was an input there and is a result now is left out. */
    @Test
    void aPageExportedWithTheNamesOfVersion240Opens() throws Exception {
        ModernMainController controller = loadController();
        onFx(() -> {
            controller.applyScreenConfiguration(new ScreenConfiguration("JWT (Signed)", "JOSE",
                    Map.of("JOSEController.jwksArea", "{\"keys\":[]}", "JOSEController.jwtAlgoCombo2", "PS512"),
                    SecretVisibilityProfile.FULL_LAB));
            Object jose = getField(controller, "joseController");
            assertEquals("{\"keys\":[]}", ((javafx.scene.control.TextInputControl) getField(jose, "jwksSecretArea")).getText());
            assertEquals("PS512", ((javafx.scene.control.ComboBox<?>) getField(jose, "jwtAlgo2Combo")).getValue());

            controller.applyScreenConfiguration(new ScreenConfiguration("Sign XML (XAdES)", "XML_SECURITY",
                    Map.of("XMLSignatureController.xmlSignOutputArea", "<old/>"), SecretVisibilityProfile.FULL_LAB));
            Object xml = getField(controller, "xmlSecurityContainerController");
            Object sign = getField(xml, "xmlSignOutputArea");
            assertEquals("", ((javafx.scene.control.TextInputControl) sign).getText());
            return null;
        });
    }

    private static void draw(ModernMainController controller) throws Exception {
        javafx.scene.Parent root = getField(controller, "mainPane");
        while (root.getParent() != null) root = root.getParent();
        if (root.getScene() == null) new javafx.scene.Scene(root, 1280, 800);
        root.applyCss();
        root.layout();
    }

    private ModernMainController loadController() throws Exception {
        return onFx(() -> {
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            loader.load();
            return loader.getController();
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T getField(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return (T) field.get(target);
            } catch (NoSuchFieldException ignored) { }
        }
        throw new NoSuchFieldException(name);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void setCombo(Object target, String fieldName, String value) throws Exception {
        ((javafx.scene.control.ComboBox) getField(target, fieldName)).setValue(value);
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        if (Platform.isFxApplicationThread()) return work.call();
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { result.set(work.call()); } catch (Throwable error) { failure.set(error); }
            finally { finished.countDown(); }
        });
        assertTrue(finished.await(30, TimeUnit.SECONDS), "JavaFX work timed out");
        if (failure.get() != null) throw new AssertionError(failure.get());
        return result.get();
    }
}
