package com.cryptocarver.ui;
import com.cryptocarver.service.UiText;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.GridPane;
import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;


import com.cryptocarver.util.DataConverter;
import com.cryptocarver.crypto.JOSEService;
import com.cryptocarver.crypto.JoseNoneJws;
import com.cryptocarver.crypto.JoseKeyMaterial;
import com.cryptocarver.crypto.JoseJwkPolicy;
import com.cryptocarver.crypto.JweComposer;
import com.cryptocarver.crypto.JwtClaimsBuilder;
import com.cryptocarver.crypto.JwtValidator;
import com.cryptocarver.crypto.SignerConfig;
import com.cryptocarver.model.OperationResult;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.*;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.*;
import com.nimbusds.jose.jca.JCAContext;
import com.nimbusds.jwt.*;
import com.nimbusds.jose.util.Base64URL;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.text.Text;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.UUID;
import java.util.Set;
import java.util.Collections;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.ArrayList;
import java.util.function.BiConsumer;
import com.cryptocarver.model.help.HelpContextSource;

import javafx.fxml.Initializable;
import java.net.URL;
import java.util.ResourceBundle;

public class JOSEController implements Initializable {
    private JoseSectionCoordinator sectionCoordinator;
    private JoseSectionCoordinator sectionCoordinator() {
        if (sectionCoordinator == null) sectionCoordinator = new JoseSectionCoordinator(
                () -> new JoseSectionCoordinator.View(joseContainer, jwtSection, jweSection,
                        jwkSection, jwaSection, inspectorSection), () -> statusReporter);
        return sectionCoordinator;
    }

    private JoseInitializationCoordinator initializationCoordinator;
    private JoseInitializationCoordinator initializationCoordinator() {
        if (initializationCoordinator == null) initializationCoordinator = new JoseInitializationCoordinator(
                () -> new JoseInitializationCoordinator.View(joseContainer, jwtAcceptNoneCheck,
                        jwtAlgoCombo, jwtAlgo2Combo, jweKeyAlgoCombo, jweContentAlgoCombo,
                        jweKeyFormatCombo, jweDecryptKeyFormatCombo, jwtSecretFormatCombo, jwtValidateSecretFormatCombo,
                        detachedSecretFormatCombo, nestedSecretFormatCombo, detachedAlgoCombo, jweSerializationCombo,
                        jwsSerializationCombo, detachedSerializationCombo, nestedSignAlgoCombo, nestedKeyAlgoCombo,
                        nestedContentAlgoCombo, jwkKeyTypeCombo, jwkUseCombo, jwksRotateAlgoCombo, jwtTemplateCombo,
                        jwePbes2IterField, jwtPayloadArea, jwkInputArea, jwkInputLabel, jwkCurveLabel,
                        jwkCurveCombo, pemToJwkBtn, jwkToPemBtn, jwkUseLabel, jwkKeyOpsLabel,
                        jwkInspectMetadataBtn, jwkKeyOpsField, jwtAllowedAlgorithmsLabel, jwtExpectedTypeLabel,
                        jwtExpectedContentTypeLabel, jwtExpectedNonceLabel, jwtAccessTokenLabel,
                        jwtAuthorizationCodeLabel, jwtExpectedJktLabel, jwtExpectedX5tLabel,
                        jwtUnderstoodCritLabel, jwtProtectedHeaderLabel, jwtRfc9068Check, jwtIgnoreCritCheck,
                        jwtTrustHeaderKeyCheck, jwtKeyArea, jwtKeyArea2, detachedSigningKeyArea,
                        nestedSigningKeyArea, jwtSecurityWarningLabel, detachedSecurityWarningLabel,
                        nestedSecurityWarningLabel, jweSecurityWarningLabel, detachedStatusLabel,
                        jwtValidateTokenArea, jwtValidateKeyArea, jwePublicKeyArea, jweInputArea, jwePrivateKeyArea),
                () -> statusReporter, jwkCoordinator(), jwtCoordinator());
        return initializationCoordinator;
    }
    private JoseJwkCoordinator jwkCoordinator;
    private final JoseInspectorCoordinator inspectorCoordinator = new JoseInspectorCoordinator();
    private JoseJwkCoordinator jwkCoordinator() {
        if (jwkCoordinator == null) jwkCoordinator = new JoseJwkCoordinator(
                () -> new JoseJwkCoordinator.View(jwkInputArea, jwkOutputArea, jwkKeyTypeCombo, jwkKeyIdField,
                        jwkUseCombo, jwkKeyOpsField, jwksSecretArea, jwksRotateAlgoCombo, jwkCurveCombo, jwkCurveLabel,
                        jwkSecretFormatCombo), () -> statusReporter, dialogService);
        return jwkCoordinator;
    }

    private JoseJweCoordinator jweCoordinator;
    private JoseJweCoordinator jweCoordinator() {
        if (jweCoordinator == null) jweCoordinator = new JoseJweCoordinator(
                () -> new JoseJweCoordinator.View(jweAadField, jweApuField, jweApvField, jweAuthTagArea, jweCiphertextArea, jweCompressCheck, jweContentAlgoCombo, jweCtyField, jweCustomHeaderArea, jweDecodedHeaderArea, jweDecodedPayloadArea, jweDecryptKeyFormatCombo, jweDecryptedKeyArea, jweEncryptedKeyArea, jweHeaderArea, jweIVArea, jweInputArea, jweKeyAlgoCombo, jweKeyFormatCombo, jweKidField, jweOutputArea, jwePayloadArea, jwePbes2IterField, jwePrivateKeyArea, jwePublicKeyArea, jweSerializationCombo, jweStatusLabel, jweTypField), () -> statusReporter);
        return jweCoordinator;
    }


