package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.crypto.SignatureOperations;
import com.cryptocarver.crypto.MACOperations;
import com.cryptocarver.util.DataConverter;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Controller for Authentication operations (Digital Signatures and MAC)
 * Designed for Modern UI
 *
 * @author Felipe
 */
public class AuthenticationController {

    @FXML private VBox authenticationRoot;
    private ModuleI18n.Binding moduleI18n;

    private static final Logger LOG = LoggerFactory.getLogger(AuthenticationController.class);

    private StatusReporter mainController;
    private final AtomicReference<StatusReporter> coordinatorStatusReporter = new AtomicReference<>();
    private final AuthenticationKeyState authenticationKeyState = new AuthenticationKeyState();
    private AuthenticationSignatureCoordinator signatureCoordinator;
    private AuthenticationMacCoordinator macCoordinator;
    private AuthenticationKeyCoordinator keyCoordinator;
    private boolean preflightListenersInstalled;

    // Shared UI components
    @FXML private TextArea authInputArea;
    @FXML private TextArea authOutputArea;
    @FXML private ResultCard authResultCard;
    @FXML private javafx.scene.layout.HBox authInputFormatSlot;
    @FXML private TitledPane signaturePane;
    @FXML private TitledPane macPane;
    @FXML private javafx.scene.layout.HBox signatureActions;
    @FXML private javafx.scene.layout.HBox macActions;
    @FXML private VBox signatureVerifyBox;
    @FXML private VBox macVerifyBox;
    private ComboBox<String> inputFormatCombo;
    private ComboBox<String> outputFormatCombo;

    // Digital Signatures UI
    @FXML private ComboBox<String> signatureTemplateCombo;
    @FXML private ComboBox<String> signatureAlgorithmCombo;
    @FXML private Label signatureKeyStatusLabel;
    @FXML private TextField signatureVerifyField;

    // Digital Signatures Keys
    @FXML private TextArea signaturePrivateKeyArea;
    @FXML private TextArea signaturePublicKeyArea;
    @FXML private MenuButton sigPrivKeyShelfMenu;
    @FXML private MenuButton sigPubKeyShelfMenu;
    @FXML private MenuButton macKeyShelfMenu;

    // MAC UI
    @FXML private ComboBox<String> authMacAlgorithmCombo;
    @FXML private TextField authMacKeyField;
    @FXML private Label authMacKeyInfoLabel;
    @FXML private ComboBox<String> authMacTruncationCombo;
    @FXML private TextField authMacVerifyField;
    @FXML private TextField authMacNonceField;
    @FXML private VBox authMacNonceGroup;
    @FXML private Label authMacAlgorithmInfoLabel;
    @FXML private Label authMacWarningLabel;
    @FXML private ComboBox<String> macKeySourceCombo;
    @FXML private ComboBox<String> macHsmKeyCombo;
    @FXML private Button macSaveToLabBtn;
    @FXML private Button macInspectKeyBtn;

    @FXML private Label sigPrivKeyBadgeLabel;
    @FXML private Label sigPubKeyBadgeLabel;
    @FXML private Label sigVerifyBadgeLabel;
    @FXML private Label macKeyBadgeLabel;
    @FXML private Label macVerifyBadgeLabel;

    private com.cryptocarver.ui.component.MaterialFieldBadge sigPrivKeyBadge;
    private com.cryptocarver.ui.component.MaterialFieldBadge sigPubKeyBadge;
    private com.cryptocarver.ui.component.MaterialFieldBadge sigVerifyBadge;
    private com.cryptocarver.ui.component.MaterialFieldBadge macKeyBadge;
    private com.cryptocarver.ui.component.MaterialFieldBadge macVerifyBadge;

    public AuthenticationController() {
    }

    @FXML
    public void initialize() {
        moduleI18n = ModuleI18n.bind(authenticationRoot, ModuleTextCatalog.authentication());
        initializeSignatures(signatureAlgorithmCombo, signatureKeyStatusLabel, signatureVerifyField,
                signaturePrivateKeyArea, signaturePublicKeyArea);
        initializeMAC(authMacAlgorithmCombo, authMacKeyField, authMacKeyInfoLabel,
                authMacTruncationCombo, authMacVerifyField, authMacNonceField,
                authMacNonceGroup, authMacAlgorithmInfoLabel, authMacWarningLabel,
                macKeySourceCombo, macHsmKeyCombo);

        IngestionUIHelper.bindField(signaturePrivateKeyArea, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_PRIVATE_KEY);
        IngestionUIHelper.bindField(signaturePublicKeyArea, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_PUBLIC_KEY, com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_CERTIFICATE);
        IngestionUIHelper.bindField(authMacKeyField, null, com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX, com.cryptocarver.model.MaterialDetectionResult.MaterialType.BASE64, com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);

        initBadges();
        updateMacKeyBadgeState();
        authResultCard.connectTo(() -> mainController, this::useResultAsInput);
        OperationPages.install(authenticationRoot);
        showWith(signaturePane, signatureVerifyBox);
        showWith(macPane, macVerifyBox);
    }

