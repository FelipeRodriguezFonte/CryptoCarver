package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.asn1.ASN1Parser;
import com.cryptocarver.asn1.ASN1TreeNode;
import com.cryptocarver.util.DataConverter;
import com.cryptocarver.asn1.DerValidator;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

public class ASN1Controller {
    /** Held so the binding's locale listener stays registered: I18nService keeps only a weak reference. */
    private ModuleI18n.Binding moduleI18n;
    /** Held for the same reason: the tree and the element on the right are written here, not in the view. */
    private final Consumer<Locale> localeListener = locale -> {
        if (Platform.isFxApplicationThread()) localize();
        else Platform.runLater(this::localize);
    };

    /** The rows that fit in the tree of a small window, and what the page needs around it in a larger one. */
    private static final double SMALLEST_TREE = 300;
    private static final double AROUND_THE_TREE = 330;
    private static final double ROW = 28;
    private static final double ROOM_FOR_NUMBERS = 520;
    /** A cell shows one line: the whole value is at the right. */
    private static final int LONGEST_CELL = 160;

    private static final Logger LOG = LoggerFactory.getLogger(ASN1Controller.class);

    private StatusReporter reporter;

    private String t(String key, Object... args) {
        return com.cryptocarver.service.I18nService.getInstance().text(key, args);
    }

    @FXML private TitledPane asn1Pane;
    @FXML private TabPane asn1TabPane;
    @FXML private ComboBox<String> asn1InputFormatCombo;
    @FXML private ComboBox<String> asn1TypeCombo;
    @FXML private TextArea asn1InputArea;
    @FXML private TreeTableView<ASN1TreeNode> asn1TreeView;
    @FXML private TextArea asn1DetailsArea;
    @FXML private Label asn1StatusLabel;
    @FXML private CheckBox asn1StrictDerCheck;
    @FXML private TextArea asn1CanonicalArea;
    @FXML private ResultCard asn1ElementCard;
    @FXML private Node asn1TreeTools;
    @FXML private Node asn1ExportActions;
    @FXML private TextField asn1SearchField;
    @FXML private Label asn1CountLabel;
    @FXML private Button asn1CollapseButton;
    @FXML private Button asn1ExpandButton;
    @FXML private Button asn1EditButton;
    @FXML private Button asn1CompareButton;
    @FXML private Button asn1ExportButton;

    @FXML private ComboBox<String> asn1EncodeTypeCombo;
    @FXML private ComboBox<String> asn1EncodeInputFormatCombo;
    @FXML private TextArea asn1EncodeInputArea;
    @FXML private TextArea asn1EncodeOutputArea;

    private byte[] asn1LastParsedData;
    private ASN1TreeNode asn1Root;
    private DerValidator.Form asn1Form;
    private final Label asn1Nothing = new Label();
    private final ChangeListener<Number> asn1Resized = (observable, before, height) -> fitTree();

    public void init(StatusReporter reporter) {
        // The page is opened more than once, and what was chosen in it stays.
        if (this.reporter == null) initializeASN1();
        this.reporter = reporter;
    }

    @FXML
    public void initialize() {
        moduleI18n = ModuleI18n.bind(asn1Pane, ModuleTextCatalog.asn1());
        setupASN1TreeView();
        followTabs();
        FileFields.whenOpened(asn1InputArea, name -> {
            String opened = asn1InputArea.getText().strip();
            asn1InputFormatCombo.setValue(opened.startsWith("-----BEGIN") ? "Base64 (PEM)"
                    : opened.replaceAll("\\s+", "").matches("[0-9A-Fa-f]+") ? "Hexadecimal" : "Base64");
        });
    }

