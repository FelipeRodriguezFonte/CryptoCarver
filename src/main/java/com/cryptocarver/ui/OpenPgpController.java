package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.cryptocarver.crypto.GnuPgInterop;
import com.cryptocarver.crypto.OpenPgpOperations;
import com.cryptocarver.model.OperationResult;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Accordion;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.MenuButton;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import com.cryptocarver.model.help.HelpContext;
import com.cryptocarver.model.help.HelpContextState;

/** OpenPGP laboratory UI, interoperable with ASCII-armored GnuPG material. */
public final class OpenPgpController {
    @FXML private javafx.scene.layout.VBox openPgpRoot;
    @FXML private Accordion openPgpAccordion;
    @FXML private Label openPgpNoKeysLabel;
    private ModuleI18n.Binding moduleI18n;

    private String t(String key, Object... args) {
        return com.cryptocarver.service.I18nService.getInstance().text(key, args);
    }
    private static final String DETACHED = "Detached, in a file of its own", ATTACHED = "Attached, with the message inside",
            CLEAR = "Clear-signed, with the text in view";
    private static final long MAX_TEXT_FILE_BYTES = 16L * 1024L * 1024L;

    @FXML private TextField openPgpUserIdField;
    @FXML private PasswordField openPgpPassphraseField;
    @FXML private TextArea openPgpPublicKeyArea;
    @FXML private TextArea openPgpSecretKeyArea;
    @FXML private TextArea openPgpInputArea;
    @FXML private TextArea openPgpSignatureArea;
    @FXML private ComboBox<String> openPgpSignatureTypeCombo;
    @FXML private VBox openPgpDetachedBox;
    @FXML private TextArea openPgpOutputArea;
    @FXML private Label openPgpGnuPgStatusLabel;
    @FXML private MenuButton openPgpPubKeyShelfMenu;
    @FXML private MenuButton openPgpSecretKeyShelfMenu;
    @FXML private Button handleProbeGnuPgButton, handleRunGnuPgInteropButton, handleGenerateKeyPairButton;
    @FXML private Button handlePastePublicKeyButton, handleLoadPublicKeyButton, handleSavePublicKeyButton, handleInspectPublicKeyButton;
    @FXML private Button handlePasteSecretKeyButton, handleLoadSecretKeyButton, handleSaveSecretKeyButton, handleInspectSecretKeyButton;
    @FXML private Button handleClearSecretMaterialButton, handleLoadInputButton, handleEncryptButton, handleDecryptButton;
    @FXML private Button handleSignButton, handleVerifyButton;
    @FXML private Button handleVerifyWithGnuPgButton, handleClearButton, handleEncryptFileButton, handleDecryptFileButton;
    @FXML private Button handleSignFileDetachedButton, handleVerifyFileDetachedButton, handleLoadSignatureButton;
    @FXML private Button handleSaveSignatureButton, handleInspectDetachedSignatureButton, handleSaveOutputButton;

    private StatusReporter statusReporter;
    private ContextualHelpButtonBinder contextualHelpButtons;
    private HelpContextAdapter contextualHelpAdapter;
    private HelpContextState contextualHelpState;
    private java.util.function.Consumer<HelpContext> contextualHelpOpener = ignored -> { };

    @FXML
    public void initialize() {
        AccordionDefaults.openFirst(openPgpAccordion);
        moduleI18n = ModuleI18n.bind(openPgpRoot, ModuleTextCatalog.openPgp());
        IngestionUIHelper.bindField(openPgpPublicKeyArea, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.OPENPGP_PUBLIC_KEY);
        IngestionUIHelper.bindField(openPgpSecretKeyArea, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.OPENPGP_PRIVATE_KEY);
        IngestionUIHelper.bindField(openPgpInputArea, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.OPENPGP_MESSAGE, com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);
        IngestionUIHelper.bindField(openPgpSignatureArea, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.OPENPGP_SIGNATURE);
        openPgpNoKeysLabel.visibleProperty().bind(openPgpPublicKeyArea.textProperty().isEmpty()
                .and(openPgpSecretKeyArea.textProperty().isEmpty()));
        openPgpNoKeysLabel.managedProperty().bind(openPgpNoKeysLabel.visibleProperty());
        openPgpSignatureTypeCombo.getItems().setAll(DETACHED, ATTACHED, CLEAR);
        openPgpSignatureTypeCombo.setValue(DETACHED);
        LocalizedChoices.install(openPgpSignatureTypeCombo);
        openPgpDetachedBox.visibleProperty().bind(openPgpSignatureTypeCombo.valueProperty().isEqualTo(DETACHED));
        openPgpDetachedBox.managedProperty().bind(openPgpDetachedBox.visibleProperty());
        // A signature that arrives on its own is a detached one.
        openPgpSignatureArea.textProperty().addListener((text, before, now) -> {
            if (!now.isBlank()) openPgpSignatureTypeCombo.setValue(DETACHED);
        });
        OperationPages.install(openPgpAccordion);
    }

