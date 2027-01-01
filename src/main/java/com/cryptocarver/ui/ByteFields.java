package com.cryptocarver.ui;

import com.cryptocarver.model.MaterialDetectionResult;
import com.cryptocarver.model.MaterialDetectionResult.MaterialType;
import com.cryptocarver.service.CryptoMaterialDetector;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import com.cryptocarver.ui.component.ByteReading;
import com.cryptocarver.ui.component.ByteReading.Separators;
import com.cryptocarver.ui.component.ByteReading.State;
import javafx.application.Platform;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Puts one line under every field that takes bytes or key material: the format it was read as and
 * its size, or what is wrong with it, before the operation is run.
 *
 * <p>The catalogue says how each operation reads its field, so the line never promises something
 * the button then refuses. Fields whose accepted sizes depend on another choice list no sizes.</p>
 */
final class ByteFields {
    static final String INFO_STYLE_CLASS = "input-info";
    private static final String ERROR_STYLE_CLASS = "input-info-error";
    private static final String FIELD_ERROR_STYLE_CLASS = "input-field-error";
    private static final String COLUMN_STYLE_CLASS = "input-with-info";
    private static final String INFO_KEY = "cryptocarver.byteInfo";

    private static final Map<String, Function<String, ByteReading>> CATALOGUE = new LinkedHashMap<>();
    /** Fields read in the format that a selector on the same screen says. */
    private static final Map<String, String> BY_SELECTOR = Map.of(
            "asn1InputArea", "asn1InputFormatCombo");
    /** Fields that take a key in any form or a shared secret, and what says how the secret is written. */
    private static final Map<String, String> SECRET_FORMAT = Map.of(
            "jwtKeyArea", "jwtSecretFormatCombo", "jwtKeyArea2", "jwtSecretFormatCombo",
            "jwtValidateKeyArea", "jwtValidateSecretFormatCombo",
            "detachedSigningKeyArea", "detachedSecretFormatCombo", "detachedVerificationKeyArea", "detachedSecretFormatCombo",
            "nestedSigningKeyArea", "nestedSecretFormatCombo", "jwkInputArea", "jwkSecretFormatCombo",
            "jwePublicKeyArea", "jweKeyFormatCombo", "jwePrivateKeyArea", "jweDecryptKeyFormatCombo");

