package com.cryptocarver.ui;

import com.cryptocarver.crypto.FileText;
import com.cryptocarver.crypto.FileText.Form;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Lets a file be opened, or dropped, in the fields that take what usually comes in one. The catalogue says
 * in which form each operation reads its field, so a binary certificate goes in as the PEM it asks for.
 */
final class FileFields {
    private static final PseudoClass DROPPING = PseudoClass.getPseudoClass("dropping");
    private static final String KEY = "cryptocarver.fileField";
    /** A field with more text than this takes seconds to draw. */
    private static final long LARGEST_TEXT = 512 * 1024;
    private static final long LARGEST_DOCUMENT = 64L * 1024 * 1024;

    private static final Map<String, Form> CATALOGUE = new HashMap<>();
    /** These have a button of their own beside them, and only lacked being able to drop the file. */
    private static final Map<String, Form> WITH_BUTTON = new HashMap<>();
    /** Whole documents: the field says which file it is, and the operation reads the file as it is. */
    private static final List<String> DOCUMENTS = List.of("adesDocumentArea", "trustedListXmlArea", "trustedEntityListJsonArea");

    static {
        put(CATALOGUE, Form.MATERIAL, "certInputArea", "certIssueCsrArea", "certIssueCaCertArea", "certIssueCaKeyArea", "certCompareLeftArea",
                "certCompareRightArea", "valCertInput", "valIssuerInput", "chainInputArea", "chainCrlInputArea",
                "crlIssuerCertArea", "crlIssuerKeyArea", "crlExistingCrlArea",
                "cmsSignCertArea", "cmsSignKeyArea", "cmsEncryptCertArea", "cmsDecryptKeyArea",
                "keyComparePublicArea", "keyComparePrivateArea", "pkcs11CertificateArea",
                "rsaKexRecipientPemArea", "rsaKexPrivateKeyArea", "tr34SenderPrivateKeyArea", "tr34SenderCertArea",
                "tr34ReceiverCertArea", "tr34ReceiverPrivateKeyArea", "tr34ExpectedSenderCertArea",
                "envelopePrivateKeyArea", "jwtTrustAnchorsArea", "detachedSigningKeyArea", "detachedVerificationKeyArea", "jwkInputArea",
                "sign1PrivateKeyArea", "sign1PublicKeyArea", "verify1PublicKeyArea",
                "sdJwtIssuerKeyArea", "sdJwtHolderKeyArea", "sdJwtVerifyIssuerKeyArea", "sdJwtVerifyHolderKeyArea",
                "mdocIssuerKeyArea", "mdocSignerCertArea", "mdocDeviceKeyArea", "mdocVerifyIssuerKeyArea",
                "statusListKeyArea", "statusListVerifyKeyArea", "eidasCertArea", "trustedEntityListSignerCertArea",
                "trustedEntityListSearchCertArea", "trustedListCertArea", "scaIssuerKeyArea", "scaHolderKeyArea", "oid4vpKeyArea");
        put(CATALOGUE, Form.HEX, "asn1InputArea", "cborInputArea", "mdocVerifyInputArea", "verify1MessageArea",
                "verifyMac0MessageArea", "decrypt0MessageArea");
        put(CATALOGUE, Form.BASE64, "rsaKexWrappedDataArea", "tr34DistributedDataArea");
        put(CATALOGUE, Form.TEXT, "envelopeInputArea");
        put(CATALOGUE, Form.CMS_OR_EXACT_TEXT, "cmsInputArea");
        put(CATALOGUE, Form.EXACT_TEXT, "cmsVerifyDataArea");
        put(WITH_BUTTON, Form.MATERIAL, "publicKeyArea", "privateKeyArea", "signaturePrivateKeyArea", "signaturePublicKeyArea",
                "jwtKeyArea", "jwtValidateKeyArea", "jwePublicKeyArea", "jwePrivateKeyArea", "nestedSigningKeyArea", "nestedEncryptionKeyArea");
        put(WITH_BUTTON, Form.TEXT, "openPgpPublicKeyArea", "openPgpSecretKeyArea");
    }

    /** A document that the field names. It is the one of the field for as long as the field says so. */
    record Document(String name, byte[] bytes, String notice) { }

    private FileFields() { }

    private static void put(Map<String, Form> catalogue, Form form, String... ids) {
        for (String id : ids) {
            if (catalogue.put(id, form) != null) throw new IllegalStateException(id);
        }
    }

