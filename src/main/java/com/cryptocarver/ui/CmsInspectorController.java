package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.crypto.CmsInspectionReport;
import com.cryptocarver.crypto.CmsInspector;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationResult;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Files;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.List;

public class CmsInspectorController {

    @FXML private TitledPane cmsInspectorRoot;
    private ModuleI18n.Binding moduleI18n;

    private String t(String key, Object... args) {
        return com.cryptocarver.service.I18nService.getInstance().text(key, args);
    }

    @FXML private Label cmsFilePathLabel;
    @FXML private TextArea cmsInputArea;
    @FXML private CheckBox cmsDetachedCheck;
    @FXML private HBox cmsDetachedFileBox;
    @FXML private Label cmsContentPathLabel;
    @FXML private TextArea cmsContentArea;
    @FXML private Label truststorePathLabel;
    @FXML private PasswordField truststorePasswordField;
    @FXML private CheckBox cmsOnlineRevocationCheck;
    @FXML private TextArea cmsReportArea;

    private byte[] cmsFileBytes;
    private byte[] contentFileBytes;
    private File truststoreFile;
    private final CmsInspector inspector = new CmsInspector();
    private StatusReporter statusReporter;

    @FXML
    public void initialize() {
        moduleI18n = ModuleI18n.bind(cmsInspectorRoot, ModuleTextCatalog.cmsInspector());
        IngestionUIHelper.bindField(cmsInputArea, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN, com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX, com.cryptocarver.model.MaterialDetectionResult.MaterialType.BASE64);
        // The example is written in the field, and a file loaded before would be read instead of it.
        PageExamples.addPart(cmsInputArea, () -> use(new Loaded(null, null, contentFileBytes,
                cmsContentPathLabel.getText(), truststoreFile, cmsDetachedCheck.isSelected())));
        PageUndo.remember(cmsInspectorRoot, this::loaded, this::use);
    }

    /** What was read from files, which the fields only name, and whether the content is asked for apart. */
    private record Loaded(byte[] cms, String cmsName, byte[] content, String contentName, File truststore, boolean detached) { }

    private Loaded loaded() {
        return new Loaded(cmsFileBytes, cmsFileBytes == null ? null : cmsFilePathLabel.getText(),
                contentFileBytes, contentFileBytes == null ? null : cmsContentPathLabel.getText(),
                truststoreFile, cmsContentArea.isVisible());
    }

    private void use(Loaded files) {
        cmsFileBytes = files.cms();
        cmsInputArea.setEditable(cmsFileBytes == null);
        cmsFilePathLabel.setText(cmsFileBytes == null ? t("module.cms.noFile") : files.cmsName());
        contentFileBytes = files.content();
        cmsContentArea.setEditable(contentFileBytes == null);
        cmsContentPathLabel.setText(contentFileBytes == null ? t("module.cms.noFile") : files.contentName());
        truststoreFile = files.truststore();
        truststorePathLabel.setText(truststoreFile == null ? t("module.cms.noTruststore") : truststoreFile.getName());
        askForContent(files.detached());
    }

    public void init(StatusReporter reporter) {
        this.statusReporter = reporter;
    }

    private com.cryptocarver.crypto.CmsInspectionReport currentReport;

    @FXML
    void handleLoadCmsFile(ActionEvent event) {
        Window window = cmsInputArea.getScene().getWindow();
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(UiText.localize("Select CMS File (DER/PEM)"));
        File file = fileChooser.showOpenDialog(window);
        if (file != null) {
            if (file.length() > 16 * 1024 * 1024) {
                if (statusReporter != null) statusReporter.showError("File Error", t("module.cms.fileTooLarge", "CMS"));
                return;
            }
            try {
                cmsFileBytes = Files.readAllBytes(file.toPath());
                cmsFilePathLabel.setText(file.getName());
                cmsInputArea.setText(file.getName() + " loaded (" + cmsFileBytes.length + " bytes)");
                cmsInputArea.setEditable(false);
            } catch (Exception e) {
                if (statusReporter != null) statusReporter.showError("File Error", t("module.cms.loadFailed", "CMS", e.getMessage()));
            }
        }
    }