    static {
        // Payments
        hex(Separators.SPACES, lengths(8), "cvkAField", "cvkBField");
        hex(Separators.SPACES, lengths(8, 16), "pinBlockField");
        hex(Separators.SPACES, lengths(), "encPinBlockKeyField", "encPinBlockFieldDecode",
                "encPinBlockKeyFieldDecode", "ibm3624PvkField", "genOffsetPvkField", "genPvvPvkField",
                "derivePvvPvkField", "dukptBdkField");
        hex(Separators.SPACES, lengths(10, 12), "dukptKsnField");
        hex(Separators.SPACES, lengths(16), "dukptAesPinBlockField");

        // EMV
        hex(Separators.SPACES, lengths(), "emvTlvInputArea", "emvDolTemplateField", "arqcTerminalDataField",
                "iccDataField", "propAuthDataField", "smDataField", "dsIdField", "capIpbField", "capIadField",
                "odaCaModulusArea", "odaCaExponentField", "odaIssuerCertificateArea", "odaIssuerRemainderField",
                "odaIssuerExponentField", "odaIccCertificateArea", "odaIccRemainderField", "odaIccExponentField",
                "odaStaticDataArea", "odaSsadArea", "odaSdadArea", "odaTerminalDataField", "odaTransactionDataArea");
        hex(Separators.SPACES, lengths(16, 24), "imkField", "skARQCField", "skARPCField");
        hex(Separators.SPACES, lengths(16), "smMkSmiField", "smMkSmcField", "smUdkSmiField", "smUdkSmcField",
                "smSkMacField", "smSkEncField", "smUdkAField", "hceUdkField", "hceMsdLukField", "hceQvsdcLukField",
                "dnMkField");
        hex(Separators.SPACES, lengths(8), "arqcField", "smAcField", "hceDeviceTypeField", "dsOperatorIdField",
                "dsInputField", "dsSummary1Field", "capAcField");
        hex(Separators.SPACES, lengths(6), "hceAmountField", "hceOtherAmountField");
        hex(Separators.SPACES, lengths(5), "tvrField", "smHeaderField", "hceTvrField");
        hex(Separators.SPACES, lengths(4), "unField", "csuField", "hceUnField", "hceCvrField", "dsDsUnField",
                "dsUnField", "dnUnField");
        hex(Separators.SPACES, lengths(3), "hceDateField");
        hex(Separators.SPACES, lengths(2), "emvAtcField", "atcARQCField", "arcField", "smAtcField", "hceMsdAtcField",
                "hceCountryField", "hceCurrencyField", "hceAipField", "hceQvsdcAtcField", "dnAtcField", "capAtcField");
        hex(Separators.SPACES, lengths(1), "hceTypeField", "dsRcpField", "dsGacField", "capIafField",
                "capPanSnField", "capCidField", "odaCidField");

        // Symmetric and file encryption, authentication
        hex(Separators.SPACES_COLONS_DASHES, lengths(16, 24, 32), "fpeKeyField");
        hex(Separators.SPACES_COLONS_DASHES, lengths(), "fpeTweakField", "fileCipherKeyField", "fileCipherNonceField",
                "fileCipherAadField", "authMacNonceField", "pqcVerifySignatureField");
        hex(Separators.NONE, lengths(), "batchKeyField", "batchIvNonceField", "batchAadField");

        // Keys
        hex(Separators.SPACES_COLONS_DASHES, lengths(), "keyInputField", "keyToSplitField", "component1Field",
                "component2Field", "component3Field", "component4Field", "component5Field", "keyWrapDataField",
                "keyLabImportBytesField", "rsaKexKeyToWrapField", "tr34KeyToDistributeField", "tr34BindingNonceField",
                "tr34ChallengeNonceField", "pkcs11DataArea", "pkcs11SignatureArea", "pkcs11CmsDataArea",
                "pkcs11UnwrapDataArea");
        hex(Separators.SPACES_COLONS_DASHES, lengths(16, 24, 32), "keyWrapKekField");
        hex(Separators.SPACES, lengths(), "tr31KbpkExportField", "tr31KeyToWrapField", "tr31KbpkImportField",
                "keyBlockLmkField", "atallaMfkField", "atallaKeyField", "thalesClearKeyField");
        hex(Separators.SPACES, lengths(16, 24), "thalesLmkField");
        hex(Separators.DUMP, lengths(8, 16, 24), "icsfExportKeyField", "icsfExportKekField", "icsfImportKekField",
                "icsfResolveKekField", "icsfResolveExpectedKeyField");
        hex(Separators.DUMP, lengths(8, 16), "icsfExportCvField", "icsfImportCvField");
        hex(Separators.DUMP, lengths(8), "icsfExportRnField");
        hex(Separators.DUMP, lengths(), "icsfImportInputField", "icsfResolveInputField", "icsfResolveExpectedKcvField");

        // COSE and Wallet
        hex(Separators.SPACES, lengths(), "verify1MessageArea", "mac0KeyField", "verifyMac0KeyField",
                "verifyMac0MessageArea", "encrypt0KeyField", "decrypt0KeyField", "decrypt0MessageArea");
        hex(Separators.ANYTHING, lengths(), "cborInputArea", "mdocVerifyInputArea");
        for (String id : List.of("sign1PayloadArea", "mac0PayloadArea", "encrypt0PayloadArea", "pqcSignInputArea")) {
            CATALOGUE.put(id, ByteReading::text);
        }

        // Keys and certificates: any of their usual forms
        for (String id : List.of("publicKeyArea", "privateKeyArea",
                "certIssueCsrArea", "certIssueCaCertArea", "certIssueCaKeyArea", "certCompareLeftArea",
                "certCompareRightArea", "valCertInput", "valIssuerInput", "chainInputArea", "chainCrlInputArea",
                "crlIssuerCertArea", "crlIssuerKeyArea", "crlExistingCrlArea", "cmsSignCertArea", "cmsSignKeyArea",
                "cmsEncryptCertArea", "cmsDecryptKeyArea",
                "sign1PrivateKeyArea", "sign1PublicKeyArea", "verify1PublicKeyArea",
                "envelopePrivateKeyArea", "keyMaterialInputArea", "keyComparePublicArea", "keyComparePrivateArea",
                "rsaKexRecipientPemArea", "rsaKexPrivateKeyArea", "tr34SenderPrivateKeyArea", "tr34SenderCertArea",
                "tr34ReceiverCertArea", "tr34ReceiverPrivateKeyArea", "tr34ExpectedSenderCertArea",
                "jwtKeyArea", "jwtKeyArea2", "jwtValidateKeyArea", "jwtTrustAnchorsArea", "detachedSigningKeyArea",
                "detachedVerificationKeyArea", "jwkInputArea", "jwePublicKeyArea", "jwePrivateKeyArea",
                "nestedSigningKeyArea", "nestedEncryptionKeyArea",
                "openPgpPublicKeyArea", "openPgpSecretKeyArea",
                "sdJwtIssuerKeyArea", "sdJwtHolderKeyArea", "sdJwtVerifyIssuerKeyArea", "sdJwtVerifyHolderKeyArea",
                "mdocIssuerKeyArea", "mdocSignerCertArea", "mdocDeviceKeyArea", "mdocVerifyIssuerKeyArea",
                "statusListKeyArea", "statusListVerifyKeyArea", "eidasCertArea", "trustedEntityListSignerCertArea",
                "trustedEntityListSearchCertArea", "trustedListCertArea", "scaIssuerKeyArea", "scaHolderKeyArea",
                "oid4vpKeyArea")) {
            CATALOGUE.put(id, ByteFields::material);
        }
    }