    private JoseJwtCoordinator jwtCoordinator;
    private JoseJwtCoordinator jwtCoordinator() {
        if (jwtCoordinator == null) jwtCoordinator = new JoseJwtCoordinator(
                () -> new JoseJwtCoordinator.View(detachedAlgoCombo, detachedPayloadArea, detachedSecretFormatCombo, detachedSerializationCombo, detachedSigningKeyArea, detachedStatusLabel, detachedTokenArea, detachedUnencodedCheck, detachedVerificationKeyArea, jwsSerializationCombo, jwsUnencodedPayloadCheck, jwtAcceptNoneCheck, jwtAccessTokenField, jwtAlgo2Combo, jwtAlgoCombo, jwtAllowedAlgorithmsField, jwtAudField, jwtAuthorizationCodeField, jwtCheckExpiryCheck, jwtClockSkewField, jwtDecodedHeaderArea, jwtDecodedPayloadArea, jwtExpField, jwtExpectedAudField, jwtExpectedContentTypeField, jwtExpectedIssField, jwtExpectedJktField, jwtExpectedNonceField, jwtExpectedTypeField, jwtExpectedX5tField, jwtFindingsArea, jwtIgnoreCritCheck, jwtIssField, jwtKeyArea, jwtKeyArea2, jwtOidcStrictCheck, jwtOutputArea, jwtPayloadArea, jwtProtectedHeaderArea, jwtRfc9068Check, jwtSecretFormatCombo, jwtStatusLabel, jwtSubField, jwtTrustHeaderKeyCheck, jwtUnderstoodCritField, jwtValidateKeyArea, jwtValidateSecretFormatCombo, jwtValidateTokenArea, nestedCompressCheck, nestedContentAlgoCombo, nestedEncryptionKeyArea, nestedKeyAlgoCombo, nestedOutputArea, nestedPayloadArea, nestedPayloadOutputArea, nestedSecretFormatCombo, nestedSignAlgoCombo, nestedSigningKeyArea, nestedStatusLabel, jwtTrustAnchorsArea, jwtCertificateDateField, jwtTrustAnchorsLabel, jwtCertificateDateLabel, detachedProtectedHeaderSecretArea, detachedProtectedHeaderLabel, jwtScenarioCombo, jwtExplanationArea, jwtVerdictLabel), () -> statusReporter);
        return jwtCoordinator;
    }


    private final DialogService dialogService = new DialogService();

    private final ExpandedTextViewer expandedInspectorViewer = new ExpandedTextViewer();

    private String t(String key, Object... args) {
        return com.cryptocarver.service.I18nService.getInstance().text(key, args);
    }

    private String jwtTokenSecurityWarning(String token, String key, JoseKeyMaterial.SecretEncoding encoding) { return JoseCoordinatorSupport.jwtTokenSecurityWarning(token, key, encoding); }

    private static void addSecurityWarning(OperationResult.Builder result, String warning) { JoseCoordinatorSupport.addSecurityWarning(result, warning); }