    private void initializeASN1() {
        if (asn1InputFormatCombo != null) {
            asn1InputFormatCombo.getItems().clear();
            asn1InputFormatCombo.getItems().addAll("Hexadecimal", "Base64", "Base64 (PEM)");
            asn1InputFormatCombo.setValue("Hexadecimal");
        }

        if (asn1TypeCombo != null) {
            asn1TypeCombo.getItems().clear();
            asn1TypeCombo.getItems().addAll(
                    "Auto-detect",
                    "X.509 Certificate",
                    "RSA Private Key",
                    "RSA Public Key",
                    "EC Private Key",
                    "Certificate Signing Request",
                    "Simple SEQUENCE");
            asn1TypeCombo.setValue("Auto-detect");
        }

        if (asn1EncodeTypeCombo != null) {
            asn1EncodeTypeCombo.getItems().setAll(
                    "INTEGER",
                    "OCTET STRING",
                    "BIT STRING",
                    "OBJECT IDENTIFIER (OID)",
                    "UTF8String",
                    "PrintableString",
                    "IA5String",
                    "BOOLEAN",
                    "NULL",
                    "SEQUENCE (from Hex content)",
                    "SET (from Hex content)");
            asn1EncodeTypeCombo.setValue("UTF8String");

            asn1EncodeInputFormatCombo.getItems().setAll("Text", "Hex", "Base64");
            asn1EncodeInputFormatCombo.setValue("Text");

            asn1EncodeTypeCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal != null) {
                    if (newVal.equals("NULL")) {
                        asn1EncodeInputArea.setDisable(true);
                        asn1EncodeInputArea.setText("");
                        asn1EncodeInputFormatCombo.setDisable(true);
                    } else if (newVal.contains("SEQUENCE") || newVal.contains("SET")) {
                        asn1EncodeInputArea.setDisable(false);
                        asn1EncodeInputFormatCombo.setValue("Hex");
                        asn1EncodeInputFormatCombo.setDisable(true);
                    } else {
                        asn1EncodeInputArea.setDisable(false);
                        asn1EncodeInputFormatCombo.setDisable(false);
                    }
                }
            });
        }
    }

    @FXML
    private void handleParseASN1() {
        try {
            String inputText = asn1InputArea.getText().trim();
            if (inputText.isEmpty()) {
                InlineValidationSupport.show(reporter, t("preflight.title"),
                        t("module.asn1.feedback.inputRequired"), t("preflight.remedy.input"),
                        "asn1InputArea", null);
                return;
            }

            fitInputFormat(inputText);
            byte[] data = parseASN1InputData(inputText);

            if (data == null || data.length == 0) {
                InlineValidationSupport.show(reporter, t("error.wrap.fallback.title"),
                        t("module.asn1.feedback.inputInvalid"), t("preflight.remedy.input"),
                        "asn1InputArea", null);
                return;
            }

            DerValidator.Report derReport = DerValidator.validate(data);

            if (asn1StrictDerCheck != null && asn1StrictDerCheck.isSelected() && !derReport.validDer()) {
                forgetStructure();
                InlineValidationSupport.show(reporter, t("preflight.title"),
                        t("module.asn1.feedback.strictDer", t(formKey(derReport.form()))),
                        t("preflight.remedy.input"), "asn1InputArea", null);
                return;
            }

            ASN1TreeNode tree = ASN1Parser.parse(data);
            String detectedType = ASN1Parser.detectType(data);
            show(data, tree, derReport.form());

            List<OperationDetail> histDetails = new ArrayList<>();
            histDetails.add(OperationDetail.publicDetail("Detected Type", detectedType));
            histDetails.add(OperationDetail.publicDetail("Size", data.length + " bytes"));
            histDetails.add(OperationDetail.publicDetail("Root", tree.getLabel()));

            if (reporter != null) {
                com.cryptocarver.model.OperationResult result = com.cryptocarver.model.OperationResult.forOperation("ASN.1 Parse")
                        .input(data)
                        .details(histDetails)
                        .status(t("module.asn1.feedback.statusParsed", UiText.localize(detectedType)))
                        .build();
                reporter.publish(result);
            }

        } catch (Exception e) {
            forgetStructure();
            InlineValidationSupport.show(reporter, t("error.wrap.fallback.title"),
                    t("module.asn1.feedback.parseFailed", e.getMessage()),
                    t("preflight.remedy.input"), "asn1InputArea", e);
            LOG.error("ASN.1 parse failed", e);
        }
    }

    @FXML
    private void handleLoadASN1Example() {
        String type = asn1TypeCombo.getValue();
        if (type == null || type.equals("Auto-detect")) return;

        String example = "";
        switch (type) {
            case "X.509 Certificate":
                example = "308201A830820111A00302010202090085B0BCA76BC08DA5300D06092A864886F70D01010B05003011310F300D060355040313064D7943657274301E170D32343031303130303030305A170D32353031303130303030305A3011310F300D060355040313064D7943657274305C300D06092A864886F70D0101010500034B003048024100C55E4A13D0F4A0B0C0D0E0F00112233445566778899AABBCCDDEEFF00112233445566778899AABBCCDDEEFF00112233445566778899AABBCCDDEEFF0203010001A3533051301D0603551D0E0416041412345678901234567890123456789012301F0603551D230418301680141234567890123456789012345678901230300F0603551D130101FF040530030101FF300D06092A864886F70D01010B0500034100";
                break;
            case "RSA Public Key":
                example = "30819F300D06092A864886F70D010101050003818D0030818902818100C55E4A13D0F4A0B0C0D0E0F00112233445566778899AABBCCDDEEFF00112233445566778899AABBCCDDEEFF00112233445566778899AABBCCDDEEFF00112233445566778899AABBCCDDEEFF00112233445566778899AABBCCDDEEFF00112233445566778899AABBCCDDEEFF0203010001";
                break;
            case "Simple SEQUENCE":
                example = "300C02012A0C0548656C6C6F";
                break;
            default:
                example = "02012A";
                break;
        }

        asn1InputFormatCombo.setValue("Hexadecimal");
        asn1InputArea.setText(example);
        if (reporter != null) reporter.updateStatus(t("module.asn1.feedback.statusExample", type));
        handleParseASN1();
    }

    @FXML
    private void handleEncodeASN1() {
        try {
            String type = asn1EncodeTypeCombo.getValue();
            String inputFormat = asn1EncodeInputFormatCombo.getValue();
            String inputText = asn1EncodeInputArea.getText();

            if (type == null) return;

            byte[] encoded = null;

            if (type.equals("NULL")) {
                encoded = com.cryptocarver.asn1.ASN1Encoder.encodeNull();
            } else {
                if (inputText == null || inputText.isEmpty()) {
                    InlineValidationSupport.show(reporter, t("preflight.title"),
                            t("module.asn1.feedback.encodeRequired", type),
                            t("preflight.remedy.input"), "asn1EncodeInputArea", null);
                    return;
                }

                if (type.equals("INTEGER")) {
                    int radix = 10;
                    if (inputFormat.equals("Hex")) radix = 16;
                    String numberStr = inputText.trim();
                    encoded = com.cryptocarver.asn1.ASN1Encoder.encodeInteger(numberStr, radix);

                } else if (type.equals("UTF8String")) {
                    String text = inputText;
                    if (inputFormat.equals("Hex"))
                        text = new String(DataConverter.hexToBytes(inputText), java.nio.charset.StandardCharsets.UTF_8);
                    else if (inputFormat.equals("Base64"))
                        text = new String(Base64.getDecoder().decode(inputText), java.nio.charset.StandardCharsets.UTF_8);
                    encoded = com.cryptocarver.asn1.ASN1Encoder.encodeUTF8String(text);

                } else if (type.equals("PrintableString")) {
                    String text = inputText;
                    if (inputFormat.equals("Hex"))
                        text = new String(DataConverter.hexToBytes(inputText), java.nio.charset.StandardCharsets.US_ASCII);
                    encoded = com.cryptocarver.asn1.ASN1Encoder.encodePrintableString(text);

                } else if (type.equals("IA5String")) {
                    String text = inputText;
                    if (inputFormat.equals("Hex"))
                        text = new String(DataConverter.hexToBytes(inputText), java.nio.charset.StandardCharsets.US_ASCII);
                    encoded = com.cryptocarver.asn1.ASN1Encoder.encodeIA5String(text);

                } else if (type.equals("OBJECT IDENTIFIER (OID)")) {
                    encoded = com.cryptocarver.asn1.ASN1Encoder.encodeOID(inputText.trim());

                } else if (type.equals("BOOLEAN")) {
                    boolean val = Boolean.parseBoolean(inputText) || "1".equals(inputText)
                            || "yes".equalsIgnoreCase(inputText) || "true".equalsIgnoreCase(inputText);
                    encoded = com.cryptocarver.asn1.ASN1Encoder.encodeBoolean(val);

                } else if (type.equals("OCTET STRING") || type.equals("BIT STRING") || type.contains("SEQUENCE") || type.contains("SET")) {
                    byte[] data = null;
                    if (inputFormat.equals("Hex"))
                        data = DataConverter.hexToBytes(inputText);
                    else if (inputFormat.equals("Base64"))
                        data = Base64.getDecoder().decode(inputText);
                    else
                        data = inputText.getBytes(java.nio.charset.StandardCharsets.UTF_8);

                    if (type.equals("OCTET STRING")) {
                        encoded = com.cryptocarver.asn1.ASN1Encoder.encodeOctetString(data);
                    } else if (type.equals("BIT STRING")) {
                        encoded = com.cryptocarver.asn1.ASN1Encoder.encodeBitString(data);
                    } else if (type.contains("SEQUENCE")) {
                        encoded = com.cryptocarver.asn1.ASN1Encoder.encodeSequence(data);
                    } else if (type.contains("SET")) {
                        encoded = com.cryptocarver.asn1.ASN1Encoder.encodeSet(data);
                    }
                }
            }

            if (encoded != null) {
                asn1EncodeOutputArea.setText(DataConverter.bytesToHex(encoded));

                List<OperationDetail> histDetails = new ArrayList<>();
                histDetails.add(OperationDetail.publicDetail("Type", type));
                histDetails.add(OperationDetail.publicDetail("Input Format", inputFormat));
                histDetails.add(OperationDetail.publicDetail("Input", inputText));
                histDetails.add(OperationDetail.publicDetail("Output", DataConverter.bytesToHex(encoded)));

                if (reporter != null) {
                    com.cryptocarver.model.OperationResult result = com.cryptocarver.model.OperationResult.forOperation("ASN.1 Encode")
                            .output(encoded)
                            .details(histDetails)
                            .status(t("module.asn1.feedback.statusEncoded"))
                            .build();
                    reporter.publish(result);
                }
            }

        } catch (Exception e) {
            InlineValidationSupport.show(reporter, t("error.wrap.fallback.title"),
                    t("module.asn1.feedback.encodeFailed", e.getMessage()),
                    t("preflight.remedy.input"), "asn1EncodeInputArea", e);
            LOG.error("ASN.1 encode failed", e);
        }
    }

    @FXML
    private void handleClearASN1() {
        ModuleResetPolicy.apply(asn1Pane, ModuleResetPolicy.Action.CLEAR, this::clearModuleData, null);
    }

    private void clearModuleData() {
        ModuleResetPolicy.clearTextInputs(asn1Pane);
        if (asn1InputArea.getText().isBlank()) forgetStructure();
    }

    /** Clears only this module's editable material and results. */
    @FXML
    public void resetModule() {
        ModuleResetPolicy.apply(asn1Pane, ModuleResetPolicy.Action.RESET_DEFAULTS,
                this::clearModuleData, this::restoreSafeDefaults);
    }

    private void restoreSafeDefaults() {
        if (asn1StrictDerCheck != null) asn1StrictDerCheck.setSelected(false);
        if (asn1InputFormatCombo != null) asn1InputFormatCombo.setValue("Hexadecimal");
        if (asn1TypeCombo != null) asn1TypeCombo.setValue("Auto-detect");
        if (asn1EncodeTypeCombo != null) asn1EncodeTypeCombo.setValue("UTF8String");
        if (asn1EncodeInputFormatCombo != null) asn1EncodeInputFormatCombo.setValue("Text");
    }

    @FXML
    private void handleExportASN1Tree() {
        if (asn1LastParsedData == null || asn1LastParsedData.length == 0) {
            if (reporter != null) reporter.showError("Export Error", t("module.asn1.feedback.exportRequired"));
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(UiText.localize("Save ASN.1 Tree"));
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("Text Files"), "*.txt"));
        fileChooser.setInitialFileName("asn1_tree.txt");

        File file = fileChooser.showSaveDialog(null);
        if (file != null) {
            try (PrintWriter writer = new PrintWriter(file)) {
                ASN1TreeNode fullTree = ASN1Parser.parse(asn1LastParsedData, -1);
                String fullTreeString = fullTree.toIndentedString(true);

                writer.println(summary());
                writer.println();
                writer.println(fullTreeString);

                if (reporter != null) reporter.updateStatus(t("module.asn1.feedback.exported", file.getName()));
            } catch (Exception e) {
                if (reporter != null) reporter.showError("Export Failed", "Could not save file: " + e.getMessage());
                LOG.error("Export failed", e);
            }
        }
    }

    @FXML
    private void handleExportASN1Json() { exportASN1Structured("ASN.1 JSON", "asn1_tree.json", "JSON Files", "*.json", true); }

    @FXML
    private void handleExportASN1Markdown() { exportASN1Structured("ASN.1 Markdown", "asn1_tree.md", "Markdown Files", "*.md", false); }

    @FXML
    private void handleLoadASN1OidRegistry() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(UiText.localize("Load ASN.1 OID Registry"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("JSON Files"), "*.json"));
        File file = chooser.showOpenDialog(null);
        if (file == null) return;
        try {
            int loaded = ASN1Parser.loadCustomOidNames(file.toPath());
            // The names are read with the structure, so the one on screen has to be read again.
            if (asn1LastParsedData != null) show(asn1LastParsedData, ASN1Parser.parse(asn1LastParsedData), asn1Form);
            if (reporter != null) reporter.updateStatus(t("module.asn1.feedback.oidsLoaded", loaded));
        } catch (Exception e) {
            if (reporter != null) reporter.showError("OID Registry", "Could not load OID registry: " + e.getMessage());
        }
    }

    @FXML
    private void handleCanonicalizeASN1Der() {
        String text = asn1InputArea.getText().trim();
        if (text.isEmpty()) {
            InlineValidationSupport.show(reporter, t("preflight.title"),
                    t("module.asn1.feedback.inputRequired"), t("preflight.remedy.input"), "asn1InputArea", null);
            return;
        }
        try {
            fitInputFormat(text);
            byte[] input = parseASN1InputData(text);
            byte[] der = DerValidator.canonicalize(input);
            // It takes the place of the element until another one is chosen.
            asn1TreeView.getSelectionModel().clearSelection();
            asn1DetailsArea.clear();
            asn1CanonicalArea.clear();
            asn1CanonicalArea.setText(DataConverter.bytesToHex(der));
            asn1ElementCard.setTitle(t("module.asn1.canonical.title"));
            String said = t(java.util.Arrays.equals(input, der) ? "module.asn1.feedback.alreadyDer" : "module.asn1.feedback.canonical",
                    input.length, der.length);
            if (reporter != null) {
                reporter.publish(com.cryptocarver.model.OperationResult.forOperation("ASN.1 Canonical DER")
                        .input(input).output(der).status(said).build());
            }
        } catch (Exception e) {
            InlineValidationSupport.show(reporter, t("error.wrap.fallback.title"),
                    t("module.asn1.feedback.canonicalFailed", e.getMessage()), t("preflight.remedy.input"), "asn1InputArea", e);
        }
    }

    private void exportASN1Structured(String title, String name, String filterName, String extension, boolean json) {
        if (asn1LastParsedData == null || asn1LastParsedData.length == 0) {
            if (reporter != null) reporter.showError("Export Error", t("module.asn1.feedback.exportRequired"));
            return;
        }
        FileChooser chooser = new FileChooser(); chooser.setTitle(title); chooser.setInitialFileName(name);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(filterName, extension));
        File file = chooser.showSaveDialog(null); if (file == null) return;
        try {
            ASN1TreeNode tree = ASN1Parser.parse(asn1LastParsedData, -1);
            String content = json ? com.cryptocarver.asn1.ASN1TreeExporter.toJson(tree) : com.cryptocarver.asn1.ASN1TreeExporter.toMarkdown(tree);
            Files.writeString(file.toPath(), content, java.nio.charset.StandardCharsets.UTF_8);
            if (reporter != null) reporter.updateStatus(t("module.asn1.feedback.exported", file.getName()));
        } catch (Exception e) {
            if (reporter != null) reporter.showError("Export Failed", "Could not export ASN.1 tree: " + e.getMessage());
        }
    }

    /** A PEM block says what it is; and what cannot be hexadecimal but reads as Base64, too. */
    private void fitInputFormat(String input) {
        if (input.startsWith("-----BEGIN")) asn1InputFormatCombo.setValue("Base64 (PEM)");
        else if ("Hexadecimal".equals(asn1InputFormatCombo.getValue()) && input.startsWith("M")
                && input.replaceAll("\\s+", "").matches("[A-Za-z0-9+/]{4,}={0,2}")) asn1InputFormatCombo.setValue("Base64");
    }

    private byte[] parseASN1InputData(String input) throws Exception {
        String format = asn1InputFormatCombo.getValue();
        if (format.equals("Hexadecimal")) {
            String hex = input.replaceAll("\\s+", "");
            return DataConverter.hexToBytes(hex);
        } else if (format.equals("Base64")) {
            String base64 = input.replaceAll("\\s+", "");
            return Base64.getDecoder().decode(base64);
        } else if (format.equals("Base64 (PEM)")) {
            String[] lines = input.split("\n");
            StringBuilder base64 = new StringBuilder();
            boolean inData = false;
            boolean foundHeader = false;
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.startsWith("-----BEGIN")) {
                    inData = true;
                    foundHeader = true;
                    continue;
                }
                if (trimmed.startsWith("-----END")) {
                    break;
                }
                if (inData) {
                    base64.append(trimmed);
                }
            }
            if (!foundHeader) {
                return Base64.getDecoder().decode(input.replaceAll("\\s+", ""));
            }
            return Base64.getDecoder().decode(base64.toString());
        }
        return null;
    }

    private void handleEditASN1Node(ASN1TreeNode node) {
        if (node == null || asn1Root == null) return;
        TextInputDialog dialog = new TextInputDialog(DataConverter.bytesToHex(node.getRawValue()));
        dialog.setTitle(UiText.localize("Edit ASN.1 Node"));
        dialog.setHeaderText(UiText.localize("Edit the raw hex of this node (including tag and length)."));
        dialog.setContentText(UiText.localize("New Hex:"));

        dialog.showAndWait().ifPresent(hex -> {
            try {
                byte[] newBytes = DataConverter.hexToBytes(hex);
                byte[] reencoded = com.cryptocarver.asn1.ASN1Editor.editNodeAndReencode(asn1Root, node, newBytes);

                asn1InputFormatCombo.setValue("Hexadecimal");
                asn1InputArea.setText(DataConverter.bytesToHex(reencoded));
                show(reencoded, ASN1Parser.parse(reencoded), DerValidator.validate(reencoded).form());
                if (reporter != null) reporter.updateStatus(t("module.asn1.feedback.edited"));
            } catch (Exception ex) {
                if (reporter != null) reporter.showError("Edit Error", "Failed to apply edits: " + ex.getMessage());
            }
        });
    }

    private void handleCompareASN1Hex(ASN1TreeNode node) {
        if (node == null) return;
        String originalHex = DataConverter.bytesToHex(node.getRawValue());
        TextInputDialog dialog = new TextInputDialog("");
        dialog.setTitle(UiText.localize("Compare Hex"));
        dialog.setHeaderText(UiText.localize("Original Hex: " + originalHex + "\nLength: " + node.getRawValue().length + " bytes"));
        dialog.setContentText(UiText.localize("Enter Hex to compare:"));

        dialog.showAndWait().ifPresent(hex -> {
            try {
                byte[] compareBytes = DataConverter.hexToBytes(hex);
                if (java.util.Arrays.equals(node.getRawValue(), compareBytes)) {
                    if (reporter != null) reporter.updateStatus("The hex matches perfectly.");
                } else {
                    if (reporter != null) reporter.showError("Compare Result",
                            t("module.asn1.feedback.compareMismatch"));
                }
            } catch (Exception ex) {
                if (reporter != null) reporter.showError("Error",
                        t("module.asn1.feedback.hexInvalid", ex.getMessage()));
            }
        });
    }

    private void handleExportASN1Node(ASN1TreeNode node) {
        if (node == null) return;
        List<String> choices = java.util.Arrays.asList("JSON", "Markdown");
        ChoiceDialog<String> dialog = new ChoiceDialog<>("JSON", choices);
        dialog.setTitle(UiText.localize("Export ASN.1 Node"));
        dialog.setHeaderText(UiText.localize("Choose export format"));
        dialog.setContentText(UiText.localize("Format:"));

        dialog.showAndWait().ifPresent(format -> {
            try {
                String result = format.equals("JSON")
                    ? com.cryptocarver.asn1.ASN1TreeExporter.toJson(node)
                    : com.cryptocarver.asn1.ASN1TreeExporter.toMarkdown(node);

                FileChooser fileChooser = new FileChooser();
                fileChooser.setTitle(UiText.localize("Save ASN.1 " + format));
                fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(format + " Files", format.equals("JSON") ? "*.json" : "*.md"));
                fileChooser.setInitialFileName("asn1_node." + (format.equals("JSON") ? "json" : "md"));

                File file = fileChooser.showSaveDialog(null);
                if (file != null) {
                    try (PrintWriter writer = new PrintWriter(file)) {
                        writer.print(result);
                    }
                    if (reporter != null) reporter.updateStatus("Node exported successfully to " + file.getName());
                }
            } catch (Exception ex) {
                if (reporter != null) reporter.showError("Export Error", "Failed to export node: " + ex.getMessage());
            }
        });
    }

    // ---- The structure -----------------------------------------------------------------------

    private void setupASN1TreeView() {
        if (asn1TreeView == null) return;
        TreeTableColumn<ASN1TreeNode, ASN1TreeNode> position = column("position", 80, Asn1ElementText::offset, "asn1-position");
        TreeTableColumn<ASN1TreeNode, ASN1TreeNode> element = column("element", 330, null, null);
        TreeTableColumn<ASN1TreeNode, ASN1TreeNode> length = column("length", 70, node -> String.valueOf(node.getLength()), "asn1-length");
        TreeTableColumn<ASN1TreeNode, ASN1TreeNode> value = column("value", 270, Asn1ElementText::value, "asn1-value");
        element.setCellFactory(unused -> new ElementCell());
        // In a narrow page the names and values need all the room; the rest is also said at the right.
        for (TreeTableColumn<ASN1TreeNode, ASN1TreeNode> number : List.of(position, length)) {
            number.setMinWidth(number.getPrefWidth());
            number.setMaxWidth(number.getPrefWidth());
            number.visibleProperty().bind(asn1TreeView.widthProperty().greaterThan(ROOM_FOR_NUMBERS));
        }
        asn1TreeView.getColumns().setAll(List.of(position, element, length, value));
        asn1TreeView.setTreeColumn(element);
        asn1TreeView.setColumnResizePolicy(TreeTableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        asn1TreeView.setFixedCellSize(ROW);
        asn1TreeView.setPlaceholder(asn1Nothing);
        asn1Nothing.getStyleClass().add("helper-text");
        asn1Nothing.setWrapText(true);
        asn1TreeView.setRowFactory(tree -> new ElementRow());
        asn1TreeView.getSelectionModel().selectedItemProperty().addListener((observable, before, item) -> {
            if (item != null) showElement(item.getValue());
        });
        asn1TreeView.expandedItemCountProperty().addListener((observable, before, count) -> fitTree());
        asn1TreeView.sceneProperty().addListener((observable, before, scene) -> {
            if (before != null) before.heightProperty().removeListener(asn1Resized);
            if (scene != null) scene.heightProperty().addListener(asn1Resized);
            fitTree();
        });
        asn1SearchField.textProperty().addListener((observable, before, words) -> drawTree());
        asn1CollapseButton.setOnAction(event -> expand(false));
        asn1ExpandButton.setOnAction(event -> expand(true));
        asn1EditButton.setOnAction(event -> handleEditASN1Node(selected()));
        asn1CompareButton.setOnAction(event -> handleCompareASN1Hex(selected()));
        asn1ExportButton.setOnAction(event -> handleExportASN1Node(selected()));
        // The canonical DER is not an element: there is nothing to edit in it.
        for (Button button : List.of(asn1EditButton, asn1CompareButton, asn1ExportButton)) {
            button.managedProperty().bind(button.visibleProperty());
            button.visibleProperty().bind(asn1CanonicalArea.textProperty().isEmpty());
        }
        I18nService.getInstance().addLocaleChangeListener(localeListener);
        localize();
        drawTree();
    }

    private static TreeTableColumn<ASN1TreeNode, ASN1TreeNode> column(String name, double width,
                                                                      Function<ASN1TreeNode, String> text, String style) {
        TreeTableColumn<ASN1TreeNode, ASN1TreeNode> column = new TreeTableColumn<>();
        column.setId("asn1Column-" + name);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setReorderable(false);
        column.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().getValue()));
        if (text != null) column.setCellFactory(unused -> new TreeTableCell<>() {
            { getStyleClass().add(style); }

            @Override
            protected void updateItem(ASN1TreeNode node, boolean empty) {
                super.updateItem(node, empty);
                String shown = empty || node == null ? null : text.apply(node).replaceAll("\\s+", " ");
                setText(shown == null || shown.length() <= LONGEST_CELL ? shown : shown.substring(0, LONGEST_CELL) + "…");
            }
        });
        return column;
    }

    /** What the structure calls it and, dimmer, its type. */
    private static final class ElementCell extends TreeTableCell<ASN1TreeNode, ASN1TreeNode> {
        private final Label name = new Label();
        private final Label type = new Label();
        private final HBox both = new HBox(8, name, type);

        ElementCell() {
            name.getStyleClass().add("asn1-name");
            type.getStyleClass().add("asn1-type");
            // When both do not fit, the type is the one that gives way.
            name.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            both.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        }

        @Override
        protected void updateItem(ASN1TreeNode node, boolean empty) {
            super.updateItem(node, empty);
            setText(null);
            if (empty || node == null) {
                setGraphic(null);
                return;
            }
            String called = Asn1ElementText.shortName(node);
            name.setText(called);
            name.setManaged(!called.isEmpty());
            name.setVisible(!called.isEmpty());
            type.setText(Asn1ElementText.shortType(node));
            setGraphic(both);
        }
    }

    /** The same actions as the buttons at the right, also on the row. */
    private final class ElementRow extends TreeTableRow<ASN1TreeNode> {
        @Override
        protected void updateItem(ASN1TreeNode node, boolean empty) {
            super.updateItem(node, empty);
            setContextMenu(empty || node == null ? null : menu(node));
        }

        private ContextMenu menu(ASN1TreeNode node) {
            MenuItem edit = new MenuItem(t("module.asn1.action.edit"));
            edit.setOnAction(event -> handleEditASN1Node(node));
            MenuItem compare = new MenuItem(t("module.asn1.action.compare"));
            compare.setOnAction(event -> handleCompareASN1Hex(node));
            MenuItem export = new MenuItem(t("module.asn1.action.export"));
            export.setOnAction(event -> handleExportASN1Node(node));
            return new ContextMenu(edit, compare, export);
        }
    }

    private void show(byte[] data, ASN1TreeNode tree, DerValidator.Form form) {
        asn1LastParsedData = data;
        asn1Root = tree;
        asn1Form = form;
        asn1StatusLabel.setText(summary());
        if (asn1CanonicalArea != null) asn1CanonicalArea.clear();
        if (asn1TreeView == null) {
            asn1DetailsArea.setText(Asn1ElementText.reading(tree));
            return;
        }
        asn1SearchField.clear();
        drawTree();
        asn1TreeView.getSelectionModel().select(0);
        asn1TreeView.scrollTo(0);
    }

    private void forgetStructure() {
        asn1LastParsedData = null;
        asn1Root = null;
        asn1Form = null;
        if (asn1CanonicalArea != null) asn1CanonicalArea.clear();
        asn1DetailsArea.clear();
        asn1StatusLabel.setText("");
        if (asn1TreeView == null) return;
        asn1SearchField.clear();
        drawTree();
        asn1ElementCard.setTitle(t("module.asn1.element.title"));
    }

    private String summary() {
        int elements = count(asn1Root);
        return t("module.asn1.summary", UiText.localize(ASN1Parser.detectType(asn1LastParsedData)), asn1LastParsedData.length,
                t(elements == 1 ? "module.asn1.element.one" : "module.asn1.element.many", elements), t(formKey(asn1Form)));
    }

    private static String formKey(DerValidator.Form form) { return "module.asn1.form." + form.name().toLowerCase(Locale.ROOT); }

    private static int count(ASN1TreeNode node) {
        int elements = 1;
        for (ASN1TreeNode child : node.getChildren()) elements += count(child);
        return elements;
    }

    /** The tree with what is being looked for, and what each of those is inside of. */
    private void drawTree() {
        String words = asn1SearchField.getText() == null ? "" : asn1SearchField.getText();
        ASN1TreeNode chosen = selected();
        int[] found = {0};
        TreeItem<ASN1TreeNode> root = asn1Root == null ? null : branch(asn1Root, words, found);
        asn1TreeView.setRoot(root);
        asn1Nothing.setText(t(asn1Root == null ? "module.asn1.tree.empty" : "module.asn1.search.none"));
        asn1CountLabel.setText(asn1Root == null || words.isBlank() ? "" : t("module.asn1.search.count", found[0], count(asn1Root)));
        for (Node part : List.of(asn1TreeTools, asn1ExportActions)) {
            part.setVisible(asn1Root != null);
            part.setManaged(asn1Root != null);
        }
        // Once read, the data makes room for its structure.
        asn1InputArea.getStyleClass().remove("asn1-read");
        if (asn1Root != null) asn1InputArea.getStyleClass().add("asn1-read");
        asn1StatusLabel.setVisible(asn1Root != null);
        asn1StatusLabel.setManaged(asn1Root != null);
        TreeItem<ASN1TreeNode> again = root == null ? null : find(root, node -> node == chosen);
        // While looking for something, what is found first is what is being read.
        if (root != null && !words.isBlank() && (again == null || !Asn1ElementText.matches(again.getValue(), words))) again = find(root, node -> Asn1ElementText.matches(node, words));
        if (again != null) asn1TreeView.getSelectionModel().select(again);
        fitTree();
    }

    private static TreeItem<ASN1TreeNode> branch(ASN1TreeNode node, String words, int[] found) {
        boolean matches = Asn1ElementText.matches(node, words);
        if (matches) found[0]++;
        TreeItem<ASN1TreeNode> item = new TreeItem<>(node);
        item.setExpanded(true);
        for (ASN1TreeNode child : node.getChildren()) {
            TreeItem<ASN1TreeNode> below = branch(child, words, found);
            if (below != null) item.getChildren().add(below);
        }
        return matches || !item.getChildren().isEmpty() ? item : null;
    }

    private static TreeItem<ASN1TreeNode> find(TreeItem<ASN1TreeNode> from, java.util.function.Predicate<ASN1TreeNode> wanted) {
        if (wanted.test(from.getValue())) return from;
        for (TreeItem<ASN1TreeNode> child : from.getChildren()) {
            TreeItem<ASN1TreeNode> below = find(child, wanted);
            if (below != null) return below;
        }
        return null;
    }

    private ASN1TreeNode selected() {
        TreeItem<ASN1TreeNode> item = asn1TreeView.getSelectionModel().getSelectedItem();
        return item == null ? null : item.getValue();
    }

    /** All the levels, or only the first one: with the root closed there would be nothing to choose from. */
    private void expand(boolean open) {
        TreeItem<ASN1TreeNode> root = asn1TreeView.getRoot();
        if (root == null) return;
        root.getChildren().forEach(child -> expand(child, open));
        root.setExpanded(true);
    }

    private static void expand(TreeItem<ASN1TreeNode> item, boolean open) {
        item.getChildren().forEach(child -> expand(child, open));
        item.setExpanded(open);
    }

    /** As tall as what it has, up to what the window leaves. */
    private void fitTree() {
        Scene scene = asn1TreeView.getScene();
        double room = Math.max(SMALLEST_TREE, scene == null ? 0 : scene.getHeight() - AROUND_THE_TREE);
        double needed = asn1Root == null ? 120 : 34 + ROW * Math.max(3, asn1TreeView.getExpandedItemCount());
        double height = Math.min(room, needed);
        asn1TreeView.setMinHeight(height);
        asn1TreeView.setPrefHeight(height);
    }

    private void showElement(ASN1TreeNode node) {
        asn1CanonicalArea.clear();
        asn1DetailsArea.clear();
        asn1DetailsArea.setText(Asn1ElementText.reading(node));
        describeElement(node);
    }

    private void describeElement(ASN1TreeNode node) {
        asn1ElementCard.setTitle(Asn1ElementText.title(node));
        asn1ElementCard.addFact(() -> Asn1ElementText.place(node));
        List<ResultCard.Part> parts = new ArrayList<>();
        if (!Asn1ElementText.oidName(node).isEmpty()) parts.add(new ResultCard.Part("module.asn1.part.oidName", Asn1ElementText.oidName(node)));
        if (!Asn1ElementText.contentHex(node).isEmpty()) parts.add(new ResultCard.Part("module.asn1.part.content", Asn1ElementText.contentHex(node)));
        if (!Asn1ElementText.groups(node)) parts.add(new ResultCard.Part("module.asn1.part.encoded", DataConverter.bytesToHex(node.getRawValue())));
        asn1ElementCard.showParts(parts);
    }

    private void localize() {
        for (TreeTableColumn<ASN1TreeNode, ?> column : asn1TreeView.getColumns()) {
            column.setText(t("module.asn1.column." + column.getId().substring("asn1Column-".length())));
        }
        asn1SearchField.setPromptText(t("module.asn1.search.prompt"));
        asn1SearchField.setAccessibleText(t("module.asn1.search.prompt"));
        asn1CollapseButton.setText(t("module.asn1.tree.collapse"));
        asn1ExpandButton.setText(t("module.asn1.tree.expand"));
        asn1EditButton.setText(t("module.asn1.action.edit"));
        asn1CompareButton.setText(t("module.asn1.action.compare"));
        asn1ExportButton.setText(t("module.asn1.action.export"));
        asn1Nothing.setText(t("module.asn1.tree.empty"));
        ASN1TreeNode node = selected();
        if (asn1Root == null || node == null) asn1ElementCard.setTitle(t(asn1CanonicalArea.getText().isEmpty()
                ? "module.asn1.element.title" : "module.asn1.canonical.title"));
        if (asn1Root != null) asn1StatusLabel.setText(summary());
        asn1TreeView.refresh();
    }

    public void selectDecodeTab() {
        if (asn1TabPane != null) {
            goingTo(0);
        }
    }

    public void selectEncodeTab() {
        if (asn1TabPane != null) {
            goingTo(1);
        }
    }

    private boolean going;

    /** From the tree, which already names the page; a tab pressed here has to tell it. */
    private void goingTo(int tab) {
        going = true;
        try { asn1TabPane.getSelectionModel().select(tab); } finally { going = false; }
    }

    private void followTabs() {
        if (asn1TabPane == null) return;
        asn1TabPane.getSelectionModel().selectedIndexProperty().addListener((selected, before, tab) -> {
            if (!going && reporter != null) reporter.navigateTo(tab.intValue() == 0 ? "Decode ASN.1" : "Encode ASN.1");
        });
    }
}