    @FXML
    void handleDetachedToggle(ActionEvent event) {
        askForContent(cmsDetachedCheck.isSelected());
    }

    private void askForContent(boolean selected) {
        cmsDetachedFileBox.setVisible(selected);
        cmsDetachedFileBox.setManaged(selected);
        cmsContentArea.setVisible(selected);
        cmsContentArea.setManaged(selected);
    }

    @FXML
    void handleLoadContentFile(ActionEvent event) {
        Window window = cmsContentArea.getScene().getWindow();
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(UiText.localize("Select Original Detached Content"));
        File file = fileChooser.showOpenDialog(window);
        if (file != null) {
            if (file.length() > 16 * 1024 * 1024) {
                if (statusReporter != null) statusReporter.showError("File Error", t("module.cms.fileTooLarge", "content"));
                return;
            }
            try {
                contentFileBytes = Files.readAllBytes(file.toPath());
                cmsContentPathLabel.setText(file.getName());
                cmsContentArea.setText(file.getName() + " loaded (" + contentFileBytes.length + " bytes)");
                cmsContentArea.setEditable(false);
            } catch (Exception e) {
                if (statusReporter != null) statusReporter.showError("File Error", t("module.cms.loadFailed", "content", e.getMessage()));
            }
        }
    }

    @FXML
    void handleSelectTruststore(ActionEvent event) {
        Window window = truststorePasswordField.getScene().getWindow();
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(UiText.localize("Select Truststore (JKS/PKCS12)"));
        File file = fileChooser.showOpenDialog(window);
        if (file != null) {
            truststoreFile = file;
            truststorePathLabel.setText(file.getName());
        }
    }

    @FXML
    void handleInspectCms(ActionEvent event) {
        doInspection();
    }

    private void doInspection() {
        try {
            byte[] inputBytes = cmsFileBytes;
            if (inputBytes == null) {
                String text = cmsInputArea.getText().trim();
                if (!text.isEmpty()) {
                    inputBytes = text.getBytes();
                } else {
                    InlineValidationSupport.show(statusReporter, t("preflight.title"),
                            t("module.cms.inputRequired"), t("preflight.remedy.input"),
                            "cmsInputArea", null);
                    return;
                }
            }

            byte[] contentBytes = null;
            if (cmsDetachedCheck.isSelected()) {
                contentBytes = contentFileBytes;
                if (contentBytes == null) {
                    String text = cmsContentArea.getText().trim();
                    if (!text.isEmpty()) {
                        contentBytes = text.getBytes();
                    } else {
                        InlineValidationSupport.show(statusReporter, t("preflight.title"),
                                t("module.cms.detachedContentRequired"), t("preflight.remedy.input"),
                                "cmsContentArea", null);
                        return;
                    }
                }
            }

            KeyStore ts = null;
            if (truststoreFile != null) {
                ts = KeyStore.getInstance(truststoreFile.getName().endsWith(".p12") ? "PKCS12" : KeyStore.getDefaultType());
                char[] pass = truststorePasswordField.getText().toCharArray();
                try {
                    try (java.io.FileInputStream fis = new java.io.FileInputStream(truststoreFile)) {
                        ts.load(fis, pass);
                    }
                } finally {
                    Arrays.fill(pass, '\0');
                }
            }

            final byte[] cmsInput = inputBytes;
            final byte[] detachedInput = contentBytes;
            final KeyStore truststore = ts;
            final boolean online = cmsOnlineRevocationCheck != null && cmsOnlineRevocationCheck.isSelected();
            if (online && statusReporter != null && statusReporter.getOperationExecutor() != null) {
                statusReporter.getOperationExecutor().execute("CMS/CAdES revocation validation", null,
                        () -> inspector.inspect(cmsInput, detachedInput, truststore, true, List.of()),
                        this::presentReport, this::presentInspectionError,
                        () -> { if (statusReporter != null) statusReporter.updateStatus(t("module.cms.cancelled")); });
            } else {
                presentReport(inspector.inspect(cmsInput, detachedInput, truststore, online, List.of()));
            }

        } catch (Exception e) {
            if (statusReporter != null) statusReporter.showError("Inspection Error", t("module.cms.inspectFailed", e.getMessage()));
            cmsReportArea.clear();
        }
    }

