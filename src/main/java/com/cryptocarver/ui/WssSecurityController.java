package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.crypto.WssSecurityOperations;
import com.cryptocarver.crypto.WssUsernameTokenOperations;
import com.cryptocarver.crypto.WssEncryptionOperations;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Enumeration;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class WssSecurityController {
    private final DialogService dialogService = new DialogService();

    private static final Logger LOG = LoggerFactory.getLogger(WssSecurityController.class);

    private StatusReporter statusReporter;

    @FXML private VBox wssSecurityContainer;
    @FXML private Accordion wssAccordion;
    private ModuleI18n.Binding moduleI18n;

    private String t(String key, Object... args) {
        return com.cryptocarver.service.I18nService.getInstance().text(key, args);
    }

    // Sign UI
    @FXML private TextArea wssSignInputArea;
    @FXML private ComboBox<String> wssSignAlgorithmCombo;
    @FXML private CheckBox wssIncludeTimestampCheck;
    @FXML private Spinner<Integer> wssTimestampValiditySpinner;
    @FXML private CheckBox wssSignTimestampCheck;
    @FXML private TextField wssSignKeyPathField;
    @FXML private PasswordField wssSignKeyPasswordField;
    @FXML private ComboBox<String> wssSignKeyAliasCombo;
    @FXML private PasswordField wssSignPrivateKeyPasswordField;
    @FXML private TextArea wssSignOutputArea;

    // Verify UI
    @FXML private TextArea wssVerifyInputArea;
    @FXML private TextField wssVerifyTrustStorePathField;
    @FXML private TextArea wssVerifyReportArea;

    // UsernameToken UI
    @FXML private TextArea wssUsernameCreateInputArea;
    @FXML private TextField wssUsernameCreateNameField;
    @FXML private PasswordField wssUsernameCreatePasswordField;
    @FXML private ComboBox<String> wssUsernamePasswordTypeCombo;
    @FXML private Label wssUsernameWarningLabel;
    @FXML private TextArea wssUsernameCreateOutputArea;
    @FXML private TextArea wssUsernameVerifyInputArea;
    @FXML private TextField wssUsernameExpectedNameField;
    @FXML private PasswordField wssUsernameExpectedPasswordField;
    @FXML private Spinner<Integer> wssUsernameMaxAgeSpinner;
    @FXML private TextArea wssUsernameVerifyReportArea;

    // XML Encryption UI
    @FXML private TextArea wssEncryptInputArea;
    @FXML private TextField wssEncryptCertificatePathField;
    @FXML private ComboBox<String> wssEncryptDataAlgorithmCombo;
    @FXML private ComboBox<String> wssEncryptKeyTransportCombo;
    @FXML private Label wssEncryptAlgorithmWarningLabel;
    @FXML private TextArea wssEncryptOutputArea;
    @FXML private TextArea wssEncryptReportArea;
    @FXML private javafx.scene.layout.VBox wssEncryptReportBox;
    @FXML private javafx.scene.layout.VBox wssDecryptReportBox;
    @FXML private TextArea wssDecryptInputArea;
    @FXML private TextField wssDecryptKeyStorePathField;
    @FXML private PasswordField wssDecryptKeyStorePasswordField;
    @FXML private PasswordField wssDecryptPrivateKeyPasswordField;
    @FXML private TextArea wssDecryptOutputArea;
    @FXML private TextArea wssDecryptReportArea;

    /** An empty report has nothing to say. */
    private static void showWithText(javafx.scene.layout.VBox box, TextArea report) {
        box.visibleProperty().bind(report.textProperty().isNotEmpty());
        box.managedProperty().bind(box.visibleProperty());
    }

    @FXML
    public void initialize() {
        moduleI18n = ModuleI18n.bind(wssSecurityContainer, ModuleTextCatalog.wssSecurity());
        for (WssSecurityOperations.WssSignatureAlgorithm algorithm : WssSecurityOperations.WssSignatureAlgorithm.values()) {
            wssSignAlgorithmCombo.getItems().add(algorithm.displayName());
        }
        wssSignAlgorithmCombo.getSelectionModel().selectFirst();
        wssTimestampValiditySpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 1440, 5));
        wssTimestampValiditySpinner.setEditable(true);
        wssTimestampValiditySpinner.disableProperty().bind(wssIncludeTimestampCheck.selectedProperty().not());
        wssSignTimestampCheck.disableProperty().bind(wssIncludeTimestampCheck.selectedProperty().not());
        for (WssUsernameTokenOperations.PasswordType type : WssUsernameTokenOperations.PasswordType.values()) {
            wssUsernamePasswordTypeCombo.getItems().add(type.displayName());
        }
        wssUsernamePasswordTypeCombo.getSelectionModel().select(
                WssUsernameTokenOperations.PasswordType.PASSWORD_DIGEST.displayName());
        wssUsernamePasswordTypeCombo.valueProperty().addListener((observable, oldValue, newValue) ->
                updateUsernameTokenWarning(newValue));
        updateUsernameTokenWarning(wssUsernamePasswordTypeCombo.getValue());
        wssUsernameMaxAgeSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 86_400, 300));
        wssUsernameMaxAgeSpinner.setEditable(true);
        for (WssEncryptionOperations.DataEncryptionAlgorithm algorithm
                : WssEncryptionOperations.DataEncryptionAlgorithm.values()) {
            wssEncryptDataAlgorithmCombo.getItems().add(algorithm.displayName());
        }
        wssEncryptDataAlgorithmCombo.getSelectionModel().select(
                WssEncryptionOperations.DataEncryptionAlgorithm.AES_256_GCM.displayName());
        for (WssEncryptionOperations.KeyTransportAlgorithm algorithm
                : WssEncryptionOperations.KeyTransportAlgorithm.values()) {
            wssEncryptKeyTransportCombo.getItems().add(algorithm.displayName());
        }
        wssEncryptKeyTransportCombo.getSelectionModel().select(
                WssEncryptionOperations.KeyTransportAlgorithm.RSA_OAEP_SHA256.displayName());
        wssEncryptDataAlgorithmCombo.valueProperty().addListener((observable, oldValue, newValue) ->
                updateEncryptionWarning(newValue));
        updateEncryptionWarning(wssEncryptDataAlgorithmCombo.getValue());
        showWithText(wssEncryptReportBox, wssEncryptReportArea);
        showWithText(wssDecryptReportBox, wssDecryptReportArea);
        OperationPages.install(wssAccordion);
    }

    public void initModule(StatusReporter reporter) {
        this.statusReporter = reporter;
    }

    public void expandAccordionPane(String paneName) {
        if (wssAccordion == null) return;
        for (TitledPane pane : wssAccordion.getPanes()) {
            if (ModulePaneMatcher.matches(pane, paneName, ModuleTextCatalog.wssSecurity())) {
                wssAccordion.setExpandedPane(pane);
                break;
            }
        }
    }

    public void fillClipboardInput(String value) {
        if (wssVerifyInputArea != null) wssVerifyInputArea.setText(value);
    }

    @FXML
    public void handleReset() {
        ModuleResetPolicy.apply(wssSecurityContainer, ModuleResetPolicy.Action.RESET_DEFAULTS,
                this::clearModuleData, this::restoreSafeDefaults);
        if (statusReporter != null) statusReporter.updateStatus(t("module.wss.resetStatus"));
    }

    @FXML
    public void handleClear() {
        ModuleResetPolicy.apply(wssSecurityContainer, ModuleResetPolicy.Action.CLEAR,
                this::clearModuleData, null);
        if (statusReporter != null) statusReporter.updateStatus(t("module.wss.clearStatus"));
    }

    private void clearModuleData() {
        ModuleResetPolicy.clearTextInputs(wssSecurityContainer);
    }

    private void restoreSafeDefaults() {
        if (wssIncludeTimestampCheck != null) wssIncludeTimestampCheck.setSelected(false);
        if (wssSignTimestampCheck != null) wssSignTimestampCheck.setSelected(false);
        if (wssSignAlgorithmCombo != null) wssSignAlgorithmCombo.getSelectionModel().selectFirst();
        if (wssUsernamePasswordTypeCombo != null) wssUsernamePasswordTypeCombo.setValue(
                WssUsernameTokenOperations.PasswordType.PASSWORD_DIGEST.displayName());
        if (wssEncryptDataAlgorithmCombo != null) wssEncryptDataAlgorithmCombo.setValue(
                WssEncryptionOperations.DataEncryptionAlgorithm.AES_256_GCM.displayName());
        if (wssEncryptKeyTransportCombo != null) wssEncryptKeyTransportCombo.setValue(
                WssEncryptionOperations.KeyTransportAlgorithm.RSA_OAEP_SHA256.displayName());
        if (wssTimestampValiditySpinner != null && wssTimestampValiditySpinner.getValueFactory() != null) {
            wssTimestampValiditySpinner.getValueFactory().setValue(5);
        }
        if (wssUsernameMaxAgeSpinner != null && wssUsernameMaxAgeSpinner.getValueFactory() != null) {
            wssUsernameMaxAgeSpinner.getValueFactory().setValue(300);
        }
    }

    @FXML
    private void handleBrowseWssSignInput() {
        File f = chooseFile("Select SOAP XML to Sign");
        if (f != null) {
            try {
                wssSignInputArea.setText(Files.readString(f.toPath()));
            } catch (Exception e) {
                showError(t("module.wss.readFailed", e.getMessage()));
            }
        }
    }

    @FXML
    private void handleBrowseWssKey() {
        File f = chooseFile("Select KeyStore (JKS/PKCS12)");
        if (f != null) {
            wssSignKeyPathField.setText(f.getAbsolutePath());
        }
    }

    @FXML
    private void handleLoadWssKeys() {
        String path = wssSignKeyPathField.getText();
        String pass = wssSignKeyPasswordField.getText();
        if (path == null || path.trim().isEmpty()) {
            showError(t("module.wss.feedback.keyStoreRequired"), "wssSignKeyPathField");
            return;
        }

        try {
            KeyStore ks = loadKeyStore(path, pass.toCharArray());
            wssSignKeyAliasCombo.getItems().clear();
            Enumeration<String> aliases = ks.aliases();
            while (aliases.hasMoreElements()) {
                String alias = aliases.nextElement();
                if (ks.isKeyEntry(alias)) {
                    wssSignKeyAliasCombo.getItems().add(alias);
                }
            }
            if (!wssSignKeyAliasCombo.getItems().isEmpty()) {
                wssSignKeyAliasCombo.getSelectionModel().selectFirst();
            } else {
                showError(t("module.wss.feedback.keyAliasRequired"), "wssSignKeyAliasCombo");
            }
        } catch (Exception e) {
            LOG.error("Failed to load WSS KeyStore", e);
            showError(t("module.wss.feedback.keyStoreLoad", e.getMessage()));
        }
    }

    @FXML
    private void handleSignWSS() {
        String xml = wssSignInputArea.getText();
        String path = wssSignKeyPathField.getText();
        String ksPass = wssSignKeyPasswordField.getText();
        String alias = wssSignKeyAliasCombo.getValue();
        String keyPassStr = wssSignPrivateKeyPasswordField.getText();

        if (xml == null || xml.trim().isEmpty()) {
            showError(t("module.wss.error.soapToSign"), "wssSignInputArea");
            return;
        }
        if (path == null || path.trim().isEmpty() || alias == null) {
            showError(t("module.wss.error.keyStoreAlias"), "wssSignKeyPathField");
            return;
        }

        char[] keyPass = (keyPassStr == null || keyPassStr.isEmpty()) ? ksPass.toCharArray() : keyPassStr.toCharArray();

        try {
            KeyStore ks = loadKeyStore(path, ksPass.toCharArray());
            WssSecurityOperations.WssSignatureAlgorithm algorithm =
                    WssSecurityOperations.WssSignatureAlgorithm.fromDisplayName(wssSignAlgorithmCombo.getValue());
            WssSecurityOperations.WssTimestampOptions timestampOptions = wssIncludeTimestampCheck.isSelected()
                    ? new WssSecurityOperations.WssTimestampOptions(true,
                            wssTimestampValiditySpinner.getValue(), wssSignTimestampCheck.isSelected())
                    : WssSecurityOperations.WssTimestampOptions.disabled();
            String signedXml = WssSecurityOperations.signSoapBody(
                    xml, ks, alias, keyPass, algorithm, timestampOptions);
            wssSignOutputArea.setText(signedXml);
            if (statusReporter != null) {
                statusReporter.updateStatus(t("module.wss.status.signed"));
            }
        } catch (Exception e) {
            LOG.error("WSS Sign Error", e);
            showError(t("module.wss.error.generic", e.getMessage()));
        }
    }

    @FXML
    private void handleSaveSignedWss() {
        String xml = wssSignOutputArea.getText();
        if (xml == null || xml.isEmpty()) {
            return;
        }
        File f = saveFile("Save Signed SOAP XML");
        if (f != null) {
            try {
                Files.writeString(f.toPath(), xml);
                if (statusReporter != null) {
                    statusReporter.updateStatus(t("module.wss.feedback.statusSaved", f.getName()));
                }
            } catch (Exception e) {
                showError(t("module.wss.saveFailed", e.getMessage()));
            }
        }
    }

    @FXML
    private void handleBrowseWssVerifyInput() {
        File f = chooseFile("Select Signed SOAP XML");
        if (f != null) {
            try {
                wssVerifyInputArea.setText(Files.readString(f.toPath()));
            } catch (Exception e) {
                showError(t("module.wss.readFailed", e.getMessage()));
            }
        }
    }

    @FXML
    private void handleBrowseWssTrustStore() {
        File f = chooseFile("Select Trusted Certificate (PEM/DER)");
        if (f != null) {
            wssVerifyTrustStorePathField.setText(f.getAbsolutePath());
        }
    }

    @FXML
    private void handleVerifyWSS() {
        String xml = wssVerifyInputArea.getText();
        String certPath = wssVerifyTrustStorePathField.getText();

        if (xml == null || xml.trim().isEmpty()) {
            showError(t("module.wss.inputRequired"), "wssVerifyInputArea");
            return;
        }

        try {
            X509Certificate cert = null;
            if (certPath != null && !certPath.trim().isEmpty()) {
                CertificateFactory cf = CertificateFactory.getInstance("X.509");
                try (FileInputStream fis = new FileInputStream(certPath)) {
                    cert = (X509Certificate) cf.generateCertificate(fis);
                }
            }

            WssSecurityOperations.WssVerificationResult res = WssSecurityOperations.verifySoapSignature(xml, cert);

            showVerdict(wssVerifyReportArea, "wssVerifyInputArea", xml, switch (res.getStatus()) {
                case VALID -> Boolean.TRUE;
                case INVALID -> Boolean.FALSE;
                default -> null;
            }, res.getMessage(), res.getTechnicalDetails());

        } catch (Exception e) {
            LOG.error("WSS Verify Error", e);
            noReport(wssVerifyReportArea, e.getMessage(), null, e);
        }
    }

    /** Yes, no, or null when it could not be checked at all, which is an error and not an answer. */
    private void showVerdict(TextArea report, String inputField, String input, Boolean valid, String message, String details) {
        if (valid == null) {
            noReport(report, message, inputField, null);
            return;
        }
        report.setText(message + (details == null || details.isBlank() ? "" : "\n\n" + details));
        ResultCard.verdict(report, input == null ? 0 : input.getBytes(StandardCharsets.UTF_8).length, valid);
        if (statusReporter != null) statusReporter.updateStatus(t(valid ? "module.wss.status.valid" : "module.wss.status.invalid"));
    }

    private void noReport(TextArea report, String reason, String fieldKey, Exception cause) {
        InlineValidationSupport.noResult(statusReporter, report, reason, fieldKey, cause);
    }

    @FXML
    private void handleBrowseUsernameCreateInput() {
        loadXmlInto("Select SOAP XML", wssUsernameCreateInputArea);
    }

    @FXML
    private void handleBrowseUsernameVerifyInput() {
        loadXmlInto("Select SOAP XML with UsernameToken", wssUsernameVerifyInputArea);
    }

    @FXML
    private void handleAddUsernameToken() {
        if (missing(wssUsernameCreateInputArea, "module.wss.error.soapForToken", "wssUsernameCreateInputArea")
                || missing(wssUsernameCreateNameField, "module.wss.error.username", "wssUsernameCreateNameField")
                || missing(wssUsernameCreatePasswordField, "module.wss.error.password", "wssUsernameCreatePasswordField")) {
            return;
        }
        char[] password = wssUsernameCreatePasswordField.getText().toCharArray();
        try {
            WssUsernameTokenOperations.PasswordType type =
                    WssUsernameTokenOperations.PasswordType.fromDisplayName(
                            wssUsernamePasswordTypeCombo.getValue());
            String secured = WssUsernameTokenOperations.addUsernameToken(
                    wssUsernameCreateInputArea.getText(), wssUsernameCreateNameField.getText(), password, type);
            wssUsernameCreateOutputArea.setText(secured);
            if (statusReporter != null) statusReporter.updateStatus(t("module.wss.status.usernameAdded"));
        } catch (Exception e) {
            LOG.error("WSS UsernameToken creation error", e);
            showError(t("module.wss.error.generic", e.getMessage()));
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    @FXML
    private void handleSaveUsernameTokenXml() {
        String xml = wssUsernameCreateOutputArea.getText();
        if (xml == null || xml.isBlank()) return;
        File file = saveFile("Save SOAP XML with UsernameToken");
        if (file != null) {
            try {
                Files.writeString(file.toPath(), xml);
                if (statusReporter != null) statusReporter.updateStatus(t("module.wss.status.saved", file.getName()));
            } catch (Exception e) {
                showError(t("module.wss.saveFailed", e.getMessage()));
            }
        }
    }

    @FXML
    private void handleVerifyUsernameToken() {
        if (missing(wssUsernameVerifyInputArea, "module.wss.error.soapWithToken", "wssUsernameVerifyInputArea")
                || missing(wssUsernameExpectedNameField, "module.wss.error.username", "wssUsernameExpectedNameField")
                || missing(wssUsernameExpectedPasswordField, "module.wss.error.password", "wssUsernameExpectedPasswordField")) {
            return;
        }
        char[] password = wssUsernameExpectedPasswordField.getText().toCharArray();
        try {
            WssUsernameTokenOperations.VerificationResult result =
                    WssUsernameTokenOperations.verifyUsernameToken(
                            wssUsernameVerifyInputArea.getText(), wssUsernameExpectedNameField.getText(),
                            password, wssUsernameMaxAgeSpinner.getValue());
            showVerdict(wssUsernameVerifyReportArea, "wssUsernameVerifyInputArea", wssUsernameVerifyInputArea.getText(),
                    switch (result.status()) {
                        case VALID -> Boolean.TRUE;
                        case INVALID -> Boolean.FALSE;
                        case ERROR -> null;
                    }, result.message(), result.technicalDetails());
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void updateUsernameTokenWarning(String passwordType) {
        boolean text = WssUsernameTokenOperations.PasswordType.PASSWORD_TEXT.displayName().equals(passwordType);
        wssUsernameWarningLabel.setText(UiText.localize(text
                ? "PasswordText exposes the password in the SOAP message. Use only over authenticated TLS."
                : "PasswordDigest uses the UsernameToken Profile SHA-1 digest formula with a fresh nonce and Created value."));
        wssUsernameWarningLabel.setStyle(text
                ? "-fx-text-fill: -cc-danger; -fx-font-weight: bold;"
                : "-fx-text-fill: -cc-text-secondary;");
    }

    @FXML
    private void handleBrowseWssEncryptInput() {
        loadXmlInto("Select SOAP XML to Encrypt", wssEncryptInputArea);
    }

    @FXML
    private void handleBrowseWssEncryptCertificate() {
        File file = chooseFile("Select Recipient X.509 Certificate");
        if (file != null) wssEncryptCertificatePathField.setText(file.getAbsolutePath());
    }

    @FXML
    private void handleEncryptSoapBody() {
        if (missing(wssEncryptInputArea, "module.wss.error.soapToEncrypt", "wssEncryptInputArea")
                || missingFile(wssEncryptCertificatePathField, "module.wss.error.recipientCertificate", "wssEncryptCertificatePathField")) {
            return;
        }
        try {
            X509Certificate certificate;
            try (FileInputStream input = new FileInputStream(wssEncryptCertificatePathField.getText())) {
                certificate = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
            }
            WssEncryptionOperations.OperationResult result = WssEncryptionOperations.encryptSoapBody(
                    wssEncryptInputArea.getText(), certificate,
                    WssEncryptionOperations.DataEncryptionAlgorithm.fromDisplayName(
                            wssEncryptDataAlgorithmCombo.getValue()),
                    WssEncryptionOperations.KeyTransportAlgorithm.fromDisplayName(
                            wssEncryptKeyTransportCombo.getValue()));
            renderEncryptionResult(result, wssEncryptOutputArea, wssEncryptReportArea, "wssEncryptInputArea");
        } catch (Exception e) {
            LOG.error("WSS encryption error", e);
            wssEncryptOutputArea.clear();
            noReport(wssEncryptReportArea, e.getMessage(), null, e);
        }
    }

    @FXML
    private void handleSaveEncryptedSoap() {
        saveXmlFrom(wssEncryptOutputArea, "Save Encrypted SOAP XML");
    }

    @FXML
    private void handleBrowseWssDecryptInput() {
        loadXmlInto("Select Encrypted SOAP XML", wssDecryptInputArea);
    }

    @FXML
    private void handleBrowseWssDecryptKeyStore() {
        File file = chooseFile("Select Decryption KeyStore (JKS/PKCS12)");
        if (file != null) wssDecryptKeyStorePathField.setText(file.getAbsolutePath());
    }

    @FXML
    private void handleDecryptSoapBody() {
        if (missing(wssDecryptInputArea, "module.wss.error.soapToDecrypt", "wssDecryptInputArea")
                || missingFile(wssDecryptKeyStorePathField, "module.wss.error.decryptKeyStore", "wssDecryptKeyStorePathField")) {
            return;
        }
        char[] storePassword = wssDecryptKeyStorePasswordField.getText().toCharArray();
        String keyPasswordText = wssDecryptPrivateKeyPasswordField.getText();
        char[] keyPassword = keyPasswordText == null || keyPasswordText.isEmpty()
                ? Arrays.copyOf(storePassword, storePassword.length) : keyPasswordText.toCharArray();
        try {
            KeyStore keyStore = loadKeyStore(wssDecryptKeyStorePathField.getText(), storePassword);
            WssEncryptionOperations.OperationResult result = WssEncryptionOperations.decryptSoapBody(
                    wssDecryptInputArea.getText(), keyStore, keyPassword);
            renderEncryptionResult(result, wssDecryptOutputArea, wssDecryptReportArea, "wssDecryptInputArea");
        } catch (Exception e) {
            LOG.error("WSS decryption error", e);
            wssDecryptOutputArea.clear();
            noReport(wssDecryptReportArea, e.getMessage(), null, e);
        } finally {
            Arrays.fill(storePassword, '\0');
            Arrays.fill(keyPassword, '\0');
        }
    }

    @FXML
    private void handleSaveDecryptedSoap() {
        saveXmlFrom(wssDecryptOutputArea, "Save Decrypted SOAP XML");
    }

    private void updateEncryptionWarning(String algorithmName) {
        WssEncryptionOperations.DataEncryptionAlgorithm algorithm =
                WssEncryptionOperations.DataEncryptionAlgorithm.fromDisplayName(algorithmName);
        wssEncryptAlgorithmWarningLabel.setText(UiText.localize(algorithm.authenticated()
                ? "AES-GCM provides authenticated encryption and is recommended."
                : "AES-CBC does not authenticate the ciphertext. Use only for interoperability testing."));
        wssEncryptAlgorithmWarningLabel.setStyle(algorithm.authenticated()
                ? "-fx-text-fill: -cc-text-secondary;" : "-fx-text-fill: -cc-danger; -fx-font-weight: bold;");
    }

    private void renderEncryptionResult(WssEncryptionOperations.OperationResult result,
                                        TextArea output, TextArea report, String inputField) {
        output.setText(result.xml() == null ? "" : result.xml());
        if (result.status() != WssEncryptionOperations.OperationResult.Status.SUCCESS) {
            noReport(report, result.message(), inputField, null);
            return;
        }
        report.setText(ReportText.localizeLines(result.message() + (result.technicalDetails() == null || result.technicalDetails().isBlank()
                ? "" : "\n\n" + result.technicalDetails())));
        if (statusReporter != null) statusReporter.updateStatus(t(output == wssEncryptOutputArea ? "module.wss.status.encrypted" : "module.wss.status.decrypted"));
    }

    private void saveXmlFrom(TextArea source, String title) {
        String xml = source.getText();
        if (xml == null || xml.isBlank()) return;
        File file = saveFile(title);
        if (file != null) {
            try {
                Files.writeString(file.toPath(), xml);
            } catch (Exception e) {
                showError(t("module.wss.saveFailed", e.getMessage()));
            }
        }
    }

    private void loadXmlInto(String title, TextArea target) {
        File file = chooseFile(title);
        if (file != null) {
            try {
                target.setText(Files.readString(file.toPath()));
            } catch (Exception e) {
                showError(t("module.wss.readFailed", e.getMessage()));
            }
        }
    }

    private KeyStore loadKeyStore(String path, char[] password) throws Exception {
        String type = path.toLowerCase().endsWith(".p12") || path.toLowerCase().endsWith(".pfx") ? "PKCS12" : "JKS";
        KeyStore ks = KeyStore.getInstance(type);
        try (FileInputStream fis = new FileInputStream(path)) {
            ks.load(fis, password);
        }
        return ks;
    }

    private File chooseFile(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        if (wssSecurityContainer != null && wssSecurityContainer.getScene() != null) {
            return chooser.showOpenDialog(wssSecurityContainer.getScene().getWindow());
        }
        return null;
    }

    private File saveFile(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        if (wssSecurityContainer != null && wssSecurityContainer.getScene() != null) {
            return chooser.showSaveDialog(wssSecurityContainer.getScene().getWindow());
        }
        return null;
    }

    /** Whether an entry is empty, once that has been said on the entry itself. */
    private boolean missing(TextInputControl entry, String message, String fieldKey) {
        if (entry.getText() != null && !entry.getText().isBlank()) return false;
        showError(t(message), fieldKey);
        return true;
    }

    /** The same for the path of a file, which also has to be there. */
    private boolean missingFile(TextInputControl entry, String message, String fieldKey) {
        if (missing(entry, message, fieldKey)) return true;
        if (new File(entry.getText().strip()).isFile()) return false;
        showError(t("module.wss.error.fileMissing", entry.getText().strip()), fieldKey);
        return true;
    }

    private void showError(String msg) {
        showError(msg, null);
    }

    private void showError(String msg, String fieldKey) {
        String safeMessage = InlineErrorPresenter.redactSecrets(msg);
        if (statusReporter != null) {
            statusReporter.showError(new UserFacingError(
                    t("module.wss.errorTitle"), safeMessage, safeMessage, fieldKey));
            return;
        }
        dialogService.error(t("module.wss.errorTitle"), safeMessage);
    }
}
