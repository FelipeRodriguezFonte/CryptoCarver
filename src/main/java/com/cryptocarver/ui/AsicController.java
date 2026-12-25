package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.crypto.AsicOperations;
import com.cryptocarver.model.OperationResult;
import javafx.fxml.FXML;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Accordion;
import javafx.scene.control.ComboBox;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.CheckBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.List;

/** Explicit, bounded ASiC-S laboratory panel. */
public final class AsicController {
    @FXML private javafx.scene.layout.VBox asicRoot;
    @FXML private Accordion asicAccordion;
    private ModuleI18n.Binding moduleI18n;

    private String t(String key, Object... args) {
        return com.cryptocarver.service.I18nService.getInstance().text(key, args);
    }
    private static final long MAX_BYTES = 64L * 1024L * 1024L;

    @FXML private TextField asicInputPathField;
    @FXML private TextField asicOutputPathField;
    @FXML private TextField asicPkcs12PathField;
    @FXML private PasswordField asicPasswordField;
    @FXML private RadioButton asicSourceLocalRadio;
    @FXML private RadioButton asicSourcePkcs11Radio;
    @FXML private javafx.scene.control.ToggleGroup asicSourceToggleGroup;
    @FXML private javafx.scene.layout.Pane asicLocalKeyBox;
    @FXML private javafx.scene.layout.HBox asicPkcs11Box;
    @FXML private ComboBox<String> asicPkcs11AliasCombo;
    @FXML private TextField asicEPayloadsField;
    @FXML private TextField asicTrustStorePathField;
    @FXML private PasswordField asicTrustStorePasswordField;
    @FXML private ComboBox<String> asicFormatCombo;
    @FXML private ComboBox<String> asicLevelCombo;
    @FXML private TextField asicTsaUrlField;
    @FXML private TextField asicRevocationFilesField;
    @FXML private CheckBox asicOnlineRevocationCheck;
    @FXML private javafx.scene.layout.HBox asicTsaBox;
    @FXML private TextArea asicResultArea;

    private StatusReporter statusReporter;
    private List<File> asicEPayloads = List.of();
    private List<File> asicRevocationFiles = List.of();

    public void setStatusReporter(StatusReporter statusReporter) {
        this.statusReporter = statusReporter;
    }

    @FXML
    private void initialize() {
        AccordionDefaults.openFirst(asicAccordion);
        moduleI18n = ModuleI18n.bind(asicRoot, ModuleTextCatalog.asic());
        asicFormatCombo.getItems().setAll(t("module.asic.cades"), t("module.asic.xades"));
        asicLevelCombo.getItems().setAll(t("module.asic.baselineB"), t("module.asic.baselineT"),
                t("module.asic.baselineLt"), t("module.asic.baselineLta"));
        asicFormatCombo.getSelectionModel().selectFirst(); asicLevelCombo.getSelectionModel().selectFirst();
        asicLevelCombo.valueProperty().addListener((o, old, value) -> handleProfileChanged());
        handleProfileChanged();
        handleSourceChanged();
        OperationPages.install(asicAccordion);
    }

    @FXML private void handleChooseInput() { chooseInput(asicInputPathField, "Select ASiC payload"); }
    @FXML private void handleChoosePkcs12() { chooseInput(asicPkcs12PathField, "Select PKCS#12 signing key"); }
    @FXML private void handleChooseTrustStore() { chooseInput(asicTrustStorePathField, "Select local truststore"); }

    @FXML private void handleChooseRevocationFiles() {
        FileChooser chooser = new FileChooser(); chooser.setTitle(UiText.localize("Select local CRL/OCSP evidence"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("CRL / OCSP evidence"), "*.crl", "*.pem", "*.der", "*.ocsp", "*.resp"));
        List<File> selected = chooser.showOpenMultipleDialog(owner());
        if (selected != null && !selected.isEmpty()) { asicRevocationFiles = List.copyOf(selected); asicRevocationFilesField.setText(UiText.localize(selected.size()+" evidence file(s) selected")); }
    }

    @FXML private void handleProfileChanged() {
        boolean tsa = asicLevelCombo != null && asicLevelCombo.getSelectionModel().getSelectedIndex() > 0;
        setVisibleManaged(asicTsaBox, tsa);
        if (tsa && asicTsaUrlField.getText().isBlank()) asicTsaUrlField.setText(com.cryptocarver.model.AppSettings.getInstance().getCustomTsaUrl());
    }