    private void presentReport(CmsInspectionReport report) {
        this.currentReport = report;
        String reportText = formatReport(report);
        cmsReportArea.setText(reportText);
        if (statusReporter != null) {
            statusReporter.publish(OperationResult.forOperation("CMS_INSPECTOR")
                    .input(reportText.getBytes()).output(reportText.getBytes())
                    .detail(new OperationDetail("Type", report.getType().name(), OperationDetail.Classification.PUBLIC, false, null))
                    .detail(new OperationDetail("Content State", report.getContentState().name(), OperationDetail.Classification.PUBLIC, false, null))
                    .detail(new OperationDetail("Revocation", report.getRevocation().status().name(), OperationDetail.Classification.PUBLIC, false, null))
                    .detail(new OperationDetail("Evidence", report.getRevocation().evidence().name(), OperationDetail.Classification.PUBLIC, false, null))
                    .status(t("module.cms.feedback.statusInspected")).build());
        }
    }

    private void presentInspectionError(Throwable error) {
        String message = error == null || error.getMessage() == null ? "CMS validation failed" : error.getMessage();
        if (statusReporter != null) statusReporter.showError("Inspection Error", t("module.cms.inspectFailed", message));
        if (cmsReportArea != null) cmsReportArea.clear();
    }

    @FXML
    void handleExportReport(ActionEvent event) {
        if (currentReport == null) {
            InlineValidationSupport.show(statusReporter, t("preflight.title"),
                    t("module.cms.reportRequired"), t("preflight.remedy.input"),
                    "cmsInputArea", null);
            return;
        }

        Window window = cmsReportArea.getScene().getWindow();
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(UiText.localize("Save Report"));
        fileChooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter(UiText.localize("JSON Files"), "*.json"),
            new FileChooser.ExtensionFilter(UiText.localize("Markdown Files"), "*.md")
        );
        File file = fileChooser.showSaveDialog(window);

