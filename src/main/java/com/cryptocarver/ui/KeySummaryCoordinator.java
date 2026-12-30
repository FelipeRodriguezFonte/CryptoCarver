package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.GeneratedAsymmetricKeySummary;
import com.cryptocarver.util.DataConverter;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Generation summaries, export and Shelf actions. */
final class KeySummaryCoordinator extends KeysCoordinatorSupport {
    record View(
            ComboBox<String> keyTypeCombo,
            Button saveGeneratedKeyButton,
            ComboBox<Integer> rsaKeySizeCombo,
            ComboBox<String> ecdsaCurveCombo,
            ComboBox<String> dsaKeySizeCombo,
            TextArea ecdsaPublicKeyArea,
            TextArea ecdsaPrivateKeyArea,
            TextArea eddsaPublicKeyArea,
            TextArea eddsaPrivateKeyArea,
            TextArea generatedKeyField,
            ResultCard generatedKeyCard,
            TitledPane validationPane,
            CheckBox useFourByteKcvCheck,
            TextField keyInputField,
            TextArea validationResultArea,
            TextArea componentResultsArea,
            TextField component1Field,
            TextField component2Field,
            TextField component3Field,
            TextArea rsaPublicKeyArea,
            TextArea rsaPrivateKeyArea,
            TextArea dsaPublicKeyArea,
            TextArea dsaPrivateKeyArea,
            TextArea ecdsaFpPublicKeyArea,
            TextArea ecdsaFpPrivateKeyArea,
            TextArea ed25519PublicKeyArea,
            TextArea ed25519PrivateKeyArea) { }

    private final java.util.function.Supplier<View> view;
    private final KeysWorkspaceState workspace;
    private final Runnable validateKey;

    KeySummaryCoordinator(java.util.function.Supplier<View> view, java.util.function.Supplier<StatusReporter> reporter, KeysWorkspaceState workspace, Runnable validateKey) {
        super(reporter);
        this.view = view;
        this.workspace = workspace;
        this.validateKey = validateKey;
    }

    private View view() {
        return view.get();
    }

    private enum AsymmetricShelfMaterial {
        PUBLIC,
        PRIVATE
    }

    void acceptAsymmetricGeneration(AsymmetricKeyGenerationCoordinator.StateUpdate update) {
        workspace.lastGeneratedKeyPair = update.keyPair();
        workspace.lastKeyType = update.algorithm();
        switch (update.algorithm()) {
            case "RSA" -> workspace.currentRsaSummary = update.summary();
            case "DSA" -> workspace.currentDsaSummary = update.summary();
            case "ECDSA" -> workspace.currentEcdsaSummary = update.summary();
            case "Ed25519" -> workspace.currentEddsaSummary = update.summary();
            default -> throw new IllegalArgumentException("Unsupported generation algorithm");
        }
    }

    void hideGeneratedKeySummary() {
        workspace.currentGeneratedKeySummary = null;
        if (view().generatedKeyCard() != null) view().generatedKeyCard().showParts(java.util.List.of());
    }

    /** What identifies the key and can be told without telling the key, under it. */
    void updateGeneratedKeySummaryCard(com.cryptocarver.model.GeneratedKeySummary summary) {
        if (view().generatedKeyCard() == null || summary == null) return;
        java.util.List<ResultCard.Part> parts = new java.util.ArrayList<>(java.util.List.of(
                new ResultCard.Part("module.keys.part.type", summary.getAlgorithm() + " · " + summary.getFormattedLength()),
                new ResultCard.Part("module.keys.part.kcv", summary.getFormattedKcv(selectedKcvLength())),
                new ResultCard.Part("module.keys.part.fingerprint", summary.getFingerprintTruncated().toUpperCase(java.util.Locale.ROOT))));
        if (!"Not applicable".equals(summary.getParityStatus())) {
            parts.add(new ResultCard.Part("module.keys.part.parity", UiText.localize(summary.getParityStatus())));
        }
        view().generatedKeyCard().showParts(parts);
    }

    void handleOpenValidationAndKcv() {
        if (workspace.currentGeneratedKeySummary == null) {
            updateStatus("No generated key available for validation.");
            return;
        }
        if (AppSettings.isFullLab() && view().keyInputField() != null) {
            view().keyInputField().setText(workspace.currentGeneratedKeySummary.getRawKeyHex());
        }
        // Navigate rather than only expand the pane, so the header and breadcrumb follow.
        if (reporter() instanceof ModernMainController modern) {
            modern.navigateTo("Validation & KCV");
        } else if (view().validationPane() != null) {
            view().validationPane().setExpanded(true);
        }
        validateKey.run();
    }