    private String metadataWarning(String json, JoseJwkPolicy.Operation operation) { return JoseCoordinatorSupport.metadataWarning(json, operation); }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        if (joseFormActions != null) {
            // The list of algorithms has nothing to clear, and the inspector has its own button for it.
            joseFormActions.visibleProperty().bind(jwtSection.visibleProperty().or(jweSection.visibleProperty())
                    .or(jwkSection.visibleProperty()));
            joseFormActions.managedProperty().bind(joseFormActions.visibleProperty());
        }
        showOnlyWhatIsUsed();
        JoseInitializationCoordinator initializer = initializationCoordinator();
        initializer.bindModuleI18n();
        initializer.initializeAcceptNoneLabel();
        initializer.registerLocaleChangeListener();
        initializer.initializeJwtAlgorithms();
        initializer.initializeJweAlgorithms();
        initializer.initializeSecretFormats();
        initializer.initializePbes2Default();
        initializer.initializeDetachedAlgorithm();
        initializer.initializeSerializationCombos();
        initializer.initializeNestedAlgorithms();
        initializer.initializeJwkCombos();
        initializer.refreshCapabilityLabels();
        initializer.initializeJwksRotationAlgorithms();
        initializer.initializeCurveControls();
        initializer.initializeDetachedHeaderControls();
        initializer.installSecurityWarningListeners();
        initializer.refreshSecurityWarnings();
        initializer.initializeIngestionBindings();
        initializeJwaTableIfNeeded();
        initializer.initializeTemplates();
        jwtCoordinator().initializeScenarios();
        installJweAccordionHelpTracking();
        for (VBox section : new VBox[]{jwtSection, jweSection, jwkSection}) OperationPages.installWithTabs(section);
    }

    private java.util.function.Consumer<String> jweHelpActionTracker = action -> { };
    private ContextualHelpButtonBinder jweHelpBinder;

    JoseJweHelpContextAdapter createJweHelpContextAdapter(HelpContextSource source) {
        return new JoseJweHelpContextAdapter(source, jweKeyAlgoCombo, jweContentAlgoCombo,
                jweSerializationCombo, jweKeyFormatCombo, jweDecryptKeyFormatCombo,
                jweCompressCheck, jweAadField, jwePublicKeyArea, jwePrivateKeyArea, jwePayloadArea);
    }

    /** Binds each JWE control so help follows its focus; {@code opener} runs on Shift+F1 only. */
    void configureJweHelp(com.cryptocarver.model.help.HelpContextSource source,
                          java.util.function.Consumer<com.cryptocarver.model.help.HelpContext> opener,
                          java.util.function.Consumer<com.cryptocarver.model.help.HelpContext> onPublished) {
        if (jweSection == null || source == null || jweHelpBinder != null) return;
        jweHelpBinder = new ContextualHelpButtonBinder(source, opener, onPublished);
        bindJweHelp(jweKeyAlgoCombo, "encrypt", "key_algorithm");
        bindJweHelp(jweContentAlgoCombo, "encrypt", "content_encryption");
        bindJweHelp(jweCompressCheck, "encrypt", "compression");
        bindJweHelp(jweKeyFormatCombo, "encrypt", "secret_format");
        bindJweHelp(jwePbes2IterField, "encrypt", "pbes2_iterations");
        bindJweHelp(jwePublicKeyArea, "encrypt", "public_key");
        bindJweHelp(jwePubKeyShelfMenu, "use_public_key_shelf", "public_key");
        bindJweHelp(jwePayloadArea, "encrypt", "payload");
        bindJweHelp(jweSerializationCombo, "choose_serialization", "serialization");
        bindJweHelp(jweAadField, "choose_serialization", "aad");
        bindJweHelp(jweKidField, "select_recipients", "kid");
        bindJweHelp(jweTypField, "encrypt", "typ");
        bindJweHelp(jweCtyField, "encrypt", "cty");
        bindJweHelp(jweApuField, "select_recipients", "apu");
        bindJweHelp(jweApvField, "select_recipients", "apv");
        bindJweHelp(jweCustomHeaderArea, "encrypt", "custom_header");
        bindJweHelp(jwePublicKeyImportBtn, "import_public_key", "public_key");
        bindJweHelp(jweEncryptActionBtn, "encrypt", "");
        bindJweHelp(jweOutputArea, "copy_result", "output");
        bindJweHelp(jweInputArea, "decrypt", "input");
        bindJweHelp(jwePrivateKeyArea, "decrypt", "private_key");
        bindJweHelp(jwePrivKeyShelfMenu, "use_private_key_shelf", "private_key");
        bindJweHelp(jweDecryptKeyFormatCombo, "decrypt", "decrypt_key_format");
        bindJweHelp(jwePrivateKeyImportBtn, "import_private_key", "private_key");
        bindJweHelp(jweDecryptActionBtn, "decrypt", "");
        bindJweHelp(jweDecodedHeaderArea, "inspect_breakdown", "decoded_header");
        bindJweHelp(jweDecodedPayloadArea, "inspect_breakdown", "decoded_payload");
        bindJweHelp(jweHeaderArea, "inspect_breakdown", "breakdown_header");
        bindJweHelp(jweEncryptedKeyArea, "inspect_breakdown", "breakdown_encrypted_key");
        bindJweHelp(jweDecryptedKeyArea, "inspect_breakdown", "breakdown_decrypted_cek");
        bindJweHelp(jweIVArea, "inspect_breakdown", "breakdown_content_iv");
        bindJweHelp(jweCiphertextArea, "inspect_breakdown", "breakdown_ciphertext");
        bindJweHelp(jweAuthTagArea, "inspect_breakdown", "breakdown_content_tag");
    }

    private void bindJweHelp(javafx.scene.Node target, String action, String field) {
        if (target != null) jweHelpBinder.bind("op_jose_jwe", "op_jose_jwe", action, field, target);
    }

    void setJweHelpActionTracker(java.util.function.Consumer<String> tracker) {
        jweHelpActionTracker = tracker == null ? action -> { } : tracker;
    }

    /** The route is active while JWE is shown (Shift+F1); {@code enabled} adds focus-following. */
    void setJweContextHelp(boolean routeActive, boolean enabled) {
        if (jweHelpBinder == null) return;
        jweHelpBinder.setActiveRoute(routeActive ? "op_jose_jwe" : "");
        jweHelpBinder.setEnabled(enabled);
    }

    void refreshJweContextHelpLocalization() {
        if (jweHelpBinder != null) jweHelpBinder.refreshLocalization();
    }

    void closeJweHelpBindings() {
        if (jweHelpBinder != null) { jweHelpBinder.close(); jweHelpBinder = null; }
    }

    private void installJweAccordionHelpTracking() {
        if (jweSection == null) return;
        if (jweAccordion != null) jweAccordion.expandedPaneProperty().addListener((obs, previous, expanded) -> {
            if (expanded == jweEncryptPane) jweHelpActionTracker.accept("encrypt");
            else if (expanded == jweDecryptPane) jweHelpActionTracker.accept("decrypt");
        });
    }

    private static List<javafx.scene.Node> descendants(javafx.scene.Parent root) {
        List<javafx.scene.Node> nodes = new ArrayList<>();
        for (javafx.scene.Node child : root.getChildrenUnmodifiable()) {
            nodes.add(child);
            if (child instanceof javafx.scene.Parent nested) nodes.addAll(descendants(nested));
        }
        return nodes;
    }

    private void showOnlyWhatIsUsed() {
        ReportView.standFor(jwtExplanationArea, JoseJwtCoordinator::layers);
        ReportView.standFor(jwtFindingsArea, text -> text.lines()
                .<ReportText.Block>map(line -> new ReportText.Note(line, ReportText.Tone.PLAIN)).toList());
        shownWhile(jwtFindingsArea.textProperty().isNotEmpty(), jwtFindingsLabel);
        shownWhile(jwtExplanationArea.textProperty().isNotEmpty().or(jwtFindingsArea.textProperty().isNotEmpty()), jwtExplanationBox);
        shownWhile(jwkCurveCombo.disabledProperty().not(), jwkCurveLabel, jwkCurveCombo);
        shownWhile(jwkSecretFormatCombo.disabledProperty().not(), jwkSecretFormatLabel, jwkSecretFormatCombo);
        shownWhile(javafx.beans.binding.Bindings.createBooleanBinding(() -> String.valueOf(jweKeyAlgoCombo.getValue()).startsWith("PBES2"),
                jweKeyAlgoCombo.valueProperty()), jwePbes2IterLabel, jwePbes2IterField);
    }

    private static void shownWhile(javafx.beans.value.ObservableBooleanValue wanted, javafx.scene.Node... nodes) {
        for (javafx.scene.Node node : nodes) {
            node.visibleProperty().bind(wanted);
            node.managedProperty().bind(wanted);
        }
    }

    private void initializeJwaTableIfNeeded() {
        if (jwaTable != null && jwaTable.getItems().isEmpty()) initJwaTable();
    }


    @FXML
    public void handlePopulateJwtKeyShelf() {
        IngestionUIHelper.populateShelfMenu(jwtKeyShelfMenu, jwtKeyArea, null, null,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_PRIVATE_KEY,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);
    }

    @FXML
    public void handlePopulateJwtValidateKeyShelf() {
        IngestionUIHelper.populateShelfMenu(jwtValidateKeyShelfMenu, jwtValidateKeyArea, null, null,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_PUBLIC_KEY,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_CERTIFICATE,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);
    }

    @FXML
    public void handlePopulateJwePubKeyShelf() {
        IngestionUIHelper.populateShelfMenu(jwePubKeyShelfMenu, jwePublicKeyArea, null, null,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_PUBLIC_KEY,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_CERTIFICATE, com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX, com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);
    }

    @FXML
    public void handlePopulateJwePrivKeyShelf() {
        IngestionUIHelper.populateShelfMenu(jwePrivKeyShelfMenu, jwePrivateKeyArea, null, null,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.PEM_PRIVATE_KEY,
                com.cryptocarver.model.MaterialDetectionResult.MaterialType.HEX, com.cryptocarver.model.MaterialDetectionResult.MaterialType.TEXT_UNKNOWN);
    }

    public void showSection(String sectionName) { sectionCoordinator().showSection(sectionName); }

    @FXML
    public void handleReset() {
        ModuleResetPolicy.apply(joseContainer, ModuleResetPolicy.Action.RESET_DEFAULTS,
                this::clearModuleData, this::restoreSafeDefaults);
        updateStatus(t("module.jose.resetStatus"));
    }

    @FXML
    public void handleClear() {
        ModuleResetPolicy.apply(joseContainer, ModuleResetPolicy.Action.CLEAR,
                this::clearModuleData, null);
        updateStatus(t("module.jose.clearStatus"));
    }

    private void clearModuleData() {
        ModuleResetPolicy.clearTextInputs(joseContainer);
    }

    private void restoreSafeDefaults() {
        if (jwtAlgoCombo != null && !jwtAlgoCombo.getItems().isEmpty()) jwtAlgoCombo.getSelectionModel().selectFirst();
        if (jwsSerializationCombo != null) jwsSerializationCombo.setValue("Compact");
        if (detachedSerializationCombo != null) detachedSerializationCombo.setValue("Compact");
        if (jwsUnencodedPayloadCheck != null) jwsUnencodedPayloadCheck.setSelected(false);
        showSection("JWT (Signed)");
    }

    public void fillJwtPayload(String value) {
        if (jwtPayloadArea != null) jwtPayloadArea.setText(value == null ? "" : value);
        showSection("JWT (Signed)");
    }