    static java.util.Set<String> catalogue() {
        java.util.Set<String> all = new java.util.TreeSet<>(CATALOGUE.keySet());
        all.addAll(WITH_BUTTON.keySet());
        all.addAll(DOCUMENTS);
        return all;
    }

    static void install(Parent module) {
        ModuleHelpInstaller.nodesById(module).forEach((id, found) -> {
            for (Node node : found) {
                if (!(node instanceof TextInputControl field) || field.getProperties().containsKey(KEY)) continue;
                if (DOCUMENTS.contains(id)) new Opener(field, null, true);
                else if (CATALOGUE.containsKey(id)) new Opener(field, CATALOGUE.get(id), true);
                else if (WITH_BUTTON.containsKey(id)) new Opener(field, WITH_BUTTON.get(id), false);
            }
        });
    }

    /** The bytes of the document that was opened in the field, or those of its text. */
    static byte[] bytesOf(TextInputControl field) {
        Document document = documentOf(field);
        return document == null ? field.getText().trim().getBytes(StandardCharsets.UTF_8) : document.bytes();
    }

    /** The document that was opened in the field, or null when what it holds was written there. */
    static Document documentOf(TextInputControl field) {
        return field != null && field.getProperties().get(KEY) instanceof Opener opener ? opener.document : null;
    }

    /** What else a page does with the file that is opened in a field, such as writing down its name. */
    static void whenOpened(TextInputControl field, Consumer<String> name) {
        field.getProperties().put(KEY + ".opened", name);
    }

    /** Opens {@code file} as the button and dropping it do. */
    static boolean open(TextInputControl field, File file) {
        return field.getProperties().get(KEY) instanceof Opener opener && opener.open(file);
    }

    private static final class Opener {
        private final TextInputControl field;
        /** Null for a whole document. */
        private final Form form;
        private final Label problem = new Label();
        private final Button button = new Button();
        private Document document;
        private String problemKey;
        private Object[] problemArguments;
        /** Held here because the service keeps only a weak reference. */
        private final Consumer<Locale> localeListener = locale -> {
            if (Platform.isFxApplicationThread()) render();
            else Platform.runLater(this::render);
        };

        private Opener(TextInputControl field, Form form, boolean withButton) {
            this.field = field;
            this.form = form;
            VBox column = ByteFields.columnOf(field);
            if (column == null) return;
            field.getProperties().put(KEY, this);
            problem.getStyleClass().addAll(ByteFields.INFO_STYLE_CLASS, "input-info-error");
            problem.setWrapText(true);
            problem.setMinWidth(0);
            problem.setPrefWidth(0);
            problem.setMaxWidth(Double.MAX_VALUE);
            problem.managedProperty().bind(problem.textProperty().isNotEmpty());
            problem.visibleProperty().bind(problem.managedProperty());
            if (withButton) column.getChildren().add(row());
            column.getChildren().add(problem);
            field.textProperty().addListener(observable -> textChanged());
            acceptDrops();
            if (form == null) PageUndo.remember(field, () -> document, this::use);
            I18nService.getInstance().addLocaleChangeListener(localeListener);
            render();
        }

        /** The button goes at the end of the line that says what the field holds, when there is one. */
        private HBox row() {
            button.getStyleClass().addAll("quiet-button", "open-file-button");
            button.setMinWidth(Region.USE_PREF_SIZE);
            // Not bound: the translation of the page goes through the same property.
            InvalidationListener named = observable -> button.setAccessibleText(
                    field.getAccessibleText() == null || field.getAccessibleText().isBlank() ? button.getText()
                            : button.getText() + " " + field.getAccessibleText());
            button.textProperty().addListener(named);
            field.accessibleTextProperty().addListener(named);
            button.setOnAction(event -> {
                if (document != null) putAway();
                else choose();
            });
            button.disableProperty().bind(Bindings.createBooleanBinding(() -> !field.isEditable() && document == null,
                    field.editableProperty(), field.textProperty()));
            HBox row = new HBox(8);
            row.setAlignment(Pos.CENTER_LEFT);
            Label info = ByteFields.infoOf(field);
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            if (info != null) {
                ((VBox) info.getParent()).getChildren().remove(info);
                HBox.setHgrow(info, Priority.ALWAYS);
                gap.managedProperty().bind(info.managedProperty().not());
                row.getChildren().add(info);
            }
            row.getChildren().addAll(gap, button);
            return row;
        }