    void handleKcvLengthToggle() {
        if (workspace.currentGeneratedKeySummary != null) {
            updateGeneratedKeySummaryCard(workspace.currentGeneratedKeySummary);
        }
        if (view().validationResultArea() != null && view().validationResultArea().isVisible()
                && view().keyInputField() != null && !view().keyInputField().getText().isBlank()) {
            validateKey.run();
        }
    }

    int selectedKcvLength() {
        return view().useFourByteKcvCheck() == null || view().useFourByteKcvCheck().isSelected() ? 4 : 3;
    }

    void copyToClipboard(String text) {
        if (text == null) return;
        javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
        javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
        content.putString(text);
        clipboard.setContent(content);
    }

    void handleClear() {
        // Symmetric
        if (view().generatedKeyField() != null)
            view().generatedKeyField().clear();
        if (view().keyInputField() != null)
            view().keyInputField().clear();
        if (view().validationResultArea() != null)
            view().validationResultArea().clear();
        if (view().component1Field() != null)
            view().component1Field().clear();
        if (view().component2Field() != null)
            view().component2Field().clear();
        if (view().component3Field() != null)
            view().component3Field().clear();
        if (view().componentResultsArea() != null)
            view().componentResultsArea().clear();
    }

    void handleClearAsymmetric() {
        // Asymmetric
        workspace.currentRsaSummary = null;
        workspace.currentEcdsaSummary = null;
        workspace.currentDsaSummary = null;
        workspace.currentEddsaSummary = null;


        if (view().rsaPublicKeyArea() != null) view().rsaPublicKeyArea().clear();
        if (view().rsaPrivateKeyArea() != null) view().rsaPrivateKeyArea().clear();
        if (view().dsaPublicKeyArea() != null) view().dsaPublicKeyArea().clear();
        if (view().dsaPrivateKeyArea() != null) view().dsaPrivateKeyArea().clear();
        if (view().ecdsaPublicKeyArea() != null) view().ecdsaPublicKeyArea().clear();
        if (view().ecdsaPrivateKeyArea() != null) view().ecdsaPrivateKeyArea().clear();
        if (view().ecdsaFpPublicKeyArea() != null) view().ecdsaFpPublicKeyArea().clear();
        if (view().ecdsaFpPrivateKeyArea() != null) view().ecdsaFpPrivateKeyArea().clear();
        if (view().eddsaPublicKeyArea() != null) view().eddsaPublicKeyArea().clear();
        if (view().eddsaPrivateKeyArea() != null) view().eddsaPrivateKeyArea().clear();
        if (view().ed25519PublicKeyArea() != null) view().ed25519PublicKeyArea().clear();
        if (view().ed25519PrivateKeyArea() != null) view().ed25519PrivateKeyArea().clear();
    }

    void exportPublicPem(GeneratedAsymmetricKeySummary summary, String defaultFilename) {
        if (summary == null || summary.getPublicKeyPem() == null) {
            updateStatus("No public key available to export.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle(UiText.localize("Export Public Key PEM"));
        fc.setInitialFileName(defaultFilename);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("PEM Files (*.pem, *.pub)"), "*.pem", "*.pub"));
        java.io.File file = fc.showSaveDialog(null);
        if (file != null) {
            try {
                java.nio.file.Files.writeString(file.toPath(), summary.getPublicKeyPem(), StandardCharsets.UTF_8);
                updateStatus("Exported public key to " + file.getName());
                summary.setSavedStatus("Exported to " + file.getName());
            } catch (Exception e) {
                showError("Export Error", "Error exporting public key: " + e.getMessage());
            }
        }
    }

