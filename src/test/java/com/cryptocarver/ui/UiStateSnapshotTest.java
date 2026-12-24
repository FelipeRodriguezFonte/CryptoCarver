package com.cryptocarver.ui;

import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.TextField;
import javafx.scene.control.TextArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class UiStateSnapshotTest {

    @BeforeAll
    static void initJfx() {
        try {
            javafx.application.Platform.startup(() -> {});
        } catch (IllegalStateException e) {
            // Toolkit already initialized
        }
    }

    public static class DummyController {
        @FXML public TextField keyField;
        @FXML public TextField passwordInput;
        @FXML public TextField ivField;
        @FXML public TextField dataField;
        @FXML public TextField tr31KbpkExportField;
        @FXML public TextField cvkField;
        @FXML public TextField pvkField;
        @FXML public TextField certInputArea;
        @FXML public TextField certIssueCaKeyArea;
        @FXML public TextArea technicalResultArea;
        @FXML public TextField outputLengthField;
        @FXML public TextField outputPathField;
        @FXML public ComboBox<String> algoCombo;
        @FXML public ComboBox<String> tr31FormatCombo;
        @FXML public ComboBox<String> outputFormatCombo;
        @FXML public ComboBox<String> tr31ModeCombo;
        @FXML public ComboBox<String> tr31KeySizeCombo;
        @FXML public ComboBox<String> tr31UsageCombo;
        @FXML public ComboBox<String> certAlgorithmCombo;
        @FXML public ComboBox<String> certFormatCombo;
        @FXML public ComboBox<String> certKeySizeCombo;
        @FXML public ChoiceBox<String> encodingFormatChoice;
        @FXML public CheckBox myCheck;
        @FXML public CheckBox algorithmModeCheck;

        public DummyController() {
            keyField = new TextField("my-super-secret-key");
            passwordInput = new TextField("hunter2");
            ivField = new TextField("1234567890123456");
            dataField = new TextField("hello world");
            tr31KbpkExportField = new TextField("00112233445566778899AABBCCDDEEFF");
            cvkField = new TextField("1111222233334444");
            pvkField = new TextField("5555666677778888");
            certInputArea = new TextField("-----BEGIN CERTIFICATE-----secret-----END CERTIFICATE-----");
            certIssueCaKeyArea = new TextField("ca-private-key");
            technicalResultArea = new TextArea("B0096P0TE00E000000000000000000000000000");
            outputLengthField = new TextField("32");
            outputPathField = new TextField("/tmp/cryptocarver-result.bin");
            algoCombo = new ComboBox<>();
            algoCombo.getItems().add("AES");
            algoCombo.setValue("AES");
            tr31FormatCombo = selector("HEX");
            outputFormatCombo = selector("Base64");
            tr31ModeCombo = selector("Derive");
            tr31KeySizeCombo = selector("256");
            tr31UsageCombo = selector("C0 - CVK");
            certAlgorithmCombo = selector("SHA256withRSA");
            certFormatCombo = selector("PEM");
            certKeySizeCombo = selector("2048");
            encodingFormatChoice = new ChoiceBox<>();
            encodingFormatChoice.getItems().add("Base64URL");
            encodingFormatChoice.setValue("Base64URL");
            myCheck = new CheckBox();
            myCheck.setSelected(true);
            algorithmModeCheck = new CheckBox();
            algorithmModeCheck.setSelected(true);
        }

        private static ComboBox<String> selector(String value) {
            ComboBox<String> combo = new ComboBox<>();
            combo.getItems().add(value);
            combo.setValue(value);
            return combo;
        }
    }

    @org.junit.jupiter.api.AfterEach
    void restoreDefaultVisibility() {
        com.cryptocarver.model.AppSettings.getInstance()
                .setSecretVisibilityProfile(com.cryptocarver.model.SecretVisibilityProfile.FULL_LAB);
    }

    @Test
    void captureHistoryRecipeRedactsSecretsOutsideFullLab() {
        // Pinned rather than left to the default: the default profile is FULL_LAB, which
        // deliberately keeps secrets, so relying on it would assert the opposite behaviour.
        com.cryptocarver.model.AppSettings.getInstance()
                .setSecretVisibilityProfile(com.cryptocarver.model.SecretVisibilityProfile.MASKED);
        DummyController controller = new DummyController();

        Map<String, Object> state = UiStateSnapshot.captureHistoryRecipe(controller);

        assertEquals("[REDACTED_SECRET]", state.get("DummyController.keyField"));
        assertEquals("[REDACTED_SECRET]", state.get("DummyController.passwordInput"));
        assertEquals("[REDACTED_SECRET]", state.get("DummyController.ivField"));
        assertEquals("[REDACTED_SECRET]", state.get("DummyController.tr31KbpkExportField"));
        assertEquals("[REDACTED_SECRET]", state.get("DummyController.cvkField"));
        assertEquals("[REDACTED_SECRET]", state.get("DummyController.pvkField"));
        assertEquals("[REDACTED_SECRET]", state.get("DummyController.certInputArea"));
        assertEquals("[REDACTED_SECRET]", state.get("DummyController.certIssueCaKeyArea"));
        assertEquals(null, state.get("DummyController.technicalResultArea"));
        assertEquals("32", state.get("DummyController.outputLengthField"));
        assertEquals("/tmp/cryptocarver-result.bin", state.get("DummyController.outputPathField"));
        assertEquals("hello world", state.get("DummyController.dataField"));
        assertEquals("AES", state.get("DummyController.algoCombo"));
        assertEquals("HEX", state.get("DummyController.tr31FormatCombo"));
        assertEquals("Base64", state.get("DummyController.outputFormatCombo"));
        assertEquals("Derive", state.get("DummyController.tr31ModeCombo"));
        assertEquals("256", state.get("DummyController.tr31KeySizeCombo"));
        assertEquals("C0 - CVK", state.get("DummyController.tr31UsageCombo"));
        assertEquals("SHA256withRSA", state.get("DummyController.certAlgorithmCombo"));
        assertEquals("PEM", state.get("DummyController.certFormatCombo"));
        assertEquals("2048", state.get("DummyController.certKeySizeCombo"));
        assertEquals("Base64URL", state.get("DummyController.encodingFormatChoice"));
        assertEquals(true, state.get("DummyController.myCheck"));
        assertEquals(true, state.get("DummyController.algorithmModeCheck"));
    }

    @Test
    void captureHistoryRecipeKeepsSecretsUnderFullLab() {
        com.cryptocarver.model.AppSettings.getInstance()
                .setSecretVisibilityProfile(com.cryptocarver.model.SecretVisibilityProfile.FULL_LAB);
        DummyController controller = new DummyController();

        Map<String, Object> state = UiStateSnapshot.captureHistoryRecipe(controller);

        // Reopening a history entry has to rebuild the operation as it ran; under the
        // laboratory profile that includes the secret inputs themselves.
        assertEquals("my-super-secret-key", state.get("DummyController.keyField"));
        assertEquals("hunter2", state.get("DummyController.passwordInput"));
        assertFalse(state.containsValue("[REDACTED_SECRET]"),
                "FULL_LAB must not replace any field with the redaction placeholder");

        // Result panes stay out either way: history is a recipe, not an output snapshot.
        assertEquals(null, state.get("DummyController.technicalResultArea"));
        // Non-secret settings keep behaving identically across profiles.
        assertEquals("hello world", state.get("DummyController.dataField"));
        assertEquals("AES", state.get("DummyController.algoCombo"));
    }

    @Test
    void redactedProfileAlsoRedactsHistory() {
        com.cryptocarver.model.AppSettings.getInstance()
                .setSecretVisibilityProfile(com.cryptocarver.model.SecretVisibilityProfile.REDACTED);
        DummyController controller = new DummyController();

        Map<String, Object> state = UiStateSnapshot.captureHistoryRecipe(controller);

        assertEquals("[REDACTED_SECRET]", state.get("DummyController.keyField"));
        assertEquals("[REDACTED_SECRET]", state.get("DummyController.passwordInput"));
    }

    @Test
    void historyRecipeSanitizesOnlyCompleteHttpUrlsOutsideFullLab() {
        var settings = com.cryptocarver.model.AppSettings.getInstance();
        var previous = settings.getSecretVisibilityProfile();
        for (var profile : com.cryptocarver.model.SecretVisibilityProfile.values()) {
            settings.setSecretVisibilityProfile(profile);
            for (String[] example : new String[][] {
                    {"https://alice:secret@example.test/tsa?x=1", "https://example.test/tsa?x=1"},
                    {"http://alice@example.test/tsa", "http://example.test/tsa"},
                    {"https://example.test/tsa", "https://example.test/tsa"},
                    {"not a URL", "not a URL"},
                    {"endpoint https://alice:secret@example.test/tsa", "endpoint https://alice:secret@example.test/tsa"}
            }) {
                UrlController controller = new UrlController(example[0]);
                Map<String, Object> state = UiStateSnapshot.captureHistoryRecipe(controller);
                String expected = profile == com.cryptocarver.model.SecretVisibilityProfile.FULL_LAB
                        ? example[0] : example[1];
                assertEquals(expected, state.get("UrlController.endpointText"), profile + " / " + example[0]);
            }
        }
        settings.setSecretVisibilityProfile(previous);
    }

    public static class UrlController {
        @FXML public TextField endpointText;
        UrlController(String value) { endpointText = new TextField(value); }
    }

    @Test
    void historyRestoreClearsSensitiveFieldsButRestoresSafeSelectors() {
        DummyController controller = new DummyController();
        controller.tr31KbpkExportField.setText("old-kbpk");
        controller.cvkField.setText("old-cvk");
        controller.pvkField.setText("old-pvk");
        controller.certInputArea.setText("old-certificate");
        controller.certIssueCaKeyArea.setText("old-ca-key");
        controller.technicalResultArea.setText("old-result");
        controller.outputLengthField.clear();
        controller.outputPathField.clear();

        UiStateSnapshot.restoreHistoryRecipe(controller, Map.ofEntries(
                Map.entry("DummyController.tr31KbpkExportField", "[REDACTED_SECRET]"),
                Map.entry("DummyController.cvkField", "[REDACTED_SECRET]"),
                Map.entry("DummyController.pvkField", "[REDACTED_SECRET]"),
                Map.entry("DummyController.certInputArea", "[REDACTED_SECRET]"),
                Map.entry("DummyController.certIssueCaKeyArea", "[REDACTED_SECRET]"),
                Map.entry("DummyController.technicalResultArea", "old-result"),
                Map.entry("DummyController.outputLengthField", "64"),
                Map.entry("DummyController.outputPathField", "/tmp/derived.bin"),
                Map.entry("DummyController.outputFormatCombo", "Hex"),
                Map.entry("DummyController.tr31ModeCombo", "Wrap"),
                Map.entry("DummyController.tr31KeySizeCombo", "128"),
                Map.entry("DummyController.encodingFormatChoice", "HEX"),
                Map.entry("DummyController.algorithmModeCheck", false)));

        assertEquals("", controller.tr31KbpkExportField.getText());
        assertEquals("", controller.cvkField.getText());
        assertEquals("", controller.pvkField.getText());
        assertEquals("", controller.certInputArea.getText());
        assertEquals("", controller.certIssueCaKeyArea.getText());
        assertEquals("", controller.technicalResultArea.getText());
        assertEquals("64", controller.outputLengthField.getText());
        assertEquals("/tmp/derived.bin", controller.outputPathField.getText());
        assertEquals("Hex", controller.outputFormatCombo.getValue());
        assertEquals("Wrap", controller.tr31ModeCombo.getValue());
        assertEquals("128", controller.tr31KeySizeCombo.getValue());
        assertEquals("HEX", controller.encodingFormatChoice.getValue());
        assertFalse(controller.algorithmModeCheck.isSelected());
    }

    @Test
    void historyRecipeRestoresSensitiveValuesOnlyInFullLab() {
        var settings = com.cryptocarver.model.AppSettings.getInstance();
        var previous = settings.getSecretVisibilityProfile();
        for (com.cryptocarver.model.SecretVisibilityProfile profile :
                com.cryptocarver.model.SecretVisibilityProfile.values()) {
            settings.setSecretVisibilityProfile(profile);
            DummyController controller = new DummyController();
            controller.keyField.setText("synthetic-key-value");
            controller.dataField.setText("synthetic-public-input");
            Map<String, Object> recipe = UiStateSnapshot.captureHistoryRecipe(controller);
            controller.keyField.setText("stale-live-value");

            var redacted = UiStateSnapshot.restoreHistoryRecipe(controller, recipe);

            if (profile == com.cryptocarver.model.SecretVisibilityProfile.FULL_LAB) {
                assertEquals("synthetic-key-value", controller.keyField.getText());
                assertTrue(redacted.isEmpty());
            } else {
                assertEquals("", controller.keyField.getText());
                assertFalse(redacted.isEmpty());
            }
            assertEquals("synthetic-public-input", controller.dataField.getText());
        }
        settings.setSecretVisibilityProfile(previous);
    }

    @Test
    void fullLabRecipeOpenedInRedactedProfileStaysBlankAndReturnsFocusTargets() {
        var settings = com.cryptocarver.model.AppSettings.getInstance();
        var previous = settings.getSecretVisibilityProfile();
        settings.setSecretVisibilityProfile(com.cryptocarver.model.SecretVisibilityProfile.FULL_LAB);
        DummyController controller = new DummyController();
        controller.keyField.setText("synthetic-key-value");
        Map<String, Object> recipe = UiStateSnapshot.captureHistoryRecipe(controller);
        settings.setSecretVisibilityProfile(com.cryptocarver.model.SecretVisibilityProfile.REDACTED);

        var redacted = UiStateSnapshot.restoreHistoryRecipe(controller, recipe);

        assertEquals("", controller.keyField.getText());
        assertTrue(redacted.contains(controller.keyField));
        settings.setSecretVisibilityProfile(previous);
    }

    @Test
    void capturePortableConfigurationPreservesSecrets() {
        DummyController controller = new DummyController();

        Map<String, Object> state = UiStateSnapshot.capturePortableConfiguration(controller);

        assertEquals("my-super-secret-key", state.get("DummyController.keyField"));
    }

    @org.junit.jupiter.api.Test
    void onlyNonEmptySensitiveValuesCountAsSecrets() {
        org.junit.jupiter.api.Assertions.assertTrue(
                UiStateSnapshot.holdsSecretValue("CipherController.symmetricKeyField", "C0FFEE00"));
        org.junit.jupiter.api.Assertions.assertFalse(
                UiStateSnapshot.holdsSecretValue("CipherController.symmetricKeyField", ""));
        org.junit.jupiter.api.Assertions.assertFalse(
                UiStateSnapshot.holdsSecretValue("CipherController.symmetricKeyField", "  "));
        org.junit.jupiter.api.Assertions.assertFalse(
                UiStateSnapshot.holdsSecretValue("CipherController.symmetricKeyField", "[REDACTED_SECRET]"));
        org.junit.jupiter.api.Assertions.assertFalse(
                UiStateSnapshot.holdsSecretValue("CipherController.symmetricKeyField", null));
        org.junit.jupiter.api.Assertions.assertFalse(
                UiStateSnapshot.holdsSecretValue("CipherController.symKeySourceCombo", "Manual Input"));
        org.junit.jupiter.api.Assertions.assertFalse(
                UiStateSnapshot.holdsSecretValue("CipherController.pinBlockSpinner", "5"));
    }

    @org.junit.jupiter.api.Test
    void legacyRedactedSelectorKeepsItsInitializedDefault() {
        DummyController controller = new DummyController();
        UiStateSnapshot.restoreHistoryRecipe(controller,
                Map.of("DummyController.algoCombo", "[REDACTED_SECRET]"));
        assertEquals("AES", controller.algoCombo.getValue());
    }

    @org.junit.jupiter.api.Test
    void publicCertificateParametersAreNotSecrets() {
        for (String field : new String[] { "certCNField", "certValidityField", "certIssueValidityField",
                "certIssueSignatureField", "certIssuePathLengthField" }) {
            org.junit.jupiter.api.Assertions.assertFalse(UiStateSnapshot.isHistorySensitiveField(field), field);
        }
        org.junit.jupiter.api.Assertions.assertTrue(UiStateSnapshot.isHistorySensitiveField("certIssueCsrArea"));
    }

    /** Separate fixture: adding fields to DummyController would alter existing capture contracts. */
    public static class HceRecipeController {
        @FXML public TextField hceMsdLukField = new TextField();
        @FXML public TextField hceQvsdcLukField = new TextField();
    }

    @Test
    void hceLukRecipesRespectVisibilityAndFullLabRestoration(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temporary) throws Exception {
        var original = com.cryptocarver.model.AppSettings.getInstance();
        var isolated = new com.cryptocarver.model.AppSettings(temporary.resolve("settings.json"));
        var shelfBefore = java.util.List.copyOf(com.cryptocarver.model.ClipboardShelfManager.getInstance().getEntries());
        com.cryptocarver.model.AppSettings.setInstanceForTesting(isolated);
        try {
            UiTestLifecycleExtension.onFx(() -> {
                HceRecipeController controller = new HceRecipeController();
                String invented = "00112233445566778899AABBCCDDEEFF";
                assertTrue(UiStateSnapshot.isHistorySensitiveField("hceMsdLukField", controller.hceMsdLukField));
                assertTrue(UiStateSnapshot.isHistorySensitiveField("hceQvsdcLukField", controller.hceQvsdcLukField));
                for (var profile : com.cryptocarver.model.SecretVisibilityProfile.values()) {
                    isolated.setSecretVisibilityProfile(profile);
                    controller.hceMsdLukField.setText(invented);
                    controller.hceQvsdcLukField.setText(invented);
                    Map<String, Object> recipe = UiStateSnapshot.captureHistoryRecipe(controller);
                    boolean full = profile == com.cryptocarver.model.SecretVisibilityProfile.FULL_LAB;
                    String expected = full ? invented : "[REDACTED_SECRET]";
                    assertEquals(expected, recipe.get("HceRecipeController.hceMsdLukField"));
                    assertEquals(expected, recipe.get("HceRecipeController.hceQvsdcLukField"));
                    controller.hceMsdLukField.setText("stale");
                    controller.hceQvsdcLukField.setText("stale");
                    var redacted = UiStateSnapshot.restoreHistoryRecipe(controller, recipe);
                    assertEquals(full ? invented : "", controller.hceMsdLukField.getText());
                    assertEquals(full ? invented : "", controller.hceQvsdcLukField.getText());
                    if (full) assertTrue(redacted.isEmpty());
                    else {
                        assertTrue(redacted.contains(controller.hceMsdLukField));
                        assertTrue(redacted.contains(controller.hceQvsdcLukField));
                    }
                }
            });
            assertEquals(shelfBefore, com.cryptocarver.model.ClipboardShelfManager.getInstance().getEntries());
        } finally {
            com.cryptocarver.model.AppSettings.setInstanceForTesting(original);
        }
    }

    /** A neutral field exercises content detection independently of field-name heuristics. */
    public static class ContentRecipeController {
        @FXML public TextArea notesArea = new TextArea();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(com.cryptocarver.model.SecretVisibilityProfile.class)
    void neutralHistoryTextRespectsPrivateContentAndVisibility(
            com.cryptocarver.model.SecretVisibilityProfile profile,
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temporary) throws Exception {
        var previous = com.cryptocarver.model.AppSettings.getInstance();
        var isolated = new com.cryptocarver.model.AppSettings(temporary.resolve("settings.json"));
        com.cryptocarver.model.AppSettings.setInstanceForTesting(isolated);
        try {
            UiTestLifecycleExtension.onFx(() -> {
                isolated.setSecretVisibilityProfile(profile);
                ContentRecipeController controller = new ContentRecipeController();
                assertFalse(UiStateSnapshot.isHistorySensitiveField("notesArea", controller.notesArea));
                String[] values = {
                    "-----BEGIN PRIVATE KEY-----\ninvented-wallet-79-only\n-----END PRIVATE KEY-----",
                    "{\"kty\":\"EC\",\"d\":\"invented-wallet-79-scalar\"}",
                    "{\"kty\":\"oct\",\"k\":\"invented-wallet-79-symmetric\"}",
                    "{\"kty\":\"EC\",\"crv\":\"P-256\",\"x\":\"invented-x\",\"y\":\"invented-y\"}"
                };
                for (int i = 0; i < values.length; i++) {
                    controller.notesArea.setText(values[i]);
                    var recipe = UiStateSnapshot.captureHistoryRecipe(controller);
                    String expected = profile == com.cryptocarver.model.SecretVisibilityProfile.FULL_LAB || i == 3
                            ? values[i] : "[REDACTED_SECRET]";
                    assertEquals(expected, recipe.get("ContentRecipeController.notesArea"),
                            profile + " fixture " + i);
                    assertEquals(values[i], controller.notesArea.getText(), "capture must preserve the live editor");
                    assertEquals(values[i], UiStateSnapshot.capturePortableConfiguration(controller)
                            .get("ContentRecipeController.notesArea"), "change is restricted to history capture");
                }
            });
        } finally {
            com.cryptocarver.model.AppSettings.setInstanceForTesting(previous);
        }
    }

    enum Shape { BINARY, HEX }

    record Choice(Shape shape) { }

    public static class ListsController {
        @FXML public ComboBox<Shape> shapeCombo = list(Shape.BINARY, Shape.HEX);
        @FXML public ComboBox<Integer> sizeCombo = list(2048, 4096);
        @FXML public ComboBox<Choice> choiceCombo = list(new Choice(null), new Choice(Shape.HEX));
        @FXML public ComboBox<String> nameCombo = list("AES", "DES");

        @SafeVarargs
        private static <T> ComboBox<T> list(T... items) {
            ComboBox<T> combo = new ComboBox<>();
            combo.getItems().setAll(items);
            combo.setValue(items[0]);
            return combo;
        }
    }

    /** Sessions and history go through JSON, which knows nothing of enums, records or whole numbers. */
    @Test
    void listsComeBackFromAFileWithTheirOwnEntries() throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            ListsController saved = new ListsController();
            saved.shapeCombo.setValue(Shape.HEX);
            saved.sizeCombo.setValue(4096);
            saved.choiceCombo.setValue(new Choice(Shape.HEX));
            saved.nameCombo.setValue("DES");
            com.google.gson.Gson gson = new com.google.gson.Gson();
            @SuppressWarnings("unchecked")
            Map<String, Object> file = gson.fromJson(gson.toJson(UiStateSnapshot.capture(saved)), Map.class);

            ListsController reopened = new ListsController();
            UiStateSnapshot.restore(reopened, file);
            assertEquals((Object) Shape.HEX, reopened.shapeCombo.getValue());
            assertEquals((Object) 4096, reopened.sizeCombo.getValue());
            assertEquals(new Choice(Shape.HEX), reopened.choiceCombo.getValue());
            assertEquals("DES", reopened.nameCombo.getValue());

            ListsController imported = new ListsController();
            UiStateSnapshot.restore(imported, new com.cryptocarver.model.ScreenConfiguration("Hashing", "GENERIC",
                    UiStateSnapshot.capture(saved), com.cryptocarver.model.SecretVisibilityProfile.FULL_LAB).toState());
            assertEquals((Object) 4096, imported.sizeCombo.getValue());
            assertEquals((Object) Shape.HEX, imported.shapeCombo.getValue());
        });
    }

    @Test
    void aListKeepsItsValueWhenTheSavedOneIsNotAnEntry() throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            ListsController controller = new ListsController();
            UiStateSnapshot.restore(controller, Map.of(
                    "ListsController.shapeCombo", "GONE",
                    "ListsController.sizeCombo", 1024.0,
                    "ListsController.choiceCombo", Map.of("shape", "HEX"),
                    "ListsController.nameCombo", "typed by hand"));
            assertEquals((Object) Shape.BINARY, controller.shapeCombo.getValue());
            assertEquals((Object) 2048, controller.sizeCombo.getValue());
            assertEquals(new Choice(null), controller.choiceCombo.getValue());
            assertEquals("typed by hand", controller.nameCombo.getValue(), "lists of text take values they do not offer");
        });
    }
}