        if (file != null) {
            try {
                String content;
                if (file.getName().toLowerCase().endsWith(".json")) {
                    content = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(currentReport);
                } else {
                    content = formatReport(currentReport); // formatReport already outputs a Markdown-like structure
                }
                Files.write(file.toPath(), content.getBytes());
                if (statusReporter != null) statusReporter.updateStatus(t("module.cms.feedback.statusExported", file.getName()));
            } catch (Exception e) {
                if (statusReporter != null) statusReporter.showError("Export Error", t("module.cms.exportFailed", e.getMessage()));
            }
        }
    }

    @FXML
    void handleReset(ActionEvent event) {
        ModuleResetPolicy.apply(cmsInspectorRoot, ModuleResetPolicy.Action.RESET_DEFAULTS,
                this::clearModuleData, this::restoreSafeDefaults);
        if (statusReporter != null) statusReporter.updateStatus(t("module.common.resetStatus"));
    }

    @FXML
    void handleClear(ActionEvent event) {
        ModuleResetPolicy.apply(cmsInspectorRoot, ModuleResetPolicy.Action.CLEAR,
                this::clearModuleData, null);
        if (statusReporter != null) statusReporter.updateStatus(t("module.cms.clearStatus"));
    }

    private void clearModuleData() {
        cmsFileBytes = null;
        contentFileBytes = null;
        truststoreFile = null;
        currentReport = null;
        if (cmsFilePathLabel != null) cmsFilePathLabel.setText(t("module.cms.noFile"));
        if (cmsContentPathLabel != null) cmsContentPathLabel.setText(t("module.cms.noFile"));
        if (truststorePathLabel != null) truststorePathLabel.setText(t("module.cms.noTruststore"));
        if (cmsDetachedCheck != null) cmsDetachedCheck.setSelected(false);
        if (cmsDetachedFileBox != null) { cmsDetachedFileBox.setVisible(false); cmsDetachedFileBox.setManaged(false); }
        if (cmsContentArea != null) { cmsContentArea.clear(); cmsContentArea.setEditable(true); cmsContentArea.setVisible(false); cmsContentArea.setManaged(false); }
        if (cmsInputArea != null) { cmsInputArea.clear(); cmsInputArea.setEditable(true); }
        if (truststorePasswordField != null) truststorePasswordField.clear();
        if (cmsOnlineRevocationCheck != null) cmsOnlineRevocationCheck.setSelected(false);
        if (cmsReportArea != null) cmsReportArea.clear();
    }

    private void restoreSafeDefaults() {
        if (cmsDetachedCheck != null) cmsDetachedCheck.setSelected(false);
        if (cmsOnlineRevocationCheck != null) cmsOnlineRevocationCheck.setSelected(false);
    }

    private static String outcome(CmsInspectionReport.ValidationState state, String detail) {
        return switch (state) {
            case VALID -> "✓ " + detail;
            case INVALID, ERROR -> "✗ " + detail;
            case WARNING -> "⚠ " + detail;
            case NOT_EVALUATED -> "Not evaluated: " + detail;
        };
    }

    /** "SHA-256 (2.16.840.1.101.3.4.2.1)", or the identifier alone when it has no name. */
    private static String digestName(String oid) {
        String name = new org.bouncycastle.operator.DefaultAlgorithmNameFinder().getAlgorithmName(new org.bouncycastle.asn1.ASN1ObjectIdentifier(oid));
        return name.equals(oid) ? oid : name.replaceFirst("^SHA(?=\\d)", "SHA-") + " (" + oid + ")";
    }

    /** The names of the attributes that CMS, ESS and CAdES define; any other keeps its identifier. */
    private static final java.util.Map<String, String> ATTRIBUTES = java.util.Map.ofEntries(
            java.util.Map.entry("1.2.840.113549.1.9.3", "Content type"),
            java.util.Map.entry("1.2.840.113549.1.9.4", "Message digest"),
            java.util.Map.entry("1.2.840.113549.1.9.5", "Signing time"),
            java.util.Map.entry("1.2.840.113549.1.9.6", "Countersignature"),
            java.util.Map.entry("1.2.840.113549.1.9.15", "S/MIME capabilities"),
            java.util.Map.entry("1.2.840.113549.1.9.52", "Algorithm protection"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.12", "Signing certificate"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.47", "Signing certificate"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.14", "Signature timestamp"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.15", "Signature policy"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.16", "Commitment type"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.17", "Signer location"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.20", "Content timestamp"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.21", "Certificate references"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.22", "Revocation references"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.23", "Certificate values"),
            java.util.Map.entry("1.2.840.113549.1.9.16.2.24", "Revocation values"),
            java.util.Map.entry("0.4.0.1733.2.4", "Archive timestamp"));

    private static void attributes(StringBuilder sb, java.util.Map<String, String> attributes) {
        attributes.forEach((oid, value) -> {
            String said = "1.2.840.113549.1.9.3".equals(oid) ? contentName(value) : value;
            sb.append("    ").append(ATTRIBUTES.getOrDefault(oid, oid)).append(": ").append(said).append("\n");
        });
    }

    private static String contentName(String oid) {
        return "1.2.840.113549.1.7.1".equals(oid) ? "Data (" + oid + ")" : oid;
    }

    private String formatReport(CmsInspectionReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append("== CMS Inspection Report ==\n");
        sb.append("Type: ").append(report.getType()).append(" (").append(report.getContentOid()).append(")\n");
        sb.append("Content State: ").append(report.getContentState());
        if (report.getContentSize() != null) {
            sb.append(" (").append(report.getContentSize()).append(" bytes)");
        }
        sb.append("\n");
        if (report.getContentEncryptionAlgorithm() != null) {
            sb.append("Encryption Alg: ").append(report.getContentEncryptionAlgorithm()).append("\n");
        }
        sb.append("\n");

        if (!report.getValidationSteps().isEmpty()) {
            sb.append("== Validation Steps ==\n");
            for (CmsInspectionReport.ValidationStep step : report.getValidationSteps()) {
                sb.append(String.format("- [%-13s] %s: %s\n", step.getState(), step.getStepName(), step.getDetails()));
            }
            sb.append("\n");
        }

        sb.append("== Revocation ==\n");
        sb.append("Status: ").append(report.getRevocation().status()).append("\n");
        sb.append("Evidence: ").append(report.getRevocation().evidence()).append("\n");
        if (!report.getRevocation().errors().isEmpty()) {
            sb.append("Reason: ").append(String.join("; ", report.getRevocation().errors())).append("\n");
        }
        sb.append("\n");

        if (!report.getSigners().isEmpty()) {
            sb.append("== Signers ==\n");
            for (int i = 0; i < report.getSigners().size(); i++) {
                CmsInspectionReport.SignerInfoSummary s = report.getSigners().get(i);
                sb.append("Signer ").append(i + 1).append(":\n");
                sb.append("  SID: ").append(s.getSid()).append("\n");
                sb.append("  Digest Alg: ").append(digestName(s.getDigestAlg())).append("\n");
                sb.append("  Signature Valid: ").append(outcome(s.getSignatureValid(), s.getSignatureDetail())).append("\n");
                sb.append("  Cert Valid: ").append(outcome(s.getCertificateValid(), s.getCertificateDetail())).append("\n");
                if (!s.getSignedAttributes().isEmpty()) {
                    sb.append("  Signed Attributes:\n");
                    attributes(sb, s.getSignedAttributes());
                }
                if (!s.getUnsignedAttributes().isEmpty()) {
                    sb.append("  Unsigned Attributes:\n");
                    attributes(sb, s.getUnsignedAttributes());
                }
            }
            sb.append("\n");
        }

        if (!report.getRecipients().isEmpty()) {
            sb.append("== Recipients ==\n");
            for (CmsInspectionReport.RecipientSummary r : report.getRecipients()) {
                sb.append("Recipient: ").append(r.getSid()).append(" (").append(r.getType()).append(", Alg: ").append(r.getAlgorithm()).append(")\n");
            }
            sb.append("\n");
        }

        if (!report.getCertificates().isEmpty()) {
            sb.append("== Certificates Included ==\n");
            for (CmsInspectionReport.CertificateSummary c : report.getCertificates()) {
                sb.append("Subject: ").append(c.getSubject()).append("\n");
                sb.append("Issuer:  ").append(c.getIssuer()).append("\n");
                sb.append("Serial:  ").append(c.getSerial()).append("\n");
                sb.append("Valid:   ").append(c.getNotBefore()).append(" to ").append(c.getNotAfter()).append("\n");
                sb.append("Alg:     ").append(c.getKeyAlgorithm()).append("\n");
                sb.append("Fingerprint: ").append(c.getSha256Fingerprint()).append("\n");
                if (!c.getKeyUsages().isEmpty()) {
                    sb.append("Usages:  ").append(String.join(", ", c.getKeyUsages())).append("\n");
                }
                sb.append("\n");
            }
        }

        if (!report.getWarnings().isEmpty()) {
            sb.append("== Warnings ==\n");
            for (String w : report.getWarnings()) {
                sb.append("- ").append(w).append("\n");
            }
        }

        return sb.toString();
    }
}