@FXML
    private ComboBox<String> jwtAlgo2Combo;
@FXML private Label detachedStatusLabel;
@FXML
    private TextField jwtAudField;
@FXML
    private TextArea jwtKeyArea2;
@FXML
    private CheckBox jwsUnencodedPayloadCheck;
@FXML
    private TableView<SimpleAlgo> jwaTable;
@FXML
    private TextArea jwtDecodedPayloadArea;
@FXML
    private Button jwkToPemBtn;
@FXML
    private TableColumn<SimpleAlgo, String> jwaDescCol;
@FXML
    private VBox jweSection;
@FXML
    private TextArea jwePrivateKeyArea;
@FXML
    private TextArea jweIVArea;
@FXML
    private TextArea jwtKeyArea;
@FXML private MenuButton jwtKeyShelfMenu;
@FXML private MenuButton jwtValidateKeyShelfMenu;
@FXML private MenuButton jwePubKeyShelfMenu;
@FXML private MenuButton jwePrivKeyShelfMenu;
    @FXML private Button jwePublicKeyImportBtn, jwePrivateKeyImportBtn, jweEncryptActionBtn, jweDecryptActionBtn;
    @FXML private javafx.scene.control.Accordion jweAccordion;
    @FXML private TitledPane jweEncryptPane, jweDecryptPane;
@FXML
    private Label jwkInputLabel;
@FXML
    private ComboBox<String> nestedContentAlgoCombo;
@FXML
    private TextField jwtExpectedAudField;
@FXML
    private CheckBox jwtOidcStrictCheck;
@FXML
    private TextArea jweDecodedHeaderArea;
@FXML
    private VBox jwtSection;
@FXML
    private ComboBox<String> jwkKeyTypeCombo;
    @FXML private ComboBox<String> jwkCurveCombo;
    @FXML private ComboBox<String> jwkSecretFormatCombo;
    @FXML private Label jwkCurveLabel;
@FXML
    private TextArea jwtValidateKeyArea;
@FXML
    private CheckBox nestedCompressCheck;
@FXML
    private TableColumn<SimpleAlgo, String> jwaNameCol;
@FXML private CheckBox detachedUnencodedCheck;
    @FXML private TextArea detachedProtectedHeaderSecretArea;
    @FXML private Label detachedProtectedHeaderLabel;
@FXML
    private TextArea inspectorInputArea;
@FXML
    private TextArea jwtPayloadArea;
    @FXML private TextArea jwtProtectedHeaderArea;
    @FXML private Label jwtProtectedHeaderLabel;
@FXML
    private ComboBox<String> jwtTemplateCombo;
@FXML
    private TextField jwtExpectedIssField;
@FXML
    private TextArea jwkOutputArea;
@FXML
    private Label jweStatusLabel;
@FXML
    private TextField jwtClockSkewField;
@FXML
    private ComboBox<String> jwksRotateAlgoCombo;
@FXML
    private CheckBox jweCompressCheck;
@FXML
    private TextArea jweCiphertextArea;
@FXML
    private ComboBox<String> jweContentAlgoCombo;
@FXML
    private TextArea jweOutputArea;
@FXML
    private TextArea nestedOutputArea;
@FXML
    private ComboBox<String> nestedKeyAlgoCombo;
@FXML
    private TextArea jweAuthTagArea;
@FXML
    private TextArea nestedSigningKeyArea;
@FXML
    private TextArea jwePayloadArea;
@FXML
    private Label jwtStatusLabel;
@FXML
    private TextArea jwksSecretArea;
@FXML
    private TextArea jwtValidateTokenArea;
@FXML
    private TextField jwtIssField;
@FXML
    private TextField jwtExpField;
@FXML
    private TextArea jweInputArea;
@FXML
    private TextArea nestedPayloadArea;
@FXML
    private TextArea jwkInputArea;
@FXML
    private ComboBox<String> jwtAlgoCombo;
@FXML
    private Label nestedStatusLabel;
@FXML
    private TextArea jwtDecodedHeaderArea;
@FXML
    private TableColumn<SimpleAlgo, String> jwaTypeCol;
    @FXML
    private CheckBox jwtCheckExpiryCheck;
    @FXML private CheckBox jwtAcceptNoneCheck;
    @FXML private CheckBox jwtTrustHeaderKeyCheck;
    @FXML private TextArea jwtTrustAnchorsArea;
    @FXML private TextField jwtCertificateDateField;
    @FXML private Label jwtTrustAnchorsLabel;
    @FXML private Label jwtCertificateDateLabel;
    @FXML private Label jwtSecurityWarningLabel, detachedSecurityWarningLabel;
    @FXML private Label jweSecurityWarningLabel, nestedSecurityWarningLabel;