    @FXML
    private void handleChooseAsicEPayloads() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(UiText.localize("Select ASiC-E payload files (one or more)"));
        List<File> selected = chooser.showOpenMultipleDialog(owner());
        if (selected == null || selected.isEmpty()) return;
        asicEPayloads = List.copyOf(selected);
        if (asicEPayloadsField != null) asicEPayloadsField.setText(UiText.localize(asicEPayloads.size() + " payload file(s) selected"));
    }

    @FXML
    private void handleSourceChanged() {
        boolean tokenSource = asicSourcePkcs11Radio != null && asicSourcePkcs11Radio.isSelected();
        setVisibleManaged(asicLocalKeyBox, !tokenSource);
        setVisibleManaged(asicPkcs11Box, tokenSource);
    }

    @FXML
    private void handleReset() {
        ModuleResetPolicy.apply(asicRoot, ModuleResetPolicy.Action.RESET_DEFAULTS,
                this::clearModuleData, this::restoreSafeDefaults);
        if (statusReporter != null) statusReporter.updateStatus(t("module.common.resetStatus"));
    }

    @FXML
    private void handleClear() {
        ModuleResetPolicy.apply(asicRoot, ModuleResetPolicy.Action.CLEAR, this::clearModuleData, null);
        if (statusReporter != null) statusReporter.updateStatus(t("module.common.clearStatus"));
    }

    private void clearModuleData() {
        ModuleResetPolicy.clearTextInputs(asicRoot);
        asicEPayloads = List.of();
        asicRevocationFiles = List.of();
        if (asicPkcs11AliasCombo != null) asicPkcs11AliasCombo.getItems().clear();
        if (asicResultArea != null) asicResultArea.clear();
    }

    private void restoreSafeDefaults() {
        if (asicSourceLocalRadio != null) asicSourceLocalRadio.setSelected(true);
        asicFormatCombo.getSelectionModel().selectFirst(); asicLevelCombo.getSelectionModel().selectFirst();
        asicOnlineRevocationCheck.setSelected(false); handleProfileChanged();
        handleSourceChanged();
    }

    @FXML
    private void handleLoadTokenKeys() {
        try {
            List<String> aliases = com.cryptocarver.crypto.hsm.Pkcs11SessionManager.getInstance()
                    .requireSession().listPrivateKeysWithCertificate();
            if (aliases.isEmpty()) throw new FieldValidationException(
                    t("module.asic.feedback.noTokenKeys"), "asicPkcs11AliasCombo");
            asicPkcs11AliasCombo.getItems().setAll(aliases);
            asicPkcs11AliasCombo.getSelectionModel().selectFirst();
        } catch (FieldValidationException validation) {
            showValidation(validation);
        } catch (Exception error) {
            showError("ASiC-S PKCS#11", error.getMessage());
        }
    }

    @FXML
    private void handleChooseOutput() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(UiText.localize("Save ASiC-S container (new file required)"));
        chooser.setInitialFileName("signed-container.asics");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("ASiC-S containers"), "*.asics", "*.zip"));
        File file = chooser.showSaveDialog(owner());
        if (file != null) asicOutputPathField.setText(file.getAbsolutePath());
    }

    @FXML
    private void handleCreate() {
        char[] password = password();
        try {
            File input = requireFile(asicInputPathField, "ASiC payload");
            File output = requireNewFile(asicOutputPathField, "ASiC output");
            byte[] payload = readBounded(input, "asicInputPathField");
            boolean tokenSource = asicSourcePkcs11Radio != null && asicSourcePkcs11Radio.isSelected();
            byte[] container;
            if (tokenSource) {
                container = com.cryptocarver.crypto.hsm.Pkcs11SessionManager.getInstance().requireSession()
                        .signAsicS(selectedTokenAlias(), payload, input.getName(), format(),
                        level(), asicTsaUrlField.getText(),
                        asicRevocationFiles, asicOnlineRevocationCheck.isSelected());
            } else {
                File pkcs12 = requireFile(asicPkcs12PathField, "PKCS#12 signing key");
                container = AsicOperations.signAsicS(payload, input.getName(), pkcs12, password,
                        format(), level(), asicTsaUrlField.getText(),
                        asicRevocationFiles, asicOnlineRevocationCheck.isSelected());
            }
            Files.write(output.toPath(), container, java.nio.file.StandardOpenOption.CREATE_NEW);
            AsicOperations.AsicInspection inspection = AsicOperations.inspectAndVerify(container);
            asicResultArea.setText("ASiC-S written to: " + output.getName() + "\nPayload: " + inspection.payloadName()
                    + "\nSignature: " + (inspection.signatureValid() ? "VALID" : "INVALID")
                    + "\nDSS format: " + inspection.cadesProfile());
            publish("ASiC-S Create" + (tokenSource ? " (PKCS#11)" : ""), input, output, inspection);
        } catch (FieldValidationException validation) {
            showValidation(validation);
        } catch (Exception error) {
            showError("ASiC-S creation", t("module.asic.feedback.operation", "ASiC-S creation", error.getMessage()));
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    @FXML
    private void handleInspect() {
        char[] trustStorePassword = trustStorePassword();
        try {
            File input = requireFile(asicInputPathField, "ASiC container");
            byte[] container = readBounded(input, "asicInputPathField");
            String mimeType = AsicOperations.detectDeclaredMimeType(container);
            KeyStore trustStore = loadOptionalTrustStore(trustStorePassword);
            if (AsicOperations.ASIC_E_MIME_TYPE.equals(mimeType)) {
                AsicOperations.AsicEInspection inspection = AsicOperations.inspectAndVerifyE(container,
                        trustStore);
                asicResultArea.setText("ASiC-E inspection\nPayloads: " + inspection.payloadCount()
                        + "\nEntries: " + inspection.entryCount()
                        + "\nManifest hashes: " + (inspection.manifestDigestsValid() ? "VALID" : "INVALID")
                        + "\nSignature reference: " + (inspection.signatureReferenceValid() ? "VALID" : "INVALID")
                        + "\nSignature: " + (inspection.signatureValid() ? "VALID" : "INVALID")
                        + "\nDSS format: " + inspection.cadesProfile()
                        + "\nTrust chain (local): " + inspection.trustState() + " — " + inspection.trustDetails()
                        + "\n\nRevocation and LTV are not evaluated by this local ASiC-E inspection.");
                if (statusReporter != null) statusReporter.publish(OperationResult.forOperation("ASiC-E Inspect")
                        .detail("Container type", "ASiC-E")
                        .detail("Payloads", String.valueOf(inspection.payloadCount()))
                        .detail("Entries", String.valueOf(inspection.entryCount()))
                        .detail("Manifest hashes", inspection.manifestDigestsValid() ? "VALID" : "INVALID")
                        .detail("Signature reference", inspection.signatureReferenceValid() ? "VALID" : "INVALID")
                        .detail("DSS format", inspection.cadesProfile())
                        .detail("Signature", inspection.signatureValid() ? "VALID" : "INVALID")
                        .detail("Certificate binding", inspection.certificateBindingValid() ? "VALID" : "INVALID")
                        .detail("Trust chain", inspection.trustState().name())
                        .detail("Trust details", inspection.trustDetails())
                        .detail("Revocation / LTV", "NOT EVALUATED (offline inspection)")
                        .status(t("module.asic.feedback.statusInspected", "ASiC-E")).build());
            } else if (AsicOperations.MIME_TYPE.equals(mimeType)) {
                AsicOperations.AsicInspection inspection = AsicOperations.inspectAndVerify(container, trustStore);
                asicResultArea.setText("ASiC-S inspection\nPayload: " + inspection.payloadName()
                        + "\nEntries: " + inspection.entryCount()
                        + "\nMimetype: " + (inspection.mimeTypeValid() ? "VALID" : "INVALID")
                        + "\nDSS format: " + inspection.cadesProfile()
                        + "\nSignature: " + (inspection.signatureValid() ? "VALID" : "INVALID")
                        + "\nCertificate binding: " + (inspection.certificateBindingValid() ? "VALID" : "INVALID")
                        + "\nTrust chain (local): " + inspection.trustState() + " — " + inspection.trustDetails()
                        + "\n\nRevocation and LTV are not evaluated by this local ASiC-S inspection.");
                if (statusReporter != null) statusReporter.publish(OperationResult.forOperation("ASiC-S Inspect")
                        .detail("Container type", "ASiC-S")
                        .detail("Payload", inspection.payloadName())
                        .detail("Entries", String.valueOf(inspection.entryCount()))
                        .detail("Mimetype", inspection.mimeTypeValid() ? "VALID" : "INVALID")
                        .detail("DSS format", inspection.cadesProfile())
                        .detail("Signature", inspection.signatureValid() ? "VALID" : "INVALID")
                        .detail("Certificate binding", inspection.certificateBindingValid() ? "VALID" : "INVALID")
                        .detail("Trust chain", inspection.trustState().name())
                        .detail("Trust details", inspection.trustDetails())
                        .detail("Revocation / LTV", "NOT EVALUATED (offline inspection)")
                        .status(t("module.asic.feedback.statusInspected", "ASiC-S")).build());
            } else {
                throw new FieldValidationException(t("module.asic.feedback.mime", mimeType), "asicInputPathField");
            }
        } catch (FieldValidationException validation) {
            showValidation(validation);
        } catch (Exception error) {
            showError("ASiC-S inspection", t("module.asic.feedback.operation", "ASiC-S inspection", error.getMessage()));
        } finally {
            Arrays.fill(trustStorePassword, '\0');
        }
    }

    /** Creates the CAdES ASiC-E baseline with one manifest covering every selected payload. */
    @FXML
    private void handleCreateE() {
        char[] password = password();
        try {
            if (asicEPayloads.isEmpty()) throw new FieldValidationException(
                    t("module.asic.feedback.payloads"), "asicEPayloadsField");
            File output = requireNewFile(asicOutputPathField, "ASiC-E output");
            java.util.Map<String, byte[]> payloads = new java.util.LinkedHashMap<>();
            for (File payload : asicEPayloads) {
                payloads.put(payload.getName(), readBounded(payload, "asicEPayloadsField"));
            }
            boolean tokenSource = asicSourcePkcs11Radio != null && asicSourcePkcs11Radio.isSelected();
            byte[] container;
            if (tokenSource) {
                container = com.cryptocarver.crypto.hsm.Pkcs11SessionManager.getInstance().requireSession()
                        .signAsicE(selectedTokenAlias(), payloads, format(), level(), asicTsaUrlField.getText(),
                        asicRevocationFiles, asicOnlineRevocationCheck.isSelected());
            } else {
                File pkcs12 = requireFile(asicPkcs12PathField, "PKCS#12 signing key");
                container = AsicOperations.signAsicE(payloads, pkcs12, password,
                        format(), level(), asicTsaUrlField.getText(),
                        asicRevocationFiles, asicOnlineRevocationCheck.isSelected());
            }
            Files.write(output.toPath(), container, java.nio.file.StandardOpenOption.CREATE_NEW);
            AsicOperations.AsicEInspection inspection = AsicOperations.inspectAndVerifyE(container);
            asicResultArea.setText("ASiC-E written to: " + output.getName() + "\nPayloads: " + inspection.payloadCount()
                    + "\nManifest hashes: " + (inspection.manifestDigestsValid() ? "VALID" : "INVALID")
                    + "\nSignature: " + (inspection.signatureValid() ? "VALID" : "INVALID")
                    + "\nDSS format: " + inspection.cadesProfile());
            if (statusReporter != null) statusReporter.publish(OperationResult.forOperation("ASiC-E Create" + (tokenSource ? " (PKCS#11)" : ""))
                    .detail("Container type", "ASiC-E")
                    .detail("Payloads", String.valueOf(inspection.payloadCount()))
                    .detail("Container", output.getName())
                    .detail("Manifest hashes", inspection.manifestDigestsValid() ? "VALID" : "INVALID")
                    .detail("Signature reference", inspection.signatureReferenceValid() ? "VALID" : "INVALID")
                    .detail("CAdES profile", inspection.cadesProfile())
                    .detail("Certificate binding", inspection.certificateBindingValid() ? "VALID" : "INVALID")
                    .detail("Trust chain", "NOT EVALUATED (creation)")
                    .status(t("module.asic.feedback.statusCreated", "experimental ASiC-E")).build());
        } catch (FieldValidationException validation) {
            showValidation(validation);
        } catch (Exception error) {
            showError("ASiC-E creation", t("module.asic.feedback.operation", "ASiC-E creation", error.getMessage()));
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void chooseInput(TextField field, String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        File file = chooser.showOpenDialog(owner());
        if (file != null) field.setText(file.getAbsolutePath());
    }

    private javafx.stage.Window owner() {
        return asicResultArea == null || asicResultArea.getScene() == null ? null : asicResultArea.getScene().getWindow();
    }

    private static byte[] readBounded(File file, String fieldKey) throws Exception {
        if (Files.size(file.toPath()) > MAX_BYTES) throw new FieldValidationException(
                com.cryptocarver.service.I18nService.getInstance()
                        .text("module.asic.feedback.fileTooLarge"), fieldKey);
        return Files.readAllBytes(file.toPath());
    }

    private static File requireFile(TextField field, String label) {
        String fieldKey = fieldKeyForLabel(label);
        if (field == null || field.getText().isBlank()) throw new FieldValidationException(
                com.cryptocarver.service.I18nService.getInstance().text("module.asic.feedback.required", com.cryptocarver.service.ErrorWords.fieldName(label)), fieldKey);
        File file = new File(field.getText().trim());
        if (!file.isFile()) throw new FieldValidationException(
                com.cryptocarver.service.I18nService.getInstance().text("module.asic.feedback.fileMissing", com.cryptocarver.service.ErrorWords.fieldName(label)), fieldKey);
        return file;
    }

    private static File requireNewFile(TextField field, String label) {
        String fieldKey = fieldKeyForLabel(label);
        if (field == null || field.getText().isBlank()) throw new FieldValidationException(
                com.cryptocarver.service.I18nService.getInstance().text("module.asic.feedback.required", com.cryptocarver.service.ErrorWords.fieldName(label)), fieldKey);
        File file = new File(field.getText().trim());
        if (Files.exists(file.toPath())) throw new FieldValidationException(
                com.cryptocarver.service.I18nService.getInstance().text("module.asic.feedback.outputExists", com.cryptocarver.service.ErrorWords.fieldName(label)), fieldKey);
        return file;
    }

    private static String fieldKeyForLabel(String label) {
        if (label == null) return null;
        String normalized = label.toLowerCase(java.util.Locale.ROOT);
        if (normalized.contains("output")) return "asicOutputPathField";
        if (label.contains("PKCS#12")) return "asicPkcs12PathField";
        if (label.contains("Truststore")) return "asicTrustStorePathField";
        return "asicInputPathField";
    }

    private char[] password() {
        return asicPasswordField == null || asicPasswordField.getText() == null ? new char[0] : asicPasswordField.getText().toCharArray();
    }

    private char[] trustStorePassword() {
        return asicTrustStorePasswordField == null || asicTrustStorePasswordField.getText() == null
                ? new char[0] : asicTrustStorePasswordField.getText().toCharArray();
    }

    private KeyStore loadOptionalTrustStore(char[] password) throws Exception {
        if (asicTrustStorePathField == null || asicTrustStorePathField.getText().isBlank()) return null;
        File trustStore = requireFile(asicTrustStorePathField, "Truststore");
        String name = trustStore.getName().toLowerCase(java.util.Locale.ROOT);
        KeyStore keyStore = KeyStore.getInstance(name.endsWith(".p12") || name.endsWith(".pfx") ? "PKCS12" : "JKS");
        try (var input = Files.newInputStream(trustStore.toPath())) {
            keyStore.load(input, password);
        }
        return keyStore;
    }

    private String selectedTokenAlias() {
        if (asicPkcs11AliasCombo == null || asicPkcs11AliasCombo.getValue() == null
                || asicPkcs11AliasCombo.getValue().isBlank()) {
            throw new FieldValidationException(t("module.asic.feedback.tokenKey"), "asicPkcs11AliasCombo");
        }
        return asicPkcs11AliasCombo.getValue();
    }

    private String format() { return asicFormatCombo.getSelectionModel().getSelectedIndex() == 1 ? "XAdES" : "CAdES"; }
    private String level() {
        return switch (asicLevelCombo.getSelectionModel().getSelectedIndex()) {
            case 0 -> "B";
            case 1 -> "T";
            case 2 -> "LT";
            case 3 -> "LTA";
            default -> throw new IllegalArgumentException("Unsupported ASiC level");
        };
    }

    private void showValidation(FieldValidationException validation) {
        InlineValidationSupport.showValidation(statusReporter, t("preflight.title"), validation.getMessage(),
                t("preflight.remedy.input"), validation);
    }

    private static void setVisibleManaged(javafx.scene.Node node, boolean value) {
        if (node == null) return;
        node.setVisible(value);
        node.setManaged(value);
    }

    private void publish(String operation, File input, File output, AsicOperations.AsicInspection inspection) {
        if (statusReporter != null) statusReporter.publish(OperationResult.forOperation(operation)
                .detail("Container type", "ASiC-S")
                .detail("Payload", input.getName()).detail("Container", output.getName())
                .detail("CAdES profile", inspection.cadesProfile())
                .detail("CAdES signature", inspection.signatureValid() ? "VALID" : "INVALID")
                .detail("Certificate binding", inspection.certificateBindingValid() ? "VALID" : "INVALID")
                .detail("Trust chain", "NOT EVALUATED (creation)")
                .status(t("module.asic.feedback.statusCreated", "ASiC-S")).build());
    }

    private void showError(String title, String message) {
        if (statusReporter != null) statusReporter.showError(title, message);
    }
}