    void exportPrivatePem(GeneratedAsymmetricKeySummary summary, String defaultFilename) {
        if (summary == null || summary.getPrivateKeyPem() == null) {
            updateStatus("No private key available to export.");
            return;
        }
        com.cryptocarver.model.SecretVisibilityProfile profile = com.cryptocarver.model.AppSettings.getInstance().getSecretVisibilityProfile();
        if (!AppSettings.isFullLab()) {
            updateStatus("Action blocked: Exporting private key is blocked under " + profile + " profile.");
            showInfo("Security Policy", "Exporting private key files is blocked under " + profile + " profile. Switch to FULL_LAB to export private keys.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle(UiText.localize("Export Private Key PEM"));
        fc.setInitialFileName(defaultFilename);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("PEM Files (*.pem, *.key)"), "*.pem", "*.key"));
        java.io.File file = fc.showSaveDialog(null);
        if (file != null) {
            try {
                java.nio.file.Files.writeString(file.toPath(), summary.getPrivateKeyPem(), StandardCharsets.UTF_8);
                updateStatus("Exported private key to " + file.getName());
                summary.setSavedStatus("Exported to " + file.getName());
            } catch (Exception e) {
                showError("Export Error", "Error exporting private key: " + e.getMessage());
            }
        }
    }

    void sendAsymmetricKeyToShelf(GeneratedAsymmetricKeySummary summary,
                                          AsymmetricShelfMaterial material) {
        if (summary == null) {
            updateStatus("No generated " + (material == AsymmetricShelfMaterial.PRIVATE ? "private" : "public")
                    + " key pair available for Clipboard Shelf.");
            return;
        }

        if (material == AsymmetricShelfMaterial.PRIVATE) {
            if (!AppSettings.isFullLab()) {
                updateStatus("Action blocked: private key material requires FULL_LAB.");
                return;
            }
            String privatePem = summary.getPrivateKeyPem();
            if (privatePem == null || privatePem.isBlank()) {
                updateStatus("No generated private key available for Clipboard Shelf.");
                return;
            }
            com.cryptocarver.model.ClipboardEntry entry =
                    com.cryptocarver.model.ClipboardShelfManager.getInstance()
                            .addSessionOnlyPrivateKey(privatePem, "Key Generation", summary.getAlgorithm());
            if (entry == null) {
                updateStatus("Action blocked: private key material requires FULL_LAB.");
                return;
            }
            revealShelfEntry(entry);
            updateStatus("Added " + summary.getAlgorithm() + " private key to Clipboard Shelf (session only).");
            return;
        }

        String publicPem = summary.getPublicKeyPem();
        if (publicPem == null || publicPem.isBlank()) {
            updateStatus("No generated public key available for Clipboard Shelf.");
            return;
        }
        com.cryptocarver.model.ClipboardEntry entry = new com.cryptocarver.model.ClipboardEntry(
                summary.getAlgorithm() + " Public Key",
                publicPem,
                com.cryptocarver.model.ClipboardEntry.Format.PEM,
                com.cryptocarver.model.OperationDetail.Classification.PUBLIC,
                "Key Generation",
                summary.getAlgorithm()
        );
        com.cryptocarver.model.ClipboardShelfManager.getInstance().addEntry(entry);
        revealShelfEntry(entry);
        updateStatus("Added " + summary.getAlgorithm() + " public key to Clipboard Shelf.");
    }

    void revealShelfEntry(com.cryptocarver.model.ClipboardEntry entry) {
        if (entry != null && reporter() instanceof ModernMainController modern) {
            modern.revealShelfEntry(entry);
        }
    }

    GeneratedAsymmetricKeySummary summaryForGeneration(String operation) {
        if (operation == null) return null;
        return switch (operation) {
            case "RSA Key Generation" -> workspace.currentRsaSummary;
            case "ECDSA Key Generation" -> workspace.currentEcdsaSummary;
            case "DSA Key Generation" -> workspace.currentDsaSummary;
            case "EdDSA Key Generation" -> workspace.currentEddsaSummary;
            default -> null;
        };
    }

    private TextArea privateAreaOf(String operation) {
        return switch (operation) {
            case "RSA Key Generation" -> view().rsaPrivateKeyArea();
            case "ECDSA Key Generation" -> view().ecdsaPrivateKeyArea();
            case "DSA Key Generation" -> view().dsaPrivateKeyArea();
            default -> view().eddsaPrivateKeyArea();
        };
    }