@FXML
    private TextField jwkKeyIdField;
    @FXML private ComboBox<String> jwkUseCombo;
    @FXML private TextField jwkKeyOpsField;
    @FXML private Label jwkUseLabel, jwkKeyOpsLabel;
    @FXML private Button jwkInspectMetadataBtn;
    @FXML private Button jwtDecodeButton;
@FXML
    private TextArea jwePublicKeyArea;
@FXML private TextArea detachedPayloadArea, detachedTokenArea, detachedSigningKeyArea, detachedVerificationKeyArea;
@FXML
    private VBox inspectorSection;
@FXML
    private TextArea jweDecodedPayloadArea;
@FXML
    private TextField jwtSubField;
@FXML
    private ComboBox<String> nestedSignAlgoCombo;
@FXML
    private ComboBox<String> jweKeyAlgoCombo;
@FXML private ComboBox<String> detachedAlgoCombo;
@FXML
    private ComboBox<String> jwsSerializationCombo;
@FXML
    private TextArea inspectorReportArea;
    @FXML
    private javafx.scene.layout.HBox joseFormActions;
@FXML
    private TextArea jweHeaderArea;
@FXML
    private VBox jwkSection;
@FXML
    private TextArea jweEncryptedKeyArea;
@FXML private ComboBox<String> detachedSerializationCombo;
@FXML
    private VBox jwaSection;
@FXML
    private Button pemToJwkBtn;
@FXML
    private TextArea jwtOutputArea;
@FXML
    private VBox joseContainer;
@FXML
    private TextArea jweDecryptedKeyArea;
@FXML
    private TextArea nestedPayloadOutputArea;