    public void configureContextualHelp(HelpContextState state, java.util.function.Consumer<HelpContext> opener) {
        configureContextualHelp(state, opener, null);
    }

    public void configureContextualHelp(HelpContextState state, java.util.function.Consumer<HelpContext> opener,
                                        java.util.function.Consumer<HelpContext> onPublished) {
        contextualHelpState = state;
        contextualHelpOpener = opener == null ? ignored -> { } : opener;
        if (state == null || openPgpAccordion == null) return;
        if (contextualHelpButtons != null) return;
        if (contextualHelpAdapter == null) {
            contextualHelpAdapter = new HelpContextAdapter(state);
            contextualHelpAdapter.bindPresence(HelpContext.Selection.OPENPGP_PUBLIC_KEY_PRESENT, openPgpPublicKeyArea);
            contextualHelpAdapter.bindPresence(HelpContext.Selection.OPENPGP_SECRET_KEY_PRESENT, openPgpSecretKeyArea);
            contextualHelpAdapter.bindPresence(HelpContext.Selection.OPENPGP_SIGNATURE_PRESENT, openPgpSignatureArea);
            contextualHelpAdapter.bindPresence(HelpContext.Selection.OPENPGP_INPUT_PRESENT, openPgpInputArea);
            contextualHelpAdapter.bindPresence(HelpContext.Selection.OPENPGP_PASSPHRASE_PRESENT, openPgpPassphraseField);
        }
        contextualHelpButtons = new ContextualHelpButtonBinder(state, contextualHelpOpener, onPublished);
        String op = "op_openpgp";
        bindHelpButton(op, "generate_key_pair", "", handleGenerateKeyPairButton);
        bindHelpButton(op, "generate_key_pair", "user_id", openPgpUserIdField);
        bindHelpButton(op, "generate_key_pair", "passphrase", openPgpPassphraseField);
        bindHelpButton(op, "inspect_public_key", "public_key", openPgpPublicKeyArea);
        bindHelpButton(op, "paste_public_key", "", handlePastePublicKeyButton);
        bindHelpButton(op, "load_public_key", "", handleLoadPublicKeyButton);
        bindHelpButton(op, "save_public_key", "", handleSavePublicKeyButton);
        bindHelpButton(op, "inspect_public_key", "", handleInspectPublicKeyButton);
        bindHelpButton(op, "use_public_key_shelf", "", openPgpPubKeyShelfMenu);
        bindHelpButton(op, "inspect_secret_key", "secret_key", openPgpSecretKeyArea);
        bindHelpButton(op, "decrypt_text", "passphrase", openPgpPassphraseField);
        bindHelpButton(op, "paste_secret_key", "", handlePasteSecretKeyButton);
        bindHelpButton(op, "load_secret_key", "", handleLoadSecretKeyButton);
        bindHelpButton(op, "save_secret_key", "", handleSaveSecretKeyButton);
        bindHelpButton(op, "inspect_secret_key", "", handleInspectSecretKeyButton);
        bindHelpButton(op, "use_secret_key_shelf", "", openPgpSecretKeyShelfMenu);
        bindHelpButton(op, "clear_secret_material", "", handleClearSecretMaterialButton);
        bindHelpButton(op, "load_input", "input", openPgpInputArea);
        bindHelpButton(op, "load_input", "", handleLoadInputButton);
        bindHelpButton(op, "encrypt_text", "", handleEncryptButton);
        bindHelpButton(op, "decrypt_text", "", handleDecryptButton);
        bindHelpButton(op, "sign_text", "signature_type", openPgpSignatureTypeCombo);
        bindHelpButton(op, "sign_text", "", handleSignButton);
        bindHelpButton(op, "verify_text", "signature", openPgpSignatureArea);
        bindHelpButton(op, "verify_text", "", handleVerifyButton);
        bindHelpButton(op, "verify_with_gnupg", "", handleVerifyWithGnuPgButton);
        bindHelpButton(op, "clear_data", "", handleClearButton);
        bindHelpButton(op, "encrypt_file", "", handleEncryptFileButton);
        bindHelpButton(op, "decrypt_file", "", handleDecryptFileButton);
        bindHelpButton(op, "sign_file", "", handleSignFileDetachedButton);
        bindHelpButton(op, "verify_file", "", handleVerifyFileDetachedButton);
        bindHelpButton(op, "load_signature", "", handleLoadSignatureButton);
        bindHelpButton(op, "save_signature", "", handleSaveSignatureButton);
        bindHelpButton(op, "inspect_detached_signature", "", handleInspectDetachedSignatureButton);
        bindHelpButton(op, "save_output", "output", openPgpOutputArea);
        bindHelpButton(op, "save_output", "", handleSaveOutputButton);
        bindHelpButton(op, "probe_gnupg", "gnupg_status", handleProbeGnuPgButton);
        bindHelpButton(op, "run_gnupg_interop", "", handleRunGnuPgInteropButton);
    }