    PageSurface signatureSurface() { return new PageSurface(authInputFormatSlot, authResultCard, signatureActions); }

    PageSurface macSurface() { return new PageSurface(authInputFormatSlot, authResultCard, macActions); }

    /** The value to check comes after the message, which both pages share, but belongs to one of them. */
    private static void showWith(TitledPane page, VBox part) {
        part.visibleProperty().bind(page.visibleProperty());
        part.managedProperty().bind(part.visibleProperty());
        UiStateSnapshot.keepInScreen(part, (javafx.scene.Parent) page.getContent());
    }

    private void useResultAsInput() {
        String shown = authOutputArea.getText();
        if (shown == null || shown.isEmpty()) return;
        String format = outputFormatCombo == null ? null : outputFormatCombo.getValue();
        authInputArea.setText(shown);
        if (format != null && mainController != null) mainController.setInputFormat(format);
    }

    TextArea getInputArea() { return authInputArea; }

    private void initBadges() {
        if (sigPrivKeyBadgeLabel != null && sigPrivKeyBadge == null) {
            sigPrivKeyBadge = new com.cryptocarver.ui.component.MaterialFieldBadge("Private Key");
            sigPrivKeyBadge.attach(signaturePrivateKeyArea, "PEM");
            sigPrivKeyBadge.showIn(sigPrivKeyBadgeLabel);
        }
        if (sigPubKeyBadgeLabel != null && sigPubKeyBadge == null) {
            sigPubKeyBadge = new com.cryptocarver.ui.component.MaterialFieldBadge("Public Key");
            sigPubKeyBadge.attach(signaturePublicKeyArea, "PEM");
            sigPubKeyBadge.showIn(sigPubKeyBadgeLabel);
        }
        if (sigVerifyBadgeLabel != null && sigVerifyBadge == null) {
            sigVerifyBadge = new com.cryptocarver.ui.component.MaterialFieldBadge("Signature to verify");
            sigVerifyBadge.attach(signatureVerifyField, "Hex / Base64");
            sigVerifyBadge.showIn(sigVerifyBadgeLabel);
        }
        if (macKeyBadgeLabel != null && macKeyBadge == null) {
            macKeyBadge = new com.cryptocarver.ui.component.MaterialFieldBadge("MAC Key");
            macKeyBadge.attach(authMacKeyField, "Hex");
            macKeyBadge.showIn(macKeyBadgeLabel);
        }
        if (macVerifyBadgeLabel != null && macVerifyBadge == null) {
            macVerifyBadge = new com.cryptocarver.ui.component.MaterialFieldBadge("MAC to verify");
            macVerifyBadge.attach(authMacVerifyField, "Hex / Base64");
            macVerifyBadge.showIn(macVerifyBadgeLabel);
        }
    }

    public void init(StatusReporter mainController,
            ComboBox<String> inputFormatCombo,
            ComboBox<String> outputFormatCombo) {
        this.mainController = mainController;
        coordinatorStatusReporter.set(mainController);
        this.inputFormatCombo = inputFormatCombo;
        this.outputFormatCombo = outputFormatCombo;
        signatureCoordinator = null;
        macCoordinator = null;
        keyCoordinator = null;
        installPreflightListeners();
    }

    /**
     * Receives an in-memory laboratory key pair from the asymmetric key workbench.
     * This prepares the signature form only; it never signs or verifies data.
     */
    public void loadGeneratedKeyPair(java.security.KeyPair keyPair, String publicPem, String privatePem) { keyCoordinator().loadGeneratedKeyPair(keyPair, publicPem, privatePem); }

    private void installPreflightListeners() {
        if (preflightListenersInstalled) return;
        preflightListenersInstalled = true;
        observePreflight(authInputArea);
        observePreflight(signaturePrivateKeyArea);
        observePreflight(signaturePublicKeyArea);
        observePreflight(authMacKeyField);
        observePreflight(signatureAlgorithmCombo);
        observePreflight(authMacAlgorithmCombo);
        observePreflight(macKeySourceCombo);
        observePreflight(macHsmKeyCombo);
    }

    private void observePreflight(TextInputControl control) {
        if (control != null) control.textProperty().addListener((obs, previous, value) -> refreshPreflight());
    }

    private void observePreflight(ComboBox<?> control) {
        if (control != null) control.valueProperty().addListener((obs, previous, value) -> refreshPreflight());
    }

    private void refreshPreflight() {
        if (mainController instanceof ModernMainController modern) modern.updateReadinessPanel();
    }