@FXML
    private TextArea nestedEncryptionKeyArea;
    @FXML
    private void handleLoadNestedEncryptionKey() {
        File file = chooseFile("Load Encryption Key");
        if (file != null) {
            try {
                nestedEncryptionKeyArea.setText(Files.readString(file.toPath()));
            } catch (Exception e) {
                showError("Error", t("module.jose.feedback.fileRead", e.getMessage()));
            }
        }
    }
    @FXML
    public void handlePemToJwk() { jwkCoordinator().handlePemToJwk(); }

    @FXML
    private void handleLoadJWKS() {
        javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
        fileChooser.setTitle(UiText.localize("Load JWKS File"));
        fileChooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter(UiText.localize("JSON Files"), "*.json"));
        java.io.File file = fileChooser.showOpenDialog(jwtPayloadArea.getScene().getWindow());
        if (file != null) {
            try {
                String content = java.nio.file.Files.readString(file.toPath());
                jwkCoordinator().loadedJWKS(content);

            } catch (Exception e) {
                showError("Load Error", t("module.jose.feedback.fileRead", e.getMessage()));
            }
        }
    }
    @FXML
    private void handleApplyJWTClaims() { jwtCoordinator().handleApplyJWTClaims(); }
    @FXML
    private void handleVerifyDetachedJWS() { jwtCoordinator().handleVerifyDetachedJWS(); }
    @FXML
    private void handleVerifyNestedJWT() { jwtCoordinator().handleVerifyNestedJWT(); }

    @FXML
    private void handleCopyInspectorOutput() {
        String report = getInspectorReportText();
        if (!report.isBlank()) {
            javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
            javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
            cc.putString(ReportText.readable(report));
            clipboard.setContent(cc);
            updateStatus(t("module.jose.feedback.copied"));
        } else {
            showValidation(t("module.jose.feedback.copyEmpty"), "inspectorInputArea");
        }
    }
    @FXML
    private void handleGenerateDetachedJWS() { jwtCoordinator().handleGenerateDetachedJWS(); }

    @FXML
    private void handleGenerateNestedJWT() { jwtCoordinator().handleGenerateNestedJWT(); }

    @FXML
    private void handleLoadNestedSigningKey() {
        File file = chooseFile("Load Signing Key");
        if (file != null) {
            try {
                nestedSigningKeyArea.setText(Files.readString(file.toPath()));
            } catch (Exception e) {
                showError("Error", t("module.jose.feedback.fileRead", e.getMessage()));
            }
        }
    }
    @FXML
    public void handleCalculateThumbprint() { jwkCoordinator().handleCalculateThumbprint(); }

    @FXML
    private void handleLoadJWEPrivateKey() {
        File file = chooseFile("Load Private Key");
        if (file != null) {
            try {
                jwePrivateKeyArea.setText(Files.readString(file.toPath()));
            } catch (Exception e) {
                showError("Error", t("module.jose.feedback.fileRead", e.getMessage()));
            }
        }
    }
    @FXML
    private void handleLoadJWEPublicKey() {
        File file = chooseFile("Load Public Key");
        if (file != null) {
            try {
                jwePublicKeyArea.setText(Files.readString(file.toPath()));
            } catch (Exception e) {
                showError("Error", t("module.jose.feedback.fileRead", e.getMessage()));
            }
        }
    }
    @FXML
    private void handleOpenExpandedInspectorReport() {
        String report = getInspectorReportText();
        if (report.isBlank()) {
            if (statusReporter != null) statusReporter.showMissing("Analyze a token before opening the expanded viewer.");
            return;
        }
        javafx.stage.Window owner = jwtPayloadArea == null || jwtPayloadArea.getScene() == null
                ? null : jwtPayloadArea.getScene().getWindow();
        expandedInspectorViewer.show(owner, "Expanded Result — Token Inspector", report);
    }
    @FXML
    private void handleClearInspector() {
        if (inspectorInputArea != null)
            inspectorInputArea.clear();
        if (inspectorReportArea != null)
            inspectorReportArea.clear();
    }
    @FXML
    private void handleGenerateSignedJWT() { jwtCoordinator().handleGenerateSignedJWT(); }

    @FXML
    private void handleNewJWKS() { jwkCoordinator().handleNewJWKS(); }
    @FXML
    private void handleValidateJWT() { jwtCoordinator().handleValidateJWT(); }

    @FXML
    private void handleLoadJwtScenario() { jwtCoordinator().handleLoadScenario(); }

    @FXML
    private void handleDecodeJWT() { jwtCoordinator().handleDecodeJWT(); }

    @FXML
    private void handleRotateKey() { jwkCoordinator().handleRotateKey(); }
    @FXML
    private void handleGenerateJWE() { jweCoordinator().handleGenerateJWE(); }

    @FXML
    private void handleDecryptJWE() { jweCoordinator().handleDecryptJWE(); }

    @FXML
    private void handleInspectToken() {
        if (inspectorInputArea != null && inspectorReportArea != null) {
            if (isBlank(inspectorInputArea)) {
                showValidation(t("module.jose.feedback.inputRequired"), "inspectorInputArea");
                return;
            }
            inspectToken(inspectorInputArea.getText(), inspectorReportArea);
            updateStatus(t("module.jose.feedback.inspected"));
        }
    }
    @FXML
    private void handleInspectJwkMetadata() { jwkCoordinator().handleInspectJwkMetadata(); }
    @FXML
    private void handleLoadJWTKey() {
        File file = chooseFile("Load Signing Key");
        if (file != null) {
            try {
                String content = Files.readString(file.toPath());
                jwtKeyArea.setText(content);
            } catch (Exception e) {
                showError("Load Error", t("module.jose.feedback.fileRead", e.getMessage()));
            }
        }
    }
    @FXML
    private void handleExportPublicJWKS() { jwkCoordinator().handleExportPublicJWKS(); }
    @FXML
    public void handleJwkToPem() { jwkCoordinator().handleJwkToPem(); }

    @FXML
    private void handleLoadJWTValidateKey() {
        File file = chooseFile("Load Verification Key");
        if (file != null) {
            try {
                String content = Files.readString(file.toPath());
                jwtValidateKeyArea.setText(content);
            } catch (Exception e) {
                showError("Load Error", t("module.jose.feedback.fileRead", e.getMessage()));
            }
        }
    }

    private java.io.File chooseFile(String title) {
        javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
        fileChooser.setTitle(title);
        javafx.stage.Window owner = null;
        if (jwtPayloadArea != null && jwtPayloadArea.getScene() != null) {
            owner = jwtPayloadArea.getScene().getWindow();
        }
        return fileChooser.showOpenDialog(owner);
    }

    /** Imports a PEM or JSON JWK into the JWK workspace. Invoked by the global File menu bridge. */
    public void importKeyFromFile() {
        File file = chooseFile("Import Key File");
        if (file == null) {
            return;
        }
        try {
            String content = Files.readString(file.toPath());
            boolean isJwk = content.contains("{") && content.contains("\"kty\"");
            boolean isPem = content.contains("BEGIN PRIVATE KEY") || content.contains("BEGIN PUBLIC KEY");
            if (!isJwk && !isPem) {
                showError("Import Error", t("module.jose.feedback.keyFormat"));
                return;
            }
            showSection("JWK (Keys)");
            jwkInputArea.setText(content);
            updateStatus(t(isJwk ? "module.jose.feedback.importedJwk" : "module.jose.feedback.importedPem"));
        } catch (Exception exception) {
            showError("Import Error", t("module.jose.feedback.fileRead", exception.getMessage()));
        }
    }

    private void showError(String title, String content) {
        if (statusReporter != null) {
            statusReporter.showError(title, content);
        }
    }

    private static String textOf(TextInputControl control) {
        return control == null ? null : control.getText();
    }

    private static Set<String> parseHeaderNames(String value) {
        if (value == null || value.isBlank()) return Set.of();
        return java.util.Arrays.stream(value.split(",")).map(String::trim).filter(name -> !name.isEmpty())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static JoseKeyMaterial.SecretEncoding secretEncoding(ComboBox<String> combo) {
        return JoseKeyMaterial.SecretEncoding.fromLabel(combo == null ? null : combo.getValue());
    }

    private static boolean isBlank(TextInputControl control) {
        return control == null || control.getText() == null || control.getText().isBlank();
    }

    private void showValidation(String detail, String fieldKey) {
        // What is wrong with the field already says what to do.
        InlineValidationSupport.show(statusReporter, t("preflight.title"), detail, detail, fieldKey, null);
    }

    private void showValidation(String detail, String fieldKey, String remedyKey) {
        InlineValidationSupport.show(statusReporter, t("preflight.title"), detail,
                t(remedyKey), fieldKey, null);
    }

    private void showInfo(String title, String content) {
        if (statusReporter != null) {
            statusReporter.showInfo(title, content);
        }
    }

    private void updateStatus(String msg) {
        if (statusReporter != null) {
            statusReporter.updateStatus(msg);
        }
    }

    public String getInspectorReportText() { return inspectorCoordinator.reportText(inspectorReportArea); }




    private static final Logger LOG = LoggerFactory.getLogger(JOSEController.class);

    private StatusReporter statusReporter;

    /** Required by FXMLLoader when this controller is used from an fx:include. */
    public JOSEController() {
    }

    public void generateDetachedJWS(String payload, String algorithm, String key, JoseKeyMaterial.SecretEncoding secretEncoding,
            String serializationType, boolean unencodedPayload, TextArea output) { jwtCoordinator().generateDetachedJWS(payload, algorithm, key, secretEncoding, serializationType, unencodedPayload, output); }

    public void verifyDetachedJWS(String detached, String payload, String algorithm, String key,
            JoseKeyMaterial.SecretEncoding secretEncoding, Label status) { jwtCoordinator().verifyDetachedJWS(detached, payload, algorithm, key, secretEncoding, status); }



    public JOSEController(StatusReporter statusReporter) {
        this.statusReporter = statusReporter;
    }

    /** Connects the child module to the application-wide result publisher. */
    public void setReporter(StatusReporter statusReporter) {
        this.statusReporter = statusReporter;
    }

    // --- JWT (Signed) ---
    public void generateSignedJWT(String payloadJson, java.util.List<SignerConfig> signers, String serializationType, boolean unencodedPayload, TextArea outputArea) { jwtCoordinator().generateSignedJWT(payloadJson, signers, serializationType, unencodedPayload, outputArea); }

    public void generateSignedJWT(String payloadJson, java.util.List<SignerConfig> signers, String serializationType,
            boolean unencodedPayload, String protectedHeaderJson, TextArea outputArea) { jwtCoordinator().generateSignedJWT(payloadJson, signers, serializationType, unencodedPayload, protectedHeaderJson, outputArea); }

    // --- Nested JWT (Sign then Encrypt) ---
    public void generateNestedJWT(String payloadJson, String signAlgoStr, String signKey,
            String keyAlgoStr, String contentAlgoStr, String encKeyPEM, boolean compress,
            JoseKeyMaterial.SecretEncoding secretEncoding, TextArea outputArea) { jwtCoordinator().generateNestedJWT(payloadJson, signAlgoStr, signKey, keyAlgoStr, contentAlgoStr, encKeyPEM, compress, secretEncoding, outputArea); }

    public void verifyNestedJWT(String nestedToken, String decryptionKeyPEM, String verificationKeyPEM,
            JoseKeyMaterial.SecretEncoding secretEncoding, TextArea payloadOut, Label statusLabel) { jwtCoordinator().verifyNestedJWT(nestedToken, decryptionKeyPEM, verificationKeyPEM, secretEncoding, payloadOut, statusLabel); }

    @FXML private ComboBox<String> jwtSecretFormatCombo;
    @FXML private TextArea jwtFindingsArea;
    @FXML private ComboBox<String> jwtScenarioCombo;
    @FXML private TextArea jwtExplanationArea;
    @FXML private VBox jwtExplanationBox;
    @FXML private Label jwtFindingsLabel;
    @FXML private Label jwkSecretFormatLabel;
    @FXML private Label jwePbes2IterLabel;
    @FXML private Label jwtVerdictLabel;
    @FXML private Label jwtAllowedAlgorithmsLabel;
    @FXML private TextField jwtAllowedAlgorithmsField;
    @FXML private Label jwtExpectedTypeLabel;
    @FXML private TextField jwtExpectedTypeField;
    @FXML private Label jwtExpectedContentTypeLabel;
    @FXML private TextField jwtExpectedContentTypeField;
    @FXML private Label jwtExpectedNonceLabel;
    @FXML private TextField jwtExpectedNonceField;
    @FXML private Label jwtAccessTokenLabel;
    @FXML private TextField jwtAccessTokenField;
    @FXML private Label jwtAuthorizationCodeLabel;
    @FXML private TextField jwtAuthorizationCodeField;
    @FXML private Label jwtExpectedJktLabel;
    @FXML private TextField jwtExpectedJktField;
    @FXML private Label jwtExpectedX5tLabel;
    @FXML private TextField jwtExpectedX5tField;
    @FXML private Label jwtUnderstoodCritLabel;
    @FXML private TextField jwtUnderstoodCritField;
    @FXML private CheckBox jwtRfc9068Check;
    @FXML private CheckBox jwtIgnoreCritCheck;
    @FXML private ComboBox<String> jwtValidateSecretFormatCombo;
    @FXML private ComboBox<String> detachedSecretFormatCombo;
    @FXML private ComboBox<String> nestedSecretFormatCombo;
    @FXML private ComboBox<String> jweKeyFormatCombo;
    @FXML private ComboBox<String> jweSerializationCombo;
    @FXML private TextField jweAadField;
    @FXML private TextField jwePbes2IterField;
    @FXML private TextField jweKidField;
    @FXML private TextField jweTypField;
    @FXML private TextField jweCtyField;
    @FXML private TextField jweApuField;
    @FXML private TextField jweApvField;
    @FXML private TextArea jweCustomHeaderArea;
    @FXML private ComboBox<String> jweDecryptKeyFormatCombo;

    // --- JWE (Encrypted) ---
    public void generateJWE(String payload, String keyAlgo, String contentAlgo, String keyMaterial, boolean compress,
            JweComposer.HeaderOptions headerOptions, JoseKeyMaterial.SecretEncoding secretEncoding,
            int pbes2Iterations, JweComposer.Serialization serialization, String aad, TextArea outputArea) { jweCoordinator().generateJWE(payload, keyAlgo, contentAlgo, keyMaterial, compress, headerOptions, secretEncoding, pbes2Iterations, serialization, aad, outputArea); }

    public void decryptJWE(String jweString, String privateKeyPEM, JoseKeyMaterial.SecretEncoding secretEncoding,
            TextArea headerOut, TextArea payloadOut,
            TextArea jweHeaderArea, TextArea jweEncryptedKeyArea, TextArea jweDecryptedKeyArea,
            TextArea jweIVArea, TextArea jweCiphertextArea, TextArea jweAuthTagArea,
            Label statusLabel) { jweCoordinator().decryptJWE(jweString, privateKeyPEM, secretEncoding, headerOut, payloadOut, jweHeaderArea, jweEncryptedKeyArea, jweDecryptedKeyArea, jweIVArea, jweCiphertextArea, jweAuthTagArea, statusLabel); }

    OperationResult buildJweDecryptionResult(String jweString, String payload, JWEObject jweObject) { return jweCoordinator().buildJweDecryptionResult(jweString, payload, jweObject); }

    OperationResult buildJweDecryptionResult(String jweString, String payload, JWEObject jweObject, String keyMaterial) { return jweCoordinator().buildJweDecryptionResult(jweString, payload, jweObject, keyMaterial); }

    static String cekNotDisplayedMessage() { return JoseJweCoordinator.cekNotDisplayedMessage(); }

    // --- Enterprise Features (level 4 & 5) ---

    // JWK generation and JWKS manipulation are owned by the lazy coordinator.
    public JWK generateNewJWK(String alg, String use) throws Exception { return jwkCoordinator().generateNewJWK(alg, use); }
    public String addToJWKSet(String currentJson, JWK newKey) throws Exception { return jwkCoordinator().addToJWKSet(currentJson, newKey); }
    public String exportPublicJWKS(String json) throws Exception { return jwkCoordinator().exportPublicJWKS(json); }

    // 2. Advanced Validation
    public void validateJWTAdvanced(String tokenString, String keyString,
            String expectedIss, String expectedAud, long clockSkewSec, boolean checkExpiry, boolean oidcStrict,
            JoseKeyMaterial.SecretEncoding secretEncoding, TextArea headerOut, TextArea payloadOut, Label statusLabel) { jwtCoordinator().validateJWTAdvanced(tokenString, keyString, expectedIss, expectedAud, clockSkewSec, checkExpiry, oidcStrict, secretEncoding, headerOut, payloadOut, statusLabel); }

    public void validateJWTAdvanced(String tokenString, String keyString,
            String expectedIss, String expectedAud, long clockSkewSec, boolean checkExpiry, boolean oidcStrict,
            boolean trustHeaderKey, JoseKeyMaterial.SecretEncoding secretEncoding,
            TextArea headerOut, TextArea payloadOut, Label statusLabel) { jwtCoordinator().validateJWTAdvanced(tokenString, keyString, expectedIss, expectedAud, clockSkewSec, checkExpiry, oidcStrict, trustHeaderKey, secretEncoding, headerOut, payloadOut, statusLabel); }

    public void validateJWTAdvanced(String tokenString, String keyString,
            String expectedIss, String expectedAud, long clockSkewSec, boolean checkExpiry, boolean oidcStrict,
            boolean trustHeaderKey, JwtValidator.Advanced advanced, JoseKeyMaterial.SecretEncoding secretEncoding,
            TextArea headerOut, TextArea payloadOut, Label statusLabel) { jwtCoordinator().validateJWTAdvanced(tokenString, keyString, expectedIss, expectedAud, clockSkewSec, checkExpiry, oidcStrict, trustHeaderKey, advanced, secretEncoding, headerOut, payloadOut, statusLabel); }

    // --- Token Inspector (New Layer 6) ---
    public void inspectToken(String token, TextArea report) {
        inspectorCoordinator.inspectToken(token, report);
    }

    // --- JWK Logic (Capa 5) ---
    public void convertPemToJwk(String pem, String keyType, String keyId, TextArea outputArea) {
        jwkCoordinator().convertPemToJwk(pem, keyType, keyId, outputArea);
    }

    public void convertPemToJwk(String pem, String keyType, String keyId, String use, String keyOps, TextArea outputArea) {
        jwkCoordinator().convertPemToJwk(pem, keyType, keyId, use, keyOps, outputArea);
    }

    static JWK asymmetricJwk(String keyMaterial, String keyType, String kid) throws Exception {
        return JoseJwkCoordinator.asymmetricJwk(keyMaterial, keyType, kid);
    }

    public void convertJwkToPem(String jwkJson, TextArea outputArea) {
        jwkCoordinator().convertJwkToPem(jwkJson, outputArea);
    }

    public void calculateThumbprint(String input, TextArea outputArea) {
        jwkCoordinator().calculateThumbprint(input, outputArea);
    }

    private void initJwaTable() {
        jwaNameCol.setCellValueFactory(cell -> new javafx.beans.property.SimpleStringProperty(cell.getValue().name()));
        jwaTypeCol.setCellValueFactory(cell -> new javafx.beans.property.SimpleStringProperty(UiText.localize(cell.getValue().type())));
        jwaDescCol.setCellValueFactory(cell -> new javafx.beans.property.SimpleStringProperty(UiText.localize(cell.getValue().description())));
        for (TableColumn<SimpleAlgo, String> column : List.of(jwaNameCol, jwaTypeCol, jwaDescCol)) {
            column.setCellFactory(ignored -> new WrappingCell<>());
        }
        jwaTable.setItems(javafx.collections.FXCollections.observableArrayList(
                new SimpleAlgo("HS256 / HS384 / HS512", "Signature", "HMAC using SHA-2"),
                new SimpleAlgo("RS256 / RS384 / RS512", "Signature", "RSASSA-PKCS1-v1_5 using SHA-2"),
                new SimpleAlgo("PS256 / PS384 / PS512", "Signature", "RSASSA-PSS using SHA-2 and MGF1"),
                new SimpleAlgo("ES256 / ES384 / ES512", "Signature", "ECDSA using P-256 / P-384 / P-521"),
                new SimpleAlgo("EdDSA", "Signature", "Ed25519 / Ed448 (RFC 8037)"),
                new SimpleAlgo("RSA-OAEP-256 / 384 / 512", "Key Management", "RSAES OAEP using SHA-2 and MGF1"),
                new SimpleAlgo("ECDH-ES", "Key Management", "ECDH-ES direct key agreement (Concat KDF)"),
                new SimpleAlgo("ECDH-ES+A128KW / A192KW / A256KW", "Key Management", "ECDH-ES with AES Key Wrap"),
                new SimpleAlgo("A128KW / A192KW / A256KW", "Key Management", "AES Key Wrap with a shared key"),
                new SimpleAlgo("A128GCMKW / A192GCMKW / A256GCMKW", "Key Management", "AES-GCM key wrap with a shared key"),
                new SimpleAlgo("PBES2-HS256+A128KW / …", "Key Management", "PBKDF2 password-based key wrap"),
                new SimpleAlgo("dir", "Key Management", "Direct use of a shared symmetric key as the CEK"),
                new SimpleAlgo("A128GCM / A192GCM / A256GCM", "Content Encryption", "AES GCM"),
                new SimpleAlgo("A128CBC-HS256 / A192CBC-HS384 / A256CBC-HS512", "Content Encryption",
                        "AES CBC with HMAC SHA-2 authentication")));
    }

    /** A cell that takes the lines its text needs instead of cutting it. */
    private static final class WrappingCell<R> extends javafx.scene.control.TableCell<R, String> {
        private final javafx.scene.control.Label text = new javafx.scene.control.Label();

        WrappingCell() {
            text.setWrapText(true);
            text.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            setPrefHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
        }

        @Override
        protected double computePrefHeight(double width) {
            double sides = snappedLeftInset() + snappedRightInset();
            double column = getTableColumn() == null ? width : getTableColumn().getWidth();
            return Math.max(super.computePrefHeight(width),
                    snappedTopInset() + snappedBottomInset() + text.prefHeight(Math.max(1, column - sides)));
        }

        @Override
        protected void updateItem(String value, boolean empty) {
            super.updateItem(value, empty);
            text.setText(empty ? null : value);
            setGraphic(empty ? null : text);
        }
    }

    private record SimpleAlgo(String name, String type, String description) {
    }
}