    private void bindHelpButton(String operation, String action, String field, javafx.scene.Node target) {
        if (target != null) contextualHelpButtons.bind(operation, operation, action, field, target);
    }

    public void setContextualHelpEnabled(boolean enabled) {
        if (contextualHelpAdapter != null) {
            if (enabled) contextualHelpAdapter.activate(); else contextualHelpAdapter.deactivate();
        }
        if (contextualHelpButtons != null) contextualHelpButtons.setEnabled(enabled);
    }

    /** Shift+F1 works whenever the OpenPGP route is shown, independently of the help mode. */
    public void setContextualHelpRouteActive(boolean active) {
        if (contextualHelpButtons != null) contextualHelpButtons.setActiveRoute(active ? "op_openpgp" : "");
    }

    public void closeContextualHelpBindings() {
        if (contextualHelpAdapter != null) contextualHelpAdapter.close();
        if (contextualHelpButtons != null) contextualHelpButtons.close();
    }

    public void refreshContextualHelpLocalization() {
        if (contextualHelpButtons != null) contextualHelpButtons.refreshLocalization();
    }

    @FXML
    public void handlePastePublicKey() {
        IngestionUIHelper.pasteFromClipboard(openPgpPublicKeyArea, null, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.OPENPGP_PUBLIC_KEY);
    }

    @FXML
    public void handlePopulatePgpPubKeyShelf() {
        IngestionUIHelper.populateShelfMenu(openPgpPubKeyShelfMenu, openPgpPublicKeyArea, null, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.OPENPGP_PUBLIC_KEY);
    }

    @FXML
    public void handlePasteSecretKey() {
        IngestionUIHelper.pasteFromClipboard(openPgpSecretKeyArea, null, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.OPENPGP_PRIVATE_KEY);
    }

    @FXML
    public void handlePopulatePgpSecretKeyShelf() {
        IngestionUIHelper.populateShelfMenu(openPgpSecretKeyShelfMenu, openPgpSecretKeyArea, null, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.OPENPGP_PRIVATE_KEY);
    }

    public void setStatusReporter(StatusReporter statusReporter) {
        this.statusReporter = statusReporter;
    }