        private void acceptDrops() {
            field.addEventFilter(DragEvent.DRAG_OVER, event -> {
                if (!event.getDragboard().hasFiles() || !takesFile()) return;
                event.acceptTransferModes(TransferMode.COPY);
                field.pseudoClassStateChanged(DROPPING, true);
                event.consume();
            });
            field.addEventHandler(DragEvent.DRAG_EXITED, event -> field.pseudoClassStateChanged(DROPPING, false));
            field.addEventFilter(DragEvent.DRAG_DROPPED, event -> {
                field.pseudoClassStateChanged(DROPPING, false);
                if (!event.getDragboard().hasFiles() || !takesFile()) return;
                event.setDropCompleted(open(event.getDragboard().getFiles().get(0)));
                event.consume();
            });
        }

        private boolean takesFile() { return (field.isEditable() || document != null) && !field.isDisabled(); }

        private void choose() {
            FileChooser chooser = new FileChooser();
            chooser.setTitle(text("file.open.title"));
            // Keys are often called anything, or have no extension.
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(text("file.open.all"), "*"));
            if (form == Form.MATERIAL) chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(text("file.open.material"),
                    "*.pem", "*.crt", "*.cer", "*.der", "*.key", "*.pub", "*.csr", "*.p10", "*.crl", "*.p8", "*.pk8", "*.jwk", "*.json"));
            File selected = chooser.showOpenDialog(field.getScene() == null ? null : field.getScene().getWindow());
            if (selected != null) open(selected);
        }

        private boolean open(File file) {
            say(null);
            try {
                if (!file.isFile()) throw new IOException(file.getName());
                long most = form == null ? LARGEST_DOCUMENT : LARGEST_TEXT;
                if (file.length() > most) {
                    say("file.problem.large", file.getName(), size(most));
                    return false;
                }
                byte[] bytes = Files.readAllBytes(file.toPath());
                if (bytes.length == 0) {
                    say("file.problem.empty", file.getName());
                    return false;
                }
                if (form == null) use(new Document(file.getName(), bytes, text("file.held", file.getName(), size(bytes.length))));
                else if (!write(FileText.of(bytes, form), bytes, file.getName())) return false;
                if (field.getProperties().get(KEY + ".opened") instanceof Consumer<?> told) tell(told, file.getName());
                return true;
            } catch (FileText.Unsuitable another) {
                say("file.problem." + another.problem().name().toLowerCase(Locale.ROOT), file.getName());
            } catch (IOException unreadable) {
                say("file.problem.unreadable", file.getName());
            }
            return false;
        }

        @SuppressWarnings("unchecked")
        private static void tell(Consumer<?> told, String name) { ((Consumer<String>) told).accept(name); }

        /** As if it was written by hand, so the field can undo it. */
        private boolean write(String text, byte[] bytes, String name) {
            String before = field.getText() == null ? "" : field.getText();
            field.replaceText(0, before.length(), text);
            // What is signed or checked are the bytes of the file, and the field can leave some out.
            boolean exact = form == Form.EXACT_TEXT || form == Form.CMS_OR_EXACT_TEXT && !text.startsWith("-----BEGIN PKCS7-----");
            if (!exact || Arrays.equals(bytes, field.getText().getBytes(StandardCharsets.UTF_8))) return true;
            field.replaceText(0, field.getLength(), before);
            say("file.problem.not_exact", name);
            return false;
        }

        private void use(Document opened) {
            document = null;
            if (opened != null) field.setText(opened.notice());
            document = opened;
            field.setEditable(opened == null);
            render();
        }

        private void putAway() {
            field.clear();
            field.requestFocus();
        }

        private void textChanged() {
            say(null);
            // Cleared, or with the example: the file is no longer what there is.
            if (document != null && !document.notice().equals(field.getText())) use(null);
        }

        private void say(String key, Object... arguments) {
            problemKey = key;
            problemArguments = arguments;
            problem.setText(key == null ? "" : text(key, arguments));
        }

        private void render() {
            button.setText(text(document == null ? "file.open" : "file.putAway"));
            button.setTooltip(document == null ? new Tooltip(text("file.open.tooltip")) : null);
            problem.setText(problemKey == null ? "" : text(problemKey, problemArguments));
        }

        private static String size(long bytes) {
            return bytes < 1024 * 1024 ? text("file.size.kb", Math.max(1, Math.round(bytes / 1024.0))) : text("file.size.mb", Math.round(bytes / 1024.0 / 1024.0));
        }

        private static String text(String key, Object... arguments) { return I18nService.getInstance().text(key, arguments); }
    }
}