    /**
     * Initialize Digital Signatures components
     */
    public void initializeSignatures(ComboBox<String> algorithmCombo,
            Label statusLabel,
            TextField verifyField,
            TextArea privateKeyArea,
            TextArea publicKeyArea) {
        this.signatureAlgorithmCombo = algorithmCombo;
        this.signatureKeyStatusLabel = statusLabel;
        this.signatureVerifyField = verifyField;
        this.signaturePrivateKeyArea = privateKeyArea;
        this.signaturePublicKeyArea = publicKeyArea;
        signatureCoordinator = null;
        keyCoordinator = null;

        // Populate signature algorithms
        signatureAlgorithmCombo.getItems().addAll(SignatureOperations.SUPPORTED_ALGORITHMS);
        signatureAlgorithmCombo.setValue("RSA-SHA256-PKCS1");

        refreshSignatureTemplateCombo();
    }

    private void refreshSignatureTemplateCombo() {
        SafeTemplateUIHelper.populateTemplateCombo(
                signatureTemplateCombo,
                com.cryptocarver.model.SafeTemplateAllowlist.MODULE_DIGITAL_SIGNATURES,
                List.of("Sign/Verify RSA-SHA256-PKCS1")
        );
    }

    @FXML
    private void handleApplySignatureTemplate() {
        String template = signatureTemplateCombo != null ? signatureTemplateCombo.getValue() : null;
        if (template == null) return;

        Map<String, java.util.function.Consumer<String>> setters = Map.of(
                "signatureAlgorithmCombo", v -> { if (signatureAlgorithmCombo != null) signatureAlgorithmCombo.setValue(v); },
                "inputFormatCombo", v -> { if (mainController != null) mainController.setInputFormat(v); },
                "outputFormatCombo", v -> { if (mainController != null) mainController.setOutputFormat(v); }
        );

        SafeTemplateUIHelper.applySelectedTemplate(
                template,
                com.cryptocarver.model.SafeTemplateAllowlist.MODULE_DIGITAL_SIGNATURES,
                () -> {
                    if (template.contains("RSA-SHA256-PKCS1")) {
                        signatureAlgorithmCombo.setValue("RSA-SHA256-PKCS1");
                        if (mainController != null) {
                            mainController.setInputFormat("Text (UTF-8)");
                            mainController.setOutputFormat("Hexadecimal");
                            mainController.updateStatus("Template Applied: Sign/Verify RSA-SHA256-PKCS1");
                        }
                    }
                },
                setters,
                mainController
        );
    }

    @FXML
    private void handleSaveSignatureTemplate() {
        Map<String, String> params = new java.util.LinkedHashMap<>();
        if (signatureAlgorithmCombo != null && signatureAlgorithmCombo.getValue() != null) params.put("signatureAlgorithmCombo", signatureAlgorithmCombo.getValue());
        if (inputFormatCombo != null && inputFormatCombo.getValue() != null) params.put("inputFormatCombo", inputFormatCombo.getValue());
        if (outputFormatCombo != null && outputFormatCombo.getValue() != null) params.put("outputFormatCombo", outputFormatCombo.getValue());
        javafx.stage.Window owner = signatureTemplateCombo != null && signatureTemplateCombo.getScene() != null ? signatureTemplateCombo.getScene().getWindow() : null;
        SafeTemplateUIHelper.saveCurrentAsTemplate(owner, com.cryptocarver.model.SafeTemplateAllowlist.MODULE_DIGITAL_SIGNATURES, params, this::refreshSignatureTemplateCombo, mainController);
    }

    @FXML
    private void handleExportSignatureTemplate() {
        javafx.stage.Window owner = signatureTemplateCombo != null && signatureTemplateCombo.getScene() != null ? signatureTemplateCombo.getScene().getWindow() : null;
        SafeTemplateUIHelper.exportSelectedTemplate(owner, com.cryptocarver.model.SafeTemplateAllowlist.MODULE_DIGITAL_SIGNATURES, signatureTemplateCombo, mainController);
    }

    @FXML
    private void handleImportSignatureTemplate() {
        javafx.stage.Window owner = signatureTemplateCombo != null && signatureTemplateCombo.getScene() != null ? signatureTemplateCombo.getScene().getWindow() : null;
        SafeTemplateUIHelper.importTemplate(owner, com.cryptocarver.model.SafeTemplateAllowlist.MODULE_DIGITAL_SIGNATURES, this::refreshSignatureTemplateCombo, mainController);
    }

    @FXML
    private void handleDeleteSignatureTemplate() {
        javafx.stage.Window owner = signatureTemplateCombo != null && signatureTemplateCombo.getScene() != null ? signatureTemplateCombo.getScene().getWindow() : null;
        SafeTemplateUIHelper.deleteSelectedTemplate(owner, com.cryptocarver.model.SafeTemplateAllowlist.MODULE_DIGITAL_SIGNATURES, signatureTemplateCombo, this::refreshSignatureTemplateCombo, mainController);
    }