    @FXML
    private void handleGenerateKeyPair() {
        if (missing(openPgpUserIdField, openPgpPassphraseField)) return;
        char[] passphrase = passphrase();
        try {
            OpenPgpOperations.KeyPairMaterial keys = OpenPgpOperations.generateRsaKeyPair(
                    openPgpUserIdField.getText(), passphrase);
            openPgpPublicKeyArea.setText(keys.publicKeyArmored());
            openPgpSecretKeyArea.setText(keys.secretKeyArmored());
            openPgpOutputArea.setText("OpenPGP RSA key pair generated\nKey ID: " + keys.keyId()
                    + "\nFingerprint: " + keys.fingerprint());
            publish("OpenPGP Generate Key Pair", null, null, "Key ID", keys.keyId());
        } catch (Exception error) {
            showError("OpenPGP key generation", error.getMessage());
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    @FXML
    private void handleEncrypt() {
        if (missing(openPgpInputArea, openPgpPublicKeyArea)) return;
        try {
            byte[] input = requireInput();
            String encrypted = OpenPgpOperations.encrypt(input, openPgpPublicKeyArea.getText());
            openPgpOutputArea.setText(encrypted);
            publish("OpenPGP Encrypt", input, encrypted.getBytes(StandardCharsets.UTF_8), "Encoding", "ASCII armor");
        } catch (Exception error) {
            showError("OpenPGP encryption", error.getMessage());
        }
    }

    @FXML
    private void handleDecrypt() {
        if (missing(openPgpInputArea, openPgpSecretKeyArea)) return;
        char[] passphrase = passphrase();
        try {
            OpenPgpOperations.DecryptionResult result = OpenPgpOperations.decrypt(
                    openPgpInputArea.getText(), openPgpSecretKeyArea.getText(), passphrase);
            ResultCard.showData(openPgpOutputArea, new String(result.plaintext(), StandardCharsets.UTF_8));
            publish("OpenPGP Decrypt", openPgpInputArea.getText().getBytes(StandardCharsets.UTF_8), result.plaintext(),
                    "Recipient Key ID", result.recipientKeyId());
        } catch (Exception error) {
            showError("OpenPGP decryption", error.getMessage());
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    @FXML
    private void handleSign() {
        if (missing(openPgpInputArea, openPgpSecretKeyArea)) return;
        switch (openPgpSignatureTypeCombo.getValue()) {
            case ATTACHED -> handleSignAttached();
            case CLEAR -> handleClearSign();
            default -> handleSignDetached();
        }
    }

    /** What is signed says itself how: only a message without a signature inside needs one apart. */
    @FXML
    private void handleVerify() {
        String message = openPgpInputArea.getText().strip();
        if (message.startsWith("-----BEGIN PGP SIGNED MESSAGE-----")) openPgpSignatureTypeCombo.setValue(CLEAR);
        else if (message.startsWith("-----BEGIN PGP MESSAGE-----") && openPgpSignatureArea.getText().isBlank()) openPgpSignatureTypeCombo.setValue(ATTACHED);
        else if (!openPgpSignatureArea.getText().isBlank()) openPgpSignatureTypeCombo.setValue(DETACHED);
        boolean detached = DETACHED.equals(openPgpSignatureTypeCombo.getValue());
        if (detached ? missing(openPgpInputArea, openPgpSignatureArea, openPgpPublicKeyArea) : missing(openPgpInputArea, openPgpPublicKeyArea)) return;
        switch (openPgpSignatureTypeCombo.getValue()) {
            case ATTACHED -> handleVerifyAttached();
            case CLEAR -> handleVerifyClearSigned();
            default -> handleVerifyDetached();
        }
    }

    private boolean missing(TextInputControl... required) {
        return InlineValidationSupport.incomplete(statusReporter, openPgpOutputArea, required);
    }

    private void handleSignDetached() {
        char[] passphrase = passphrase();
        try {
            byte[] input = requireInput();
            String signature = OpenPgpOperations.signDetached(input, openPgpSecretKeyArea.getText(), passphrase);
            openPgpSignatureArea.setText(signature);
            openPgpOutputArea.setText(UiText.localize("Detached OpenPGP signature generated."));
            publish("OpenPGP Sign Detached", input, signature.getBytes(StandardCharsets.UTF_8), "Encoding", "ASCII armor");
        } catch (Exception error) {
            showError("OpenPGP signing", error.getMessage());
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    private void handleSignAttached() {
        char[] passphrase = passphrase();
        try {
            byte[] input = requireInput();
            String signed = OpenPgpOperations.signAttached(input, openPgpSecretKeyArea.getText(), passphrase);
            openPgpOutputArea.setText(signed);
            publish("OpenPGP Sign Attached", input, signed.getBytes(StandardCharsets.UTF_8), "Encoding", "ASCII armor");
        } catch (Exception error) {
            showError("OpenPGP attached signing", error.getMessage());
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    private void handleVerifyAttached() {
        try {
            OpenPgpOperations.SignedMessageVerificationResult result = OpenPgpOperations.verifyAttached(
                    openPgpInputArea.getText(), openPgpPublicKeyArea.getText());
            String content = new String(result.content(), StandardCharsets.UTF_8);
            openPgpOutputArea.setText((result.valid() ? "VALID" : "INVALID")
                    + " OpenPGP attached signature\n\nContent:\n" + content);
            publish("OpenPGP Verify Attached", openPgpInputArea.getText().getBytes(StandardCharsets.UTF_8),
                    result.content(), "Result", result.valid() ? "VALID" : "INVALID");
        } catch (Exception error) {
            showError("OpenPGP attached verification", error.getMessage());
        }
    }

    private void handleClearSign() {
        char[] passphrase = passphrase();
        try {
            String signed = OpenPgpOperations.clearSign(openPgpInputArea.getText(), openPgpSecretKeyArea.getText(), passphrase);
            openPgpOutputArea.setText(signed);
            publish("OpenPGP Clear-sign", openPgpInputArea.getText().getBytes(StandardCharsets.UTF_8),
                    signed.getBytes(StandardCharsets.UTF_8), "Encoding", "Clear-signed ASCII armor");
        } catch (Exception error) {
            showError("OpenPGP clear-sign", error.getMessage());
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    private void handleVerifyClearSigned() {
        try {
            OpenPgpOperations.SignedMessageVerificationResult result = OpenPgpOperations.verifyClearSigned(
                    openPgpInputArea.getText(), openPgpPublicKeyArea.getText());
            String content = new String(result.content(), StandardCharsets.UTF_8);
            openPgpOutputArea.setText((result.valid() ? "VALID" : "INVALID")
                    + " OpenPGP clear-signed message\n\nContent:\n" + content);
            publish("OpenPGP Verify Clear-sign", openPgpInputArea.getText().getBytes(StandardCharsets.UTF_8),
                    result.content(), "Result", result.valid() ? "VALID" : "INVALID");
        } catch (Exception error) {
            showError("OpenPGP clear-sign verification", error.getMessage());
        }
    }

    private void handleVerifyDetached() {
        try {
            byte[] input = requireInput();
            OpenPgpOperations.VerificationResult result = OpenPgpOperations.verifyDetached(
                    new String(input, StandardCharsets.UTF_8), openPgpSignatureArea.getText(), openPgpPublicKeyArea.getText());
            openPgpOutputArea.setText(com.cryptocarver.service.ReportWords.sentence(result.valid() ? "VALID OpenPGP detached signature" : "INVALID OpenPGP detached signature"));
            publish("OpenPGP Verify Detached", input, null, "Result", result.valid() ? "VALID" : "INVALID");
        } catch (Exception error) {
            showError("OpenPGP verification", error.getMessage());
        }
    }

    /** Shows public metadata from a detached signature before or after verification. */
    @FXML
    private void handleInspectDetachedSignature() {
        if (missing(openPgpSignatureArea)) return;
        try {
            OpenPgpOperations.DetachedSignatureInspection inspection =
                    OpenPgpOperations.inspectDetachedSignature(openPgpSignatureArea.getText());
            String createdAt = inspection.creationTime() == null ? "Not present" : inspection.creationTime().toString();
            openPgpOutputArea.setText("OpenPGP detached signature inspection"
                    + "\nSigner key ID: " + inspection.signerKeyId()
                    + "\nVersion: " + inspection.version()
                    + "\nSignature type: " + inspection.signatureType()
                    + "\nPublic-key algorithm: " + inspection.keyAlgorithm()
                    + "\nHash algorithm: " + inspection.hashAlgorithm()
                    + "\nCreation time: " + createdAt
                    + "\n\nIntegrity is NOT evaluated until Verify Detached is run with the exact data and public key."
                    + "\nOpenPGP Web-of-Trust is NOT evaluated by this laboratory inspector.");
            if (statusReporter != null) statusReporter.publish(OperationResult.forOperation("OpenPGP Inspect Detached Signature")
                    .detail("Signer key ID", inspection.signerKeyId())
                    .detail("Version", String.valueOf(inspection.version()))
                    .detail("Signature type", inspection.signatureType())
                    .detail("Public-key algorithm", inspection.keyAlgorithm())
                    .detail("Hash algorithm", inspection.hashAlgorithm())
                    .detail("Creation time", createdAt)
                    .detail("Integrity", "NOT EVALUATED")
                    .detail("Web-of-Trust", "NOT EVALUATED")
                    .status("OpenPGP detached signature inspected").build());
        } catch (Exception error) {
            showError("OpenPGP detached signature inspection", error.getMessage());
        }
    }

    /** Encrypts a local binary attachment into an ASCII-armored .pgp file. */
    @FXML
    private void handleEncryptFile() {
        try {
            File source = chooseInputFile("Select file to encrypt");
            if (source == null) return;
            byte[] input = readBounded(source, "Input file");
            File destination = chooseNewOutputFile(source.getName() + ".pgp", "Save encrypted OpenPGP file",
                    "ASCII-armored OpenPGP", "*.pgp", "*.asc");
            if (destination == null) return;
            byte[] armored = OpenPgpOperations.encrypt(input, openPgpPublicKeyArea.getText())
                    .getBytes(StandardCharsets.UTF_8);
            writeNew(destination, armored);
            openPgpOutputArea.setText(UiText.localize("Encrypted " + input.length + " bytes to " + destination.getName()
                    + " (ASCII-armored OpenPGP)."));
            publish("OpenPGP Encrypt File", input, armored, "Destination", destination.getName());
        } catch (Exception error) {
            showError("OpenPGP file encryption", error.getMessage());
        }
    }

    /** Decrypts a CryptoCarver/GnuPG ASCII-armored attachment to a new file. */
    @FXML
    private void handleDecryptFile() {
        char[] passphrase = passphrase();
        try {
            File source = chooseInputFile("Select ASCII-armored OpenPGP file to decrypt");
            if (source == null) return;
            byte[] encrypted = readBounded(source, "Encrypted file");
            File destination = chooseNewOutputFile(removeKnownOpenPgpExtension(source.getName()),
                    "Save decrypted file", "All files", "*.*");
            if (destination == null) return;
            OpenPgpOperations.DecryptionResult result = OpenPgpOperations.decrypt(
                    new String(encrypted, StandardCharsets.UTF_8), openPgpSecretKeyArea.getText(), passphrase);
            writeNew(destination, result.plaintext());
            openPgpOutputArea.setText(UiText.localize("Decrypted " + result.plaintext().length + " bytes to " + destination.getName()
                    + (result.integrityProtected() ? " (integrity protected)." : " (without integrity protection).")));
            publish("OpenPGP Decrypt File", encrypted, result.plaintext(), "Destination", destination.getName());
        } catch (Exception error) {
            showError("OpenPGP file decryption", error.getMessage());
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    /** Signs a file's exact bytes and writes a detached ASCII-armored signature. */
    @FXML
    private void handleSignFileDetached() {
        char[] passphrase = passphrase();
        try {
            File source = chooseInputFile("Select file to sign");
            if (source == null) return;
            byte[] input = readBounded(source, "Input file");
            File destination = chooseNewOutputFile(source.getName() + ".asc", "Save detached OpenPGP signature",
                    "ASCII-armored OpenPGP signature", "*.asc", "*.sig");
            if (destination == null) return;
            byte[] signature = OpenPgpOperations.signDetached(input, openPgpSecretKeyArea.getText(), passphrase)
                    .getBytes(StandardCharsets.UTF_8);
            writeNew(destination, signature);
            openPgpOutputArea.setText(UiText.localize("Detached signature for " + source.getName() + " saved as " + destination.getName() + "."));
            publish("OpenPGP Sign File Detached", input, signature, "Signature", destination.getName());
        } catch (Exception error) {
            showError("OpenPGP file signing", error.getMessage());
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    /** Verifies a detached signature against the exact bytes of a selected file. */
    @FXML
    private void handleVerifyFileDetached() {
        try {
            File source = chooseInputFile("Select signed file");
            if (source == null) return;
            File signatureFile = chooseInputFile("Select detached OpenPGP signature");
            if (signatureFile == null) return;
            byte[] input = readBounded(source, "Signed file");
            String signature = new String(readBounded(signatureFile, "Detached signature"), StandardCharsets.UTF_8);
            OpenPgpOperations.VerificationResult result = OpenPgpOperations.verifyDetached(
                    input, signature, openPgpPublicKeyArea.getText());
            String status = result.valid() ? "VALID" : "INVALID";
            openPgpOutputArea.setText(status + " detached OpenPGP file signature\nFile: " + source.getName()
                    + "\nSignature: " + signatureFile.getName() + "\nSigner: " + result.signerKeyId());
            publish("OpenPGP Verify File Detached", input, null, "Result", status);
        } catch (Exception error) {
            showError("OpenPGP file signature verification", error.getMessage());
        }
    }

    @FXML
    private void handleProbeGnuPg() {
        GnuPgInterop.Availability status = GnuPgInterop.probe();
        if (contextualHelpState != null) contextualHelpState.setSelection(HelpContext.Selection.OPENPGP_GNUPG_AVAILABLE,
                HelpContext.PublicSelection.flag(status.available()));
        String message = status.available()
                ? "GnuPG available: " + status.version() + " (" + status.executable() + ")"
                : status.message();
        openPgpGnuPgStatusLabel.setText(UiText.localize(message));
        if (statusReporter != null) statusReporter.updateStatus(message);
    }

    /** Runs the explicitly requested, isolated cross-tool OpenPGP lab. */
    @FXML
    private void handleRunGnuPgInterop() {
        final byte[] data;
        final char[] passphrase = passphrase();
        final String publicKey = openPgpPublicKeyArea.getText();
        final String secretKey = openPgpSecretKeyArea.getText();
        try {
            data = requireInput();
            if (!GnuPgInterop.probe().available()) {
                throw new IllegalStateException("GnuPG is not available. Use Check GnuPG… to inspect the configured binary.");
            }
        } catch (Exception error) {
            Arrays.fill(passphrase, '\0');
            showError("GnuPG interoperability", error.getMessage());
            return;
        }
        openPgpGnuPgStatusLabel.setText(t("module.pgp.gpgRunning"));
        CompletableFuture.supplyAsync(() -> {
            try {
                return GnuPgInterop.exerciseBidirectional(publicKey, secretKey, passphrase, data);
            } catch (Exception error) {
                throw new IllegalStateException(error.getMessage(), error);
            } finally {
                Arrays.fill(passphrase, '\0');
            }
        }).whenComplete((result, error) -> Platform.runLater(() -> {
            if (error != null) {
                String message = error.getCause() == null ? error.getMessage() : error.getCause().getMessage();
                openPgpGnuPgStatusLabel.setText(t("module.pgp.gpgFailed"));
                showError("GnuPG interoperability", message);
                return;
            }
            String status = result.successful() ? "SUCCESS" : "FAILED";
            openPgpGnuPgStatusLabel.setText(t("module.pgp.gpgStatus", com.cryptocarver.service.ReportWords.value("Status", status)));
            openPgpOutputArea.setText("GnuPG / CryptoCarver interoperability: " + status + "\n" + result.message()
                    + "\n\nThe isolated GnuPG home has been removed. Trust is not evaluated.");
            publish("OpenPGP GnuPG Interoperability", data, null, "Result", status);
        }));
    }

    @FXML
    private void handleVerifyWithGnuPg() {
        if (missing(openPgpInputArea, openPgpSignatureArea, openPgpPublicKeyArea)) return;
        final byte[] data;
        final String publicKey = openPgpPublicKeyArea.getText();
        final String signature = openPgpSignatureArea.getText();
        try {
            data = requireInput();
        } catch (Exception error) {
            showError("GnuPG verification", error.getMessage());
            return;
        }
        openPgpGnuPgStatusLabel.setText(t("module.pgp.gpgVerifyRunning"));
        CompletableFuture.supplyAsync(() -> {
            try {
                return GnuPgInterop.verifyDetached(publicKey, data, signature);
            } catch (Exception error) {
                throw new IllegalStateException(error.getMessage(), error);
            }
        }).whenComplete((result, error) -> Platform.runLater(() -> {
            if (error != null) {
                String message = error.getCause() == null ? error.getMessage() : error.getCause().getMessage();
                openPgpGnuPgStatusLabel.setText(t("module.pgp.gpgVerifyFailed"));
                showError("GnuPG verification", message);
                return;
            }
            String message = result.cryptographicallyValid() ? "VALID" : "INVALID";
            openPgpGnuPgStatusLabel.setText(com.cryptocarver.service.ReportWords.sentence(result.message()));
            openPgpOutputArea.setText("GnuPG detached signature: " + message + "\n" + result.message());
            publish("OpenPGP Verify Detached (GnuPG)", data, null, "Result", message);
        }));
    }

    @FXML
    private void handleInspectPublicKey() {
        if (missing(openPgpPublicKeyArea)) return;
        inspectKey(openPgpPublicKeyArea.getText(), "OpenPGP Public Key Inspection");
    }

    @FXML
    private void handleInspectSecretKey() {
        if (missing(openPgpSecretKeyArea)) return;
        inspectKey(openPgpSecretKeyArea.getText(), "OpenPGP Secret Key Inspection");
    }

    @FXML
    private void handleLoadPublicKey() {
        loadKey(openPgpPublicKeyArea, "OpenPGP public key", "*.asc", "*.pgp", "*.gpg", "*.pub");
    }

    @FXML
    private void handleLoadSecretKey() {
        loadKey(openPgpSecretKeyArea, "OpenPGP secret key", "*.asc", "*.pgp", "*.gpg", "*.key");
    }

    @FXML
    private void handleSavePublicKey() {
        saveKey(openPgpPublicKeyArea.getText(), "cryptocarver-openpgp-public.asc", "OpenPGP public key");
    }

    @FXML
    private void handleSaveSecretKey() {
        saveKey(openPgpSecretKeyArea.getText(), "cryptocarver-openpgp-secret.asc", "OpenPGP secret key");
    }

    @FXML
    private void handleLoadInput() {
        loadText(openPgpInputArea, "OpenPGP message or text", "*.asc", "*.pgp", "*.gpg", "*.txt");
    }

    @FXML
    private void handleLoadSignature() {
        loadText(openPgpSignatureArea, "OpenPGP detached signature", "*.asc", "*.sig", "*.pgp", "*.gpg");
    }

    @FXML
    private void handleSaveOutput() {
        saveText(openPgpOutputArea.getText(), "cryptocarver-openpgp-output.asc", "OpenPGP output");
    }

    @FXML
    private void handleSaveSignature() {
        saveText(openPgpSignatureArea.getText(), "cryptocarver-openpgp-signature.asc", "OpenPGP detached signature");
    }

    @FXML
    private void handleClear() {
        // The keys stay: they have a button of their own, and a generated one is nowhere else.
        java.util.Set<Node> data = java.util.Set.of(openPgpInputArea, openPgpSignatureArea, openPgpOutputArea);
        ShownNodes.visitPage(openPgpRoot, node -> { if (data.contains(node)) PageTools.startAgain((TextInputControl) node); });
    }

    @FXML
    private void handleClearSecretMaterial() {
        openPgpSecretKeyArea.clear();
        openPgpPassphraseField.clear();
        if (statusReporter != null) statusReporter.updateStatus("OpenPGP secret material cleared from the visible form");
    }

    private byte[] requireInput() {
        if (openPgpInputArea.getText() == null || openPgpInputArea.getText().isEmpty()) {
            throw new IllegalArgumentException("Input data is required");
        }
        return openPgpInputArea.getText().getBytes(StandardCharsets.UTF_8);
    }

    private char[] passphrase() {
        return openPgpPassphraseField.getText() == null ? new char[0] : openPgpPassphraseField.getText().toCharArray();
    }

    private File chooseInputFile(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("All files"), "*.*"));
        return chooser.showOpenDialog(openPgpOutputArea.getScene() == null ? null : openPgpOutputArea.getScene().getWindow());
    }

    private File chooseNewOutputFile(String filename, String title, String description, String... patterns) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.setInitialFileName(filename);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(description, patterns));
        File selected = chooser.showSaveDialog(openPgpOutputArea.getScene() == null ? null : openPgpOutputArea.getScene().getWindow());
        if (selected != null && Files.exists(selected.toPath())) {
            throw new IllegalArgumentException("Destination already exists; choose a new file to avoid overwriting it");
        }
        return selected;
    }

    private static byte[] readBounded(File file, String description) throws Exception {
        long size = Files.size(file.toPath());
        if (size > MAX_TEXT_FILE_BYTES) {
            throw new IllegalArgumentException(description + " exceeds the laboratory limit of " + MAX_TEXT_FILE_BYTES + " bytes");
        }
        return Files.readAllBytes(file.toPath());
    }

    private static void writeNew(File file, byte[] bytes) throws Exception {
        Files.write(file.toPath(), bytes, java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE);
    }

    private static String removeKnownOpenPgpExtension(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        for (String extension : List.of(".pgp", ".gpg", ".asc")) {
            if (lower.endsWith(extension) && name.length() > extension.length()) {
                return name.substring(0, name.length() - extension.length());
            }
        }
        return name + ".decrypted";
    }

    private void publish(String operation, byte[] input, byte[] output, String detail, String value) {
        if (statusReporter != null) {
            statusReporter.publish(OperationResult.forOperation(operation).input(input).output(output)
                    .detail(detail, value).status(operation + " completed").build());
        }
    }

    private void showError(String title, String message) {
        if (statusReporter != null) statusReporter.showError(title, message);
    }

    private void inspectKey(String armored, String operation) {
        try {
            OpenPgpOperations.KeyInspection result = OpenPgpOperations.inspectKey(armored);
            String details = formatInspection(result);
            openPgpOutputArea.setText(details);
            publish(operation, null, null, "Fingerprint", result.fingerprint());
        } catch (Exception error) {
            showError(operation, error.getMessage());
        }
    }

    private void loadKey(TextArea destination, String description, String... patterns) {
        loadText(destination, description, patterns);
    }

    private void loadText(TextArea destination, String description, String... patterns) {
        try {
            FileChooser chooser = new FileChooser();
            chooser.setTitle(UiText.localize("Load " + description));
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(description, patterns));
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("All files"), "*"));
            File file = chooser.showOpenDialog(destination.getScene() == null ? null : destination.getScene().getWindow());
            if (file == null) return;
            if (Files.size(file.toPath()) > MAX_TEXT_FILE_BYTES) {
                throw new IllegalArgumentException(description + " exceeds the laboratory limit of " + MAX_TEXT_FILE_BYTES + " bytes");
            }
            destination.setText(Files.readString(file.toPath(), StandardCharsets.UTF_8));
            if (statusReporter != null) statusReporter.updateStatus(description + " loaded: " + file.getName());
        } catch (Exception error) {
            showError("OpenPGP key loading", error.getMessage());
        }
    }

    private void saveKey(String armored, String filename, String description) {
        saveText(armored, filename, description);
    }

    private void saveText(String text, String filename, String description) {
        try {
            if (text == null || text.isBlank()) throw new IllegalArgumentException("No data is available to save");
            FileChooser chooser = new FileChooser();
            chooser.setTitle(UiText.localize("Save " + description));
            chooser.setInitialFileName(filename);
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("ASCII-armored OpenPGP"), "*.asc"));
            File file = chooser.showSaveDialog(openPgpOutputArea.getScene() == null ? null : openPgpOutputArea.getScene().getWindow());
            if (file == null) return;
            Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
            if (statusReporter != null) statusReporter.updateStatus("OpenPGP artifact saved: " + file.getName());
        } catch (Exception error) {
            showError("OpenPGP key saving", error.getMessage());
        }
    }

    private static String formatInspection(OpenPgpOperations.KeyInspection result) {
        return "OPENPGP KEY INSPECTION\n"
                + "Type: " + (result.secretKeyMaterial() ? "Secret key ring (metadata only)" : "Public key ring") + "\n"
                + "Key ID: " + result.keyId() + "\n"
                + "Fingerprint: " + result.fingerprint() + "\n"
                + "Algorithm tag: " + result.algorithm() + "\n"
                + "Bit strength: " + result.bitStrength() + "\n"
                + "Encryption capable: " + result.encryptionCapable() + "\n"
                + "Signing capable: " + result.signingCapable() + "\n"
                + "User IDs: " + (result.userIds().isEmpty() ? "(none)" : String.join(" | ", result.userIds()));
    }
}