    void handleGlobalSymmetricShelfAction() {
        byte[] key = workspace.lastGeneratedSymmetricKeyBytes;
        if (key == null || key.length == 0) {
            updateStatus("No generated symmetric key available for Clipboard Shelf.");
            return;
        }
        if (com.cryptocarver.model.ResultPresentationPolicy.isShelfCaptureBlockedByVisibility(
                com.cryptocarver.model.OperationDetail.Classification.SECRET,
                AppSettings.getInstance().getSecretVisibilityProfile())) {
            updateStatus("Action blocked: output hidden by visibility policy.");
            return;
        }
        String keyHex = DataConverter.bytesToHex(key);
        com.cryptocarver.model.ClipboardShelfManager shelf = com.cryptocarver.model.ClipboardShelfManager.getInstance();
        java.util.Optional<com.cryptocarver.model.ClipboardEntry> duplicate =
                shelf.findDuplicate(keyHex, "Generate Symmetric Key");
        if (duplicate.isPresent()) {
            updateStatus("Item already in Clipboard Shelf: " + ClipboardShelfController.name(duplicate.get()));
            return;
        }
        com.cryptocarver.model.ClipboardEntry entry = new com.cryptocarver.model.ClipboardEntry(
                "Generated Key", keyHex,
                com.cryptocarver.model.ClipboardEntry.Format.HEX,
                com.cryptocarver.model.OperationDetail.Classification.SECRET,
                "Generate Symmetric Key", workspace.lastGeneratedSymmetricKeyType);
        shelf.addEntry(entry);
        revealShelfEntry(entry);
        updateStatus("Added " + workspace.lastGeneratedSymmetricKeyType + " key to Clipboard Shelf.");
    }

    void handleGlobalAsymmetricShelfAction(String operation) {
        GeneratedAsymmetricKeySummary summary = summaryForGeneration(operation);
        if (summary == null) {
            String algorithm = operation == null ? "asymmetric" : operation.replace(" Key Generation", "");
            updateStatus("No generated " + algorithm + " key pair available for Clipboard Shelf.");
            return;
        }
        // The card shows one of the two keys, and that is the one that is kept.
        sendAsymmetricKeyToShelf(summary, privateAreaOf(operation).isVisible()
                ? AsymmetricShelfMaterial.PRIVATE : AsymmetricShelfMaterial.PUBLIC);
    }

    void useInSignatures(GeneratedAsymmetricKeySummary summary) {
        if (summary == null || summary.getKeyPair() == null) {
            updateStatus("No key pair available for signatures.");
            return;
        }
        updateStatus("Selected " + summary.getAlgorithm() + " key pair for Digital Signatures");
        if (reporter() instanceof ModernMainController modern) {
            modern.useGeneratedKeyPairInSignatures(
                    summary.getKeyPair(), summary.getPublicKeyPem(), summary.getPrivateKeyPem());
        } else if (reporter() != null) {
            reporter().navigateTo("Digital Signatures");
        }
    }

    void useInCertificates(GeneratedAsymmetricKeySummary summary) {
        if (summary == null) {
            updateStatus("No key pair available for certificates.");
            return;
        }
        updateStatus("Selected " + summary.getAlgorithm() + " key pair for Certificates");
        if (reporter() != null) {
            reporter().navigateTo("Generate Certificate");
        }
    }

    void handleExportRsaPublicPem() { exportPublicPem(workspace.currentRsaSummary, "rsa_public.pem"); }

    void handleExportRsaPrivatePem() { exportPrivatePem(workspace.currentRsaSummary, "rsa_private.pem"); }

    void handleUseRsaInCipher() {
        if (workspace.currentRsaSummary == null) {
            updateStatus("No RSA key pair available for encryption.");
            return;
        }
        updateStatus("Selected RSA key pair for RSA Cipher");
        if (reporter() != null) {
            reporter().navigateTo("Asymmetric Ciphers");
        }
    }

    void handleUseRsaInSignatures() { useInSignatures(workspace.currentRsaSummary); }

    void handleUseRsaInCertificates() { useInCertificates(workspace.currentRsaSummary); }

    void handleExportEcdsaPublicPem() { exportPublicPem(workspace.currentEcdsaSummary, "ecdsa_public.pem"); }

    void handleExportEcdsaPrivatePem() { exportPrivatePem(workspace.currentEcdsaSummary, "ecdsa_private.pem"); }

    void handleUseEcdsaInSignatures() { useInSignatures(workspace.currentEcdsaSummary); }

    void handleUseEcdsaInCertificates() { useInCertificates(workspace.currentEcdsaSummary); }

    void handleExportDsaPublicPem() { exportPublicPem(workspace.currentDsaSummary, "dsa_public.pem"); }

    void handleExportDsaPrivatePem() { exportPrivatePem(workspace.currentDsaSummary, "dsa_private.pem"); }

    void handleUseDsaInSignatures() { useInSignatures(workspace.currentDsaSummary); }