    private ByteFields() { }

    static java.util.Set<String> catalogue() {
        return java.util.Collections.unmodifiableSet(CATALOGUE.keySet());
    }

    /** Adds the line to every catalogued field of a module that has just been loaded. */
    static void install(Parent module) {
        Map<String, List<Node>> nodes = ModuleHelpInstaller.nodesById(module);
        nodes.forEach((id, found) -> {
            for (Node node : found) {
                if (!(node instanceof TextInputControl field)) continue;
                if (SECRET_FORMAT.containsKey(id) && nodes.containsKey(SECRET_FORMAT.get(id))
                        && nodes.get(SECRET_FORMAT.get(id)).get(0) instanceof ComboBox<?> format) {
                    attach(field, text -> secretOrKey(text, format.isDisabled() ? null : format.getValue()),
                            format.valueProperty(), format.disabledProperty());
                }
                Function<String, ByteReading> reading = CATALOGUE.get(id);
                if (reading != null) attach(field, reading);
                String selector = BY_SELECTOR.get(id);
                if (selector != null && nodes.containsKey(selector)
                        && nodes.get(selector).get(0) instanceof ComboBox<?> format) {
                    attach(field, text -> ByteReading.of(text, String.valueOf(format.getValue())), format.valueProperty());
                }
            }
        });
    }

    /** Adds the line to a field that is read in the format chosen in the toolbar. */
    static void follow(TextInputControl field, ComboBox<String> format) {
        if (field == null || format == null) return;
        attach(field, text -> ByteReading.of(text, GenericController.normalizeFormatName(format.getValue())),
                format.valueProperty());
    }

    /** The line of {@code field}, or null when it has none. */
    static Label infoOf(TextInputControl field) {
        return field.getProperties().get(INFO_KEY) instanceof Info info ? info.label : null;
    }

    /** What the line of {@code field} would say of {@code text}, or null when the field takes anything. */
    static ByteReading readingOf(TextInputControl field, String text) {
        return field.getProperties().get(INFO_KEY) instanceof Info info ? info.reading.apply(text) : null;
    }