    @FXML
    private void handleResetSignatureDefaults() {
        signatureAlgorithmCombo.setValue("RSA-SHA256-PKCS1");
        signaturePrivateKeyArea.setText("");
        signaturePublicKeyArea.setText("");
        authInputArea.setText("");
        authOutputArea.setText("");
        signatureVerifyField.setText("");
        if (mainController != null) {
            mainController.setInputFormat("Text (UTF-8)");
            mainController.setOutputFormat("Hexadecimal");
            mainController.updateStatus(com.cryptocarver.service.I18nService.getInstance().text("module.auth.reset"));
        }
    }

    /**
     * Initialize MAC components
     */
    public void initializeMAC(ComboBox<String> algorithmCombo,
            TextField keyField,
            Label keyInfoLabel,
            ComboBox<String> truncationCombo,
            TextField verifyField,
            TextField nonceField,
            VBox nonceGroup,
            Label algorithmInfoLabel,
            Label warningLabel,
            ComboBox<String> keySourceCombo,
            ComboBox<String> hsmKeyCombo) {
        this.authMacAlgorithmCombo = algorithmCombo;
        this.authMacKeyField = keyField;
        this.authMacKeyInfoLabel = keyInfoLabel;
        this.authMacTruncationCombo = truncationCombo;
        this.authMacVerifyField = verifyField;
        this.authMacNonceField = nonceField;
        this.authMacNonceGroup = nonceGroup;
        this.authMacAlgorithmInfoLabel = algorithmInfoLabel;
        this.authMacWarningLabel = warningLabel;
        this.macKeySourceCombo = keySourceCombo;
        this.macHsmKeyCombo = hsmKeyCombo;
        macCoordinator = null;
        if (hsmKeyCombo != null) {
            hsmKeyCombo.setCellFactory(lv -> new javafx.scene.control.ListCell<String>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        var km = com.cryptocarver.crypto.hsm.SimulatedHsmProvider.getInstance().getKeyMetadata(item);
                        if (km != null) {
                            String kcvShort = km.getKcv() != null && km.getKcv().length() >= 6 ? km.getKcv().substring(0, 6) : km.getKcv();
                            String prefix = km.hasKeyMaterial() ? "" : "[Metadata-only] ";
                            setText(prefix + km.getName() + " — " + km.getAlgorithm() + " — KCV " + kcvShort);
                        } else {
                            setText(item);
                        }
                    }
                }
            });
            hsmKeyCombo.setConverter(new javafx.util.StringConverter<String>() {
                @Override
                public String toString(String item) {
                    if (item == null) return "";
                    var km = com.cryptocarver.crypto.hsm.SimulatedHsmProvider.getInstance().getKeyMetadata(item);
                    if (km != null) {
                        String kcvShort = km.getKcv() != null && km.getKcv().length() >= 6 ? km.getKcv().substring(0, 6) : km.getKcv();
                        String prefix = km.hasKeyMaterial() ? "" : "[Metadata-only] ";
                        return prefix + km.getName() + " — " + km.getAlgorithm() + " — KCV " + kcvShort;
                    }
                    return item;
                }
                @Override
                public String fromString(String string) {
                    return string;
                }
            });
            hsmKeyCombo.valueProperty().addListener((obs, oldVal, newVal) -> updateMacKeyBadgeState());
        }

        if (macKeySourceCombo != null) {
            macKeySourceCombo.getItems().addAll("Manual Input", "Simulated HSM", "PKCS#11 Token");
            macKeySourceCombo.setValue("Manual Input");
            LocalizedChoices.install(macKeySourceCombo);
            macKeySourceCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
                updateMacKeySourceVisibility();
                refreshHsmKeys();
                updateMacKeyBadgeState();
            });
            macKeySourceCombo.setOnAction(e -> {
                updateMacKeySourceVisibility();
                refreshHsmKeys();
                updateMacKeyBadgeState();
            });
        }

        updateMacKeySourceVisibility();
        refreshHsmKeys();

        // Populate MAC algorithms
        authMacAlgorithmCombo.getItems().addAll(MACOperations.SUPPORTED_ALGORITHMS);
        authMacAlgorithmCombo.getItems().addAll("GMAC-AES", "Poly1305");
        authMacAlgorithmCombo.setValue("HMAC-SHA256");

        // Update key info and truncation on algorithm change
        authMacAlgorithmCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                updateMacPresentation(newVal);
            }
        });

        updateMacPresentation("HMAC-SHA256");
    }

    /**
     * Loads a reproducible Secure Messaging vector into the real Modern UI MAC
     * controls. These controls live in Authentication, not in Payments.
     */
    public void loadSecureMessagingProfile(com.cryptocarver.model.payments.PaymentProfile profile) {
        if (profile == null) {
            throw new IllegalArgumentException("Laboratory profile is required");
        }
        if (profile.getType() != com.cryptocarver.model.payments.PaymentProfile.ProfileType.SECURE_MESSAGING) {
            throw new IllegalArgumentException("Profile is not a Secure Messaging vector");
        }

        if (authMacKeyField != null) {
            authMacKeyField.setText(profile.getInput("sessionKey"));
        }
        if (authInputArea != null) {
            authInputArea.setText(profile.getInput("apdu"));
        }

        String requestedAlgorithm = profile.getParameter("algorithm");
        if (authMacAlgorithmCombo != null && requestedAlgorithm != null) {
            if (requestedAlgorithm.contains("Algorithm 3")) {
                authMacAlgorithmCombo.setValue("ANSI-X9.19");
            } else {
            String selected = authMacAlgorithmCombo.getItems().stream()
                    .filter(item -> item.equalsIgnoreCase(requestedAlgorithm)
                            || item.toLowerCase().contains(requestedAlgorithm.toLowerCase())
                            || requestedAlgorithm.toLowerCase().contains(item.toLowerCase()))
                    .findFirst()
                    .orElse(null);
            if (selected != null) {
                authMacAlgorithmCombo.setValue(selected);
            }
            }
        }
        mainController.updateStatus("Loaded Secure Messaging laboratory profile: " + profile.getName());
    }

    static record MacUiProfile(int outputBytes, String info, String warning,
                               boolean nonceRequired, int defaultTruncation) { }

    static MacUiProfile macUiProfile(String algorithm) {
        return switch (algorithm) {
            case "HMAC-SHA1" -> new MacUiProfile(20,
                    "HMAC with SHA-1 · 20-byte tag · key: " + MACOperations.getExpectedKeySize(algorithm),
                    "Legacy digest. Prefer HMAC-SHA256 or stronger for new designs.", false, 0);
            case "HMAC-SHA256" -> new MacUiProfile(32,
                    "HMAC with SHA-256 · 32-byte tag · key: " + MACOperations.getExpectedKeySize(algorithm),
                    "", false, 0);
            case "HMAC-SHA384" -> new MacUiProfile(48,
                    "HMAC with SHA-384 · 48-byte tag · key: " + MACOperations.getExpectedKeySize(algorithm),
                    "", false, 0);
            case "HMAC-SHA512" -> new MacUiProfile(64,
                    "HMAC with SHA-512 · 64-byte tag · key: " + MACOperations.getExpectedKeySize(algorithm),
                    "", false, 0);
            case "CMAC-AES" -> new MacUiProfile(16,
                    "AES-CMAC · 16-byte tag · key: " + MACOperations.getExpectedKeySize(algorithm),
                    "", false, 0);
            case "CMAC-3DES" -> new MacUiProfile(8,
                    "3DES-CMAC · 8-byte tag · key: " + MACOperations.getExpectedKeySize(algorithm),
                    "3DES is retained for legacy interoperability. Prefer AES-CMAC.", false, 8);
            case "GMAC-AES" -> new MacUiProfile(16,
                    "AES-GMAC · 16-byte authentication tag · AES key: 16, 24 or 32 bytes.",
                    "The nonce must be unique for every message under the same key; 12 bytes is recommended.", true, 0);
            case "Poly1305" -> new MacUiProfile(16,
                    "Poly1305 · 16-byte tag · exactly one unique 32-byte one-time key per message.",
                    "Never reuse a standalone Poly1305 one-time key.", false, 0);
            // BouncyCastle's CBC-MAC, which these use, returns the first half of the last block.
            case "CBC-MAC-AES" -> new MacUiProfile(8,
                    "AES CBC-MAC · 8-byte tag (half of the last block) · key: " + MACOperations.getExpectedKeySize(algorithm),
                    "CBC-MAC is safe only for fixed-length message domains. Prefer AES-CMAC.", false, 8);
            case "CBC-MAC-DES", "CBC-MAC-3DES", "ISO-9797-1-ALG1", "ANSI-X9.9",
                    "Retail-MAC-DES", "Retail-MAC-3DES" ->
                    new MacUiProfile(4,
                            "Legacy/payment MAC · 4-byte tag (half of the last block) · key: "
                                    + MACOperations.getExpectedKeySize(algorithm),
                            "Legacy or payment-specific construction. Confirm padding and truncation with the target profile.",
                            false, 4);
            case "ISO-9797-1-ALG2", "ISO-9797-1-ALG4", "ISO-9797-1-ALG6" ->
                    new MacUiProfile(8,
                            "Legacy/payment MAC · 8-byte native tag · key: "
                                    + MACOperations.getExpectedKeySize(algorithm),
                            "Legacy or payment-specific construction. Confirm padding and truncation with the target profile.",
                            false, 0);
            case "ANSI-X9.19", "AS2805.4.1" ->
                    new MacUiProfile(8,
                            "Legacy/payment MAC · 8-byte native tag · key: "
                                    + MACOperations.getExpectedKeySize(algorithm),
                            "Legacy or payment-specific construction. Confirm padding and truncation with the target profile.",
                            false, 4);
            default -> new MacUiProfile(16, "MAC profile", "Review the algorithm profile before use.", false, 0);
        };
    }

    // ============================================================
    // DIGITAL SIGNATURES OPERATIONS
    // ============================================================

    /**
     * Handle load private key
     */
    public void handleLoadSignPrivateKey() { keyCoordinator().handleLoadPrivateKey(); }

    /**
     * Handle load public key
     */
    public void handleLoadSignPublicKey() { keyCoordinator().handleLoadPublicKey(); }

    /** Paste, validate and load a private PEM key without requiring a temporary file. */
    @FXML
    public void handlePasteSignPrivateKey() { keyCoordinator().handlePastePrivateKey(); }

    /** Paste, validate and load a public PEM key without requiring a temporary file. */
    @FXML
    public void handlePasteSignPublicKey() { keyCoordinator().handlePastePublicKey(); }

    @FXML
    public void handlePopulateSigPrivKeyShelf() { keyCoordinator().handlePopulatePrivateKeyShelf(); }

    @FXML
    public void handlePopulateSigPubKeyShelf() { keyCoordinator().handlePopulatePublicKeyShelf(); }

    @FXML
    public void handlePopulateMacKeyShelf() {
        IngestionUIHelper.populateShelfMenu(macKeyShelfMenu, authMacKeyField, authMacKeyInfoLabel, null,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.BASE64,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);
    }

    @FXML
    public void handlePasteMacKey() {
        IngestionUIHelper.pasteFromClipboard(authMacKeyField, authMacKeyInfoLabel, null,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.BASE64,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);
    }

    @FXML
    public void handleLoadMacKey() {
        IngestionUIHelper.loadFile(authMacKeyField != null && authMacKeyField.getScene() != null ? authMacKeyField.getScene().getWindow() : null,
                authMacKeyField, authMacKeyInfoLabel, null,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.BASE64,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);
    }

    /**
     * Handle sign operation
     */
    public void handleSign() { signatureCoordinator().handleSign(); }

    /**
     * Handle verify signature operation
     */
    public void handleVerify() { signatureCoordinator().handleVerify(); }

    private AuthenticationSignatureCoordinator signatureCoordinator() {
        if (signatureCoordinator == null) {
            ComboBox<String> algorithm = signatureAlgorithmCombo;
            TextArea privateKeyArea = signaturePrivateKeyArea;
            TextArea publicKeyArea = signaturePublicKeyArea;
            TextField signatureValue = signatureVerifyField;
            TextArea inputArea = authInputArea;
            ComboBox<String> inputFormat = inputFormatCombo;
            TextArea outputArea = authOutputArea;
            ComboBox<String> outputFormat = outputFormatCombo;
            AuthenticationKeyState keys = authenticationKeyState;
            Supplier<StatusReporter> reporter = coordinatorStatusReporter::get;
            signatureCoordinator = new AuthenticationSignatureCoordinator(
                    new AuthenticationSignatureCoordinator.View(
                            () -> algorithm, () -> privateKeyArea, () -> publicKeyArea,
                            () -> signatureValue, () -> inputArea, () -> inputFormat,
                            () -> outputArea, () -> outputFormat, () -> keys),
                    reporter);
        }
        return signatureCoordinator;
    }

    private AuthenticationMacCoordinator macCoordinator() {
        if (macCoordinator == null) {
            ComboBox<String> algorithm = authMacAlgorithmCombo;
            TextField key = authMacKeyField;
            ComboBox<String> truncation = authMacTruncationCombo;
            TextField verifyValue = authMacVerifyField;
            TextField nonce = authMacNonceField;
            ComboBox<String> keySource = macKeySourceCombo;
            ComboBox<String> hsmKey = macHsmKeyCombo;
            TextArea inputArea = authInputArea;
            ComboBox<String> inputFormat = inputFormatCombo;
            TextArea outputArea = authOutputArea;
            ComboBox<String> outputFormat = outputFormatCombo;
            Supplier<StatusReporter> reporter = coordinatorStatusReporter::get;
            macCoordinator = new AuthenticationMacCoordinator(
                    new AuthenticationMacCoordinator.View(
                            () -> algorithm, () -> key, () -> truncation, () -> verifyValue,
                            () -> nonce, () -> keySource, () -> hsmKey,
                            () -> inputArea, () -> inputFormat, () -> outputArea, () -> outputFormat),
                    reporter);
        }
        return macCoordinator;
    }

    private AuthenticationKeyCoordinator keyCoordinator() {
        if (keyCoordinator == null) {
            ComboBox<String> algorithm = signatureAlgorithmCombo;
            TextArea privateKeyArea = signaturePrivateKeyArea;
            TextArea publicKeyArea = signaturePublicKeyArea;
            MenuButton privateKeyShelf = sigPrivKeyShelfMenu;
            MenuButton publicKeyShelf = sigPubKeyShelfMenu;
            Label keyStatus = signatureKeyStatusLabel;
            AuthenticationKeyState keys = authenticationKeyState;
            Supplier<StatusReporter> reporter = coordinatorStatusReporter::get;
            keyCoordinator = new AuthenticationKeyCoordinator(
                    new AuthenticationKeyCoordinator.View(
                            () -> algorithm, () -> privateKeyArea, () -> publicKeyArea,
                            () -> privateKeyShelf, () -> publicKeyShelf, () -> keyStatus, () -> keys),
                    reporter);
        }
        return keyCoordinator;
    }

    // ============================================================
    // MAC OPERATIONS
    // ============================================================

    private void updateMacPresentation(String algorithm) {
        MacUiProfile profile = macUiProfile(algorithm);
        String expectedKey = switch (algorithm) {
            case "GMAC-AES" -> "16, 24 or 32 bytes (AES)";
            case "Poly1305" -> "exactly 32 bytes; one-time use";
            default -> MACOperations.getExpectedKeySize(algorithm);
        };
        authMacKeyInfoLabel.setText(UiText.localize("Expected key: " + expectedKey));
        if (authMacAlgorithmInfoLabel != null) authMacAlgorithmInfoLabel.setText(UiText.localize(profile.info()));
        if (authMacWarningLabel != null) {
            boolean warning = profile.warning() != null && !profile.warning().isBlank();
            authMacWarningLabel.setText(warning ? "⚠ " + UiText.localize(profile.warning()) : "");
            authMacWarningLabel.setVisible(warning);
            authMacWarningLabel.setManaged(warning);
        }
        if (authMacNonceGroup != null) {
            authMacNonceGroup.setVisible(profile.nonceRequired());
            authMacNonceGroup.setManaged(profile.nonceRequired());
        }
        if (authMacNonceField != null && !profile.nonceRequired()) authMacNonceField.clear();

        authMacTruncationCombo.getItems().clear();
        authMacTruncationCombo.getItems().add("0 (full — " + profile.outputBytes() + " bytes)");
        for (int size : new int[] {4, 8, 16, 20, 32, 48, 64}) {
            if (size <= profile.outputBytes()) authMacTruncationCombo.getItems().add(String.valueOf(size));
        }
        String selected = profile.defaultTruncation() == 0
                ? authMacTruncationCombo.getItems().get(0)
                : String.valueOf(profile.defaultTruncation());
        authMacTruncationCombo.setValue(selected);

        if (authMacKeyField != null) {
            authMacKeyField.setPromptText(UiText.localize(switch (algorithm) {
                case "Poly1305" -> "32-byte one-time key in hexadecimal (64 hex characters)";
                case "CMAC-AES", "CBC-MAC-AES", "GMAC-AES" -> "AES key in hexadecimal (16, 24 or 32 bytes)";
                case "CMAC-3DES", "CBC-MAC-3DES", "ANSI-X9.19", "AS2805.4.1", "Retail-MAC-3DES" ->
                        "3DES key in hexadecimal (16 or 24 bytes)";
                default -> "MAC key in hexadecimal";
            }));
        }
    }

    private void updateMacKeySourceVisibility() {
        boolean isLab = "Simulated HSM".equals(macKeySourceCombo.getValue());
        boolean isHsm = isLab || "PKCS#11 Token".equals(macKeySourceCombo.getValue());
        if (authMacKeyField != null) {
            authMacKeyField.setVisible(!isHsm);
            authMacKeyField.setManaged(!isHsm);
        }
        if (macHsmKeyCombo != null) {
            macHsmKeyCombo.setVisible(isHsm);
            macHsmKeyCombo.setManaged(isHsm);
        }
        if (macSaveToLabBtn != null) {
            macSaveToLabBtn.setVisible(!isHsm);
            macSaveToLabBtn.setManaged(!isHsm);
        }
        if (macInspectKeyBtn != null) {
            macInspectKeyBtn.setVisible(isLab);
            macInspectKeyBtn.setManaged(isLab);
        }
        updateMacKeyBadgeState();
    }

    private void updateMacKeyBadgeState() {
        if (macKeyBadge == null || macKeySourceCombo == null) return;
        if ("Simulated HSM".equals(macKeySourceCombo.getValue())) {
            String keyId = macHsmKeyCombo == null ? null : macHsmKeyCombo.getValue();
            var km = keyId == null ? null
                    : com.cryptocarver.crypto.hsm.SimulatedHsmProvider.getInstance().getKeyMetadata(keyId);
            if (km == null) {
                macKeyBadge.updateStateIncomplete("Select a key from Key Lab");
            } else {
                macKeyBadge.updateStateKeyReference(km.getName(), km.getAlgorithm(), km.getKcv(), km.hasKeyMaterial());
            }
        } else if ("PKCS#11 Token".equals(macKeySourceCombo.getValue())) {
            String alias = macHsmKeyCombo == null ? null : macHsmKeyCombo.getValue();
            if (alias == null || alias.isBlank()) {
                macKeyBadge.updateStateIncomplete("Select a token key");
            } else {
                macKeyBadge.updateStateKeyReference(alias, "PKCS#11", null, true);
            }
        } else {
            macKeyBadge.updateState();
        }
    }

    public void refreshHsmKeys() {
        if (macHsmKeyCombo != null) {
            String current = macHsmKeyCombo.getValue();
            macHsmKeyCombo.getItems().clear();
            try {
                if (macKeySourceCombo != null && "PKCS#11 Token".equals(macKeySourceCombo.getValue())) {
                    macHsmKeyCombo.getItems().addAll(com.cryptocarver.crypto.hsm.Pkcs11SessionManager.getInstance()
                            .listSecretKeyAliases());
                } else {
                    macHsmKeyCombo.getItems().addAll(com.cryptocarver.crypto.hsm.SimulatedHsmProvider.getInstance().listKeyIds(
                            com.cryptocarver.crypto.hsm.KeyUsage.MAC));
                }
            } catch (Exception ignored) {
                // The token can be connected after this view is initialized.
            }
            if (current != null && macHsmKeyCombo.getItems().contains(current)) {
                macHsmKeyCombo.setValue(current);
            } else if (!macHsmKeyCombo.getItems().isEmpty()) {
                macHsmKeyCombo.setValue(macHsmKeyCombo.getItems().get(0));
            }
        }
    }

    public void saveCurrentKeyToHsm() {
        try {
            if (authMacKeyField == null || authMacKeyField.getText().trim().isEmpty()) {
                mainController.showError("Save Error", "No key to save");
                return;
            }
            byte[] keyBytes = DataConverter.hexToBytes(authMacKeyField.getText().trim());
            String algo = authMacAlgorithmCombo.getValue();
            if (algo == null) algo = "HMAC";
            javax.crypto.spec.SecretKeySpec secretKey = new javax.crypto.spec.SecretKeySpec(keyBytes, algo);
            com.cryptocarver.crypto.hsm.KeyMaterial km = com.cryptocarver.crypto.hsm.KeyMaterialFactory.fromSecretKey(
                null, secretKey,
                com.cryptocarver.crypto.hsm.KeyExportability.NON_EXPORTABLE,
                java.util.Set.of(com.cryptocarver.crypto.hsm.KeyUsage.MAC)
            );
            com.cryptocarver.crypto.hsm.SimulatedHsmProvider.getInstance().importKey(km);
            mainController.showInfo("Success", "Key saved to Lab Cache as " + km.getId());
            refreshHsmKeys();
            macKeySourceCombo.setValue("Simulated HSM");
        } catch (Exception e) {
            mainController.showError("Save Error", "Failed to save key: " + e.getMessage());
        }
    }

    @FXML
    private void handleSaveMacKeyToHsm() {
        saveCurrentKeyToHsm();
    }

    @FXML
    private void handleInspectMacKey() {
        String keyId = macHsmKeyCombo == null ? null : macHsmKeyCombo.getValue();
        if (keyId == null || keyId.isBlank()) {
            mainController.showError("Inspect Error", "No Key Lab entry is currently selected.");
            return;
        }
        if (mainController instanceof ModernMainController modern && modern.getKeysController() != null) {
            modern.navigateTo("Key Lab");
            modern.getKeysController().selectKeyInKeyLab(keyId);
        }
    }

    /** Selects a usable Key Lab key for MAC operations without revealing its bytes. */
    public void selectLabKey(String keyId) {
        var provider = com.cryptocarver.crypto.hsm.SimulatedHsmProvider.getInstance();
        var km = provider.getKeyMetadata(keyId);
        if (km == null) throw new IllegalArgumentException("Key Lab entry was not found: " + keyId);
        if (km.getType() != com.cryptocarver.crypto.hsm.KeyType.SYMMETRIC) {
            throw new IllegalArgumentException("MAC operations require a symmetric Key Lab entry");
        }
        if ("ARCHIVED".equalsIgnoreCase(km.getStatus())) {
            throw new IllegalArgumentException("Restore the archived Key Lab entry before using it");
        }
        if (!km.hasKeyMaterial()) {
            throw new IllegalArgumentException("The selected Key Lab entry contains metadata only; re-import or regenerate its key material");
        }
        if (!km.getUsages().contains(com.cryptocarver.crypto.hsm.KeyUsage.MAC)) {
            throw new IllegalArgumentException("The selected Key Lab entry is not authorized for MAC usage");
        }
        macKeySourceCombo.setValue("Simulated HSM");
        refreshHsmKeys();
        if (!macHsmKeyCombo.getItems().contains(keyId)) {
            throw new IllegalArgumentException("The selected key is not available to the MAC workspace");
        }
        macHsmKeyCombo.setValue(keyId);
        updateMacKeySourceVisibility();
        refreshPreflight();
    }

    public void handleClear() {
        authInputArea.clear();
        authOutputArea.clear();
        signatureVerifyField.clear();
        authMacVerifyField.clear();
        authMacNonceField.clear();
    }

    /**
     * Handle generate MAC
     */
    public void handleGenerateMAC() { macCoordinator().handleGenerateMAC(); }

    /**
     * Handle verify MAC
     */
    public void handleVerifyMAC() { macCoordinator().handleVerifyMAC(); }

}