    void handleUseDsaInCertificates() { useInCertificates(workspace.currentDsaSummary); }

    void handleExportEddsaPublicPem() { exportPublicPem(workspace.currentEddsaSummary, "ed25519_public.pem"); }

    void handleExportEddsaPrivatePem() { exportPrivatePem(workspace.currentEddsaSummary, "ed25519_private.pem"); }

    void handleUseEddsaInSignatures() { useInSignatures(workspace.currentEddsaSummary); }

    void handleUseEddsaInCertificates() { useInCertificates(workspace.currentEddsaSummary); }

    String getOutputText() {
        // Check Symmetric Results
        if (view().componentResultsArea() != null && !view().componentResultsArea().getText().isEmpty()) {
            return view().componentResultsArea().getText();
        }
        if (view().validationResultArea() != null && !view().validationResultArea().getText().isEmpty()) {
            return view().validationResultArea().getText();
        }
        if (view().generatedKeyField() != null && !view().generatedKeyField().getText().isEmpty()) {
            return view().generatedKeyField().getText();
        }

        // Check Asymmetric (Public/Private)
        StringBuilder sb = new StringBuilder();
        // RSA
        if (view().rsaPublicKeyArea() != null && !view().rsaPublicKeyArea().getText().isEmpty()) {
            sb.append("RSA Public Key:\n").append(view().rsaPublicKeyArea().getText()).append("\n\n");
        }
        if (view().rsaPrivateKeyArea() != null && !view().rsaPrivateKeyArea().getText().isEmpty()) {
            sb.append("RSA Private Key:\n").append(view().rsaPrivateKeyArea().getText()).append("\n\n");
        }
        // DSA
        if (view().dsaPublicKeyArea() != null && !view().dsaPublicKeyArea().getText().isEmpty()) {
            sb.append("DSA Public Key:\n").append(view().dsaPublicKeyArea().getText()).append("\n\n");
        }

        return sb.toString();
    }

    /** Held here because the service only keeps a weak reference. */
    private final java.util.function.Consumer<java.util.Locale> summaryInNewLanguage = this::showSummaryIn;

    private void showSummaryIn(java.util.Locale locale) {
        updateGeneratedKeySummaryCard(workspace.currentGeneratedKeySummary);
    }

    void initializeSummaryListeners() {
        com.cryptocarver.service.I18nService.getInstance().addLocaleChangeListener(summaryInNewLanguage);
        if (view().keyTypeCombo() != null) {
            view().keyTypeCombo().valueProperty().addListener((obs, oldVal, newVal) -> {
                if (workspace.currentGeneratedKeySummary != null && (newVal == null || !newVal.equalsIgnoreCase(workspace.currentGeneratedKeySummary.getAlgorithm()))) {
                    hideGeneratedKeySummary();
                    if (workspace.lastGeneratedSymmetricKeyBytes != null) {
                        Arrays.fill(workspace.lastGeneratedSymmetricKeyBytes, (byte) 0);
                    }
                    workspace.lastGeneratedSymmetricKeyBytes = null;
                    workspace.lastGeneratedSymmetricKeyType = null;
                    if (view().generatedKeyField() != null) view().generatedKeyField().clear();
                    if (view().saveGeneratedKeyButton() != null) view().saveGeneratedKeyButton().setDisable(true);
                }
            });
        }

        if (view().rsaKeySizeCombo() != null) {
            view().rsaKeySizeCombo().valueProperty().addListener((obs, oldVal, newVal) -> {
                workspace.currentRsaSummary = null;
                clear(view().rsaPublicKeyArea(), view().rsaPrivateKeyArea());
            });
        }
        if (view().ecdsaCurveCombo() != null) {
            view().ecdsaCurveCombo().valueProperty().addListener((obs, oldVal, newVal) -> {
                workspace.currentEcdsaSummary = null;
                clear(view().ecdsaPublicKeyArea(), view().ecdsaPrivateKeyArea());
            });
        }
        if (view().dsaKeySizeCombo() != null) {
            view().dsaKeySizeCombo().valueProperty().addListener((obs, oldVal, newVal) -> {
                workspace.currentDsaSummary = null;
                clear(view().dsaPublicKeyArea(), view().dsaPrivateKeyArea());
            });
        }
    }

    private static void clear(TextArea... areas) {
        for (TextArea area : areas) if (area != null) area.clear();
    }
}