    private static void attach(TextInputControl field, Function<String, ByteReading> reading, Observable... others) {
        if (field.getProperties().containsKey(INFO_KEY)) return;
        Label label = new Label();
        label.getStyleClass().add(INFO_STYLE_CLASS);
        label.setWrapText(true);
        // The field sets the width of its column, never this line.
        label.setMinWidth(0);
        label.setPrefWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        label.managedProperty().bind(Bindings.and(field.visibleProperty(), label.textProperty().isNotEmpty()));
        label.visibleProperty().bind(label.managedProperty());
        label.managedProperty().addListener(observable -> growTabPanes(label));
        if (!placeUnder(field, label)) return;
        Info info = new Info(field, label, reading);
        field.getProperties().put(INFO_KEY, info);
        WrappedValue.install(field);
        field.textProperty().addListener(observable -> info.refresh());
        field.focusedProperty().addListener(observable -> info.refresh());
        field.editableProperty().addListener(observable -> info.refresh());
        for (Observable other : others) other.addListener(observable -> info.refresh());
        I18nService.getInstance().addLocaleChangeListener(info.localeListener);
        info.refresh();
    }

    /** A tab's content does not tell its tab pane that it has grown, so the pane would keep its old height. */
    private static void growTabPanes(Label label) {
        // Read the value, or the binding stays invalid and says nothing the next time.
        label.isManaged();
        for (Node up = label.getParent(); up != null; up = up.getParent()) {
            if (up instanceof TabPane pane) pane.requestLayout();
        }
    }

    private static boolean placeUnder(TextInputControl field, Label label) {
        VBox column = columnOf(field);
        if (column == null) return false;
        column.getChildren().add(label);
        return true;
    }

    /** The field gets a column of its own, so what goes under it stays closer to it than to the next field. */
    static VBox columnOf(TextInputControl field) {
        if (!(field.getParent() instanceof Pane parent)) return null;
        if (parent instanceof VBox already && already.getStyleClass().contains(COLUMN_STYLE_CLASS)) return already;
        int index = parent.getChildren().indexOf(field);
        VBox column = new VBox(2);
        column.getStyleClass().add(COLUMN_STYLE_CLASS);
        column.visibleProperty().bind(field.visibleProperty());
        column.managedProperty().bind(field.managedProperty());
        column.setMinWidth(field.getMinWidth());
        column.setMaxWidth(field.getMaxWidth());
        moveConstraints(parent, field, column);
        parent.getChildren().set(index, column);
        // The button beside the field stays level with it, not with the field and its line.
        if (parent instanceof HBox row && row.getAlignment() == Pos.CENTER_LEFT
                && row.getChildren().stream().noneMatch(Label.class::isInstance)) row.setAlignment(Pos.TOP_LEFT);
        // An area grows with its column; a one-line field keeps its height.
        if (field instanceof TextArea) VBox.setVgrow(field, Priority.ALWAYS);
        column.getChildren().add(field);
        return column;
    }

    private static void moveConstraints(Pane parent, Node field, Node column) {
        if (parent instanceof GridPane) {
            GridPane.setConstraints(column, value(GridPane.getColumnIndex(field), 0), value(GridPane.getRowIndex(field), 0),
                    value(GridPane.getColumnSpan(field), 1), value(GridPane.getRowSpan(field), 1),
                    GridPane.getHalignment(field), GridPane.getValignment(field),
                    GridPane.getHgrow(field), GridPane.getVgrow(field), GridPane.getMargin(field));
            GridPane.clearConstraints(field);
        } else if (parent instanceof HBox) {
            HBox.setHgrow(column, HBox.getHgrow(field));
            HBox.setMargin(column, HBox.getMargin(field));
            HBox.clearConstraints(field);
        } else if (parent instanceof VBox) {
            VBox.setVgrow(column, VBox.getVgrow(field));
            VBox.setMargin(column, VBox.getMargin(field));
            VBox.clearConstraints(field);
        } else if (parent instanceof StackPane) {
            StackPane.setAlignment(column, StackPane.getAlignment(field));
            StackPane.setMargin(column, StackPane.getMargin(field));
            StackPane.clearConstraints(field);
        }
    }

    private static int value(Integer constraint, int absent) {
        return constraint == null ? absent : constraint;
    }

    /** What a key or certificate field holds. An unknown text is not an error: some of them take a secret. */
    static ByteReading material(String text) {
        if (text == null || text.isBlank()) return new ByteReading(State.EMPTY, 0, "");
        String value = text.strip();
        if (value.startsWith("-----BEGIN ") && !value.contains("-----END ")) {
            return new ByteReading(State.UNFINISHED, 0, I18nService.getInstance().text("bytes.info.pemUnfinished"));
        }
        MaterialDetectionResult found = CryptoMaterialDetector.detect(value);
        if (found.getType() == MaterialType.TEXT_UNKNOWN) return ByteReading.text(value);
        return new ByteReading(State.READY, 0, found.describe(UiText.localize(found.getStatusLabelText())));
    }

    /** A key says what it is by itself; anything else is a secret, written in the format that was chosen. */
    static ByteReading secretOrKey(String text, Object format) {
        ByteReading found = material(text);
        if (format == null || found.state() != State.READY) return found;
        String value = text.strip();
        MaterialType type = CryptoMaterialDetector.detect(value).getType();
        boolean unnamed = type == MaterialType.HEX || type == MaterialType.TEXT_UNKNOWN || type == MaterialType.BASE64 && !isDer(value);
        return unnamed ? ByteReading.of(value, format.toString()) : found;
    }

    /** A key without the lines of the PEM: one structure from the first byte to the last. */
    private static boolean isDer(String base64) {
        try {
            return org.bouncycastle.asn1.ASN1Primitive.fromByteArray(java.util.Base64.getMimeDecoder().decode(base64))
                    instanceof org.bouncycastle.asn1.ASN1Sequence;
        } catch (java.io.IOException | IllegalArgumentException notOne) {
            return false;
        }
    }

    private static int[] lengths(int... bytes) {
        return bytes;
    }

    private static void hex(Separators separators, int[] lengths, String... ids) {
        for (String id : ids) {
            if (CATALOGUE.put(id, text -> ByteReading.hex(text, separators, lengths)) != null) {
                throw new IllegalStateException("Field listed twice: " + id);
            }
        }
    }

    private static final class Info {
        private final TextInputControl field;
        private final Label label;
        private final Function<String, ByteReading> reading;
        /** Held here because the service keeps only a weak reference. */
        private final Consumer<Locale> localeListener = locale -> onFxThread(this::refresh);

        private Info(TextInputControl field, Label label, Function<String, ByteReading> reading) {
            this.field = field;
            this.label = label;
            this.reading = reading;
        }

        private void refresh() {
            // A field that a loaded file or a hardware key has locked shows a notice, not data.
            ByteReading now = field.isEditable() ? reading.apply(field.getText()) : reading.apply("");
            boolean typing = now.state() == State.UNFINISHED && field.isFocused();
            boolean error = now.state() == State.WRONG || now.state() == State.UNFINISHED && !typing;
            label.setText(now.message());
            toggle(label, ERROR_STYLE_CLASS, error);
            toggle(field, FIELD_ERROR_STYLE_CLASS, error);
        }

        private static void toggle(Node node, String styleClass, boolean on) {
            if (!on) node.getStyleClass().removeAll(List.of(styleClass));
            else if (!node.getStyleClass().contains(styleClass)) node.getStyleClass().add(styleClass);
        }

        private static void onFxThread(Runnable update) {
            if (Platform.isFxApplicationThread()) {
                update.run();
                return;
            }
            try {
                Platform.runLater(update);
            } catch (IllegalStateException noToolkit) {
                // Nothing is on screen; the next change of the field writes it in the new language.
            }
        }
    }
}
