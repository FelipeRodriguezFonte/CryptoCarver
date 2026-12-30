package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardShelfManager;
import com.cryptocarver.model.AppSettings;
import com.cryptocarver.service.ErrorWords;
import com.cryptocarver.service.KeyCertificateFormatService;
import com.cryptocarver.service.KeyCertificateFormatService.DetectionResult;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.PasswordField;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javafx.scene.control.TableView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.collections.FXCollections;

public class KeyCertificateWorkbenchController {

    @FXML
    public TextArea workbenchInputArea;
    @FXML
    public PasswordField workbenchPasswordField;
    @FXML
    public ComboBox<String> convertToCombo;
    /** What the material is; what it was turned into goes in the other. */
    @FXML
    public TextArea workbenchDetectionArea;
    @FXML
    public TextArea workbenchOutputArea;
    @FXML
    public ResultCard workbenchResultCard;
    @FXML
    public TextArea validationSecondaryInput;
    @FXML
    public ComboBox<String> storeTypeCombo;
    @FXML
    public TableView<KeyCertificateFormatService.KeystoreEntrySummary> keystoreTable;
    @FXML
    public TableColumn<KeyCertificateFormatService.KeystoreEntrySummary, String> colAlias;
    @FXML
    public TableColumn<KeyCertificateFormatService.KeystoreEntrySummary, String> colType;
    @FXML
    public TableColumn<KeyCertificateFormatService.KeystoreEntrySummary, String> colAlgorithm;
    @FXML
    public TableColumn<KeyCertificateFormatService.KeystoreEntrySummary, String> colSubject;
    @FXML
    public TableColumn<KeyCertificateFormatService.KeystoreEntrySummary, String> colExpiration;

    private StatusReporter statusReporter;
    private KeyCertificateFormatService formatService;

    // Cache the last parsed result so conversion uses it
    private DetectionResult lastParsedResult;
    private OperationDetail.Classification currentOutputClassification = OperationDetail.Classification.PUBLIC;
    private String lastParsedInput;
    private ShelfOutputState shelfOutputState = ShelfOutputState.NONE;
    private ContextualHelpButtonBinder contextualHelpButtons;

    public void configureContextualHelp(com.cryptocarver.model.help.HelpContextState state,
            java.util.function.Consumer<com.cryptocarver.model.help.HelpContext> opener) {
        if (state == null || contextualHelpButtons != null) return;
        contextualHelpButtons = new ContextualHelpButtonBinder(state, opener);
        contextualHelpButtons.bind("op_keys_format_workbench", "op_keys_format_workbench", "parse", "input", workbenchInputArea);
        contextualHelpButtons.bind("op_keys_format_workbench", "op_keys_format_workbench", "parse", "password", workbenchPasswordField);
        contextualHelpButtons.bind("op_keys_format_workbench", "op_keys_format_workbench", "convert", "destination_format", convertToCombo);
        contextualHelpButtons.bind("op_keys_format_workbench", "op_keys_format_workbench", "validate", "secondary_input", validationSecondaryInput);
        contextualHelpButtons.bind("op_keys_format_workbench", "op_keys_format_workbench", "convert", "output", workbenchOutputArea);
        setActiveContextualHelpOperation("", false);
    }

    public void setActiveContextualHelpOperation(String operationId, boolean enabled) {
        if (contextualHelpButtons == null) return;
        contextualHelpButtons.setActiveRoute(operationId);
        contextualHelpButtons.setEnabled(enabled && com.cryptocarver.model.AppSettings.getInstance().isContextualHelpEnabled());
    }

    private enum ShelfOutputState {
        NONE,
        CONVERTED_MATERIAL,
        SUMMARY,
        VALIDATION,
        ERROR
    }

    private record ShelfMaterial(String text, boolean privateMaterial, String algorithm) { }

    private record ShelfResolution(ShelfMaterial material, String blockedMessage) {
        static ShelfResolution accepted(ShelfMaterial material) {
            return new ShelfResolution(material, null);
        }

        static ShelfResolution blocked(String message) {
            return new ShelfResolution(null, message);
        }
    }

    public void setStatusReporter(StatusReporter statusReporter) {
        this.statusReporter = statusReporter;
    }

    @FXML
    public void initialize() {
        formatService = new KeyCertificateFormatService();
        convertToCombo.getItems().addAll(
                "PEM",
                "DER (Hex)",
                "DER (Base64)",
                "JWK",
                "OpenSSH Public Key",
                "PKCS12 Summary",
                "PEM Cert",
                "PEM Chain",
                "PEM Public",
                "PEM Private"
        );
        convertToCombo.setValue("PEM");

        if (storeTypeCombo != null) {
            storeTypeCombo.getItems().addAll("Auto", "PKCS12", "JKS", "BKS");
            storeTypeCombo.setValue("Auto");
        } else {
            System.err.println("CRITICAL: storeTypeCombo is null in initialize!");
        }

        if (colAlias != null) {
            colAlias.setCellValueFactory(new PropertyValueFactory<>("alias"));
            colType.setCellValueFactory(new PropertyValueFactory<>("entryType"));
            colAlgorithm.setCellValueFactory(new PropertyValueFactory<>("algorithm"));
            colSubject.setCellValueFactory(new PropertyValueFactory<>("subjectInfo"));
            colExpiration.setCellValueFactory(new PropertyValueFactory<>("expiration"));
        }

        if (keystoreTable != null) {
            keystoreTable.setVisible(false);
            keystoreTable.setManaged(false);
        }
    }

    @FXML
    private void handleLoadFile(ActionEvent event) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(UiText.localize("Open Key or Certificate File"));
        File file = fileChooser.showOpenDialog(workbenchInputArea.getScene().getWindow());
        if (file != null) {
            if (!canLoadFile(file)) {
                if (statusReporter != null) {
                    statusReporter.showError("Load Error", "File exceeds 10MB limit for the workbench.");
                }
                return;
            }
            try {
                byte[] content = Files.readAllBytes(file.toPath());
                String str = new String(content, java.nio.charset.StandardCharsets.UTF_8);
                if (str.contains("BEGIN") || str.trim().startsWith("{") || str.trim().startsWith("ssh-")) {
                    workbenchInputArea.setText(str);
                } else {
                    workbenchInputArea.setText(com.cryptocarver.util.DataConverter.bytesToHex(content));
                }
                handleParse(null);
            } catch (Exception e) {
                if (statusReporter != null) {
                    statusReporter.showError("Load Error", "Failed to load file: " + e.getMessage());
                }
            }
        }
    }

    @FXML
    private void handleLoadFromShelf(ActionEvent event) {
        try {
            List<ClipboardEntry> entries = ClipboardShelfManager.getInstance().getEntries();
            if (entries.isEmpty()) {
                if (statusReporter != null) {
                    statusReporter.showMissing("The shelf is empty.");
                }
                return;
            }
            java.util.Map<String, ClipboardEntry> map = new java.util.LinkedHashMap<>();
            for (int i = 0; i < entries.size(); i++) {
                ClipboardEntry e = entries.get(i);
                map.put(String.format("%d. %s (%s)", i+1, ClipboardShelfController.name(e), e.getFormat()), e);
            }
            java.util.List<String> choices = new java.util.ArrayList<>(map.keySet());

            javafx.scene.control.ChoiceDialog<String> dialog = new javafx.scene.control.ChoiceDialog<>(choices.get(0), choices);
            dialog.setTitle(UiText.localize("Load from Shelf"));
            dialog.setHeaderText(UiText.localize("Select an entry to load into the workbench:"));
            dialog.setContentText(UiText.localize("Entry:"));

            java.util.Optional<String> result = dialog.showAndWait();
            if (result.isPresent()) {
                ClipboardEntry selected = map.get(result.get());

                if (!canLoadFromShelf(selected)) {
                    if (statusReporter != null) {
                        statusReporter.showError("Security Policy", "Cannot load SECRET material in restricted visibility mode.");
                    }
                    return;
                }

                workbenchInputArea.setText(selected.getValue());
                if (statusReporter != null) {
                    statusReporter.updateStatus("Loaded item from Shelf: " + ClipboardShelfController.name(selected));
                }
                handleParse(null);
            }
        } catch (Exception e) {
             if (statusReporter != null) {
                statusReporter.showError("Load Error", "Failed to load from shelf.");
             }
        }
    }

    // Visible for testing
    boolean canLoadFile(File file) {
        return file.length() <= 10 * 1024 * 1024;
    }

    // Visible for testing
    boolean canLoadFromShelf(ClipboardEntry selected) {
        if (selected == null) return false;
        if (selected.getClassification() == com.cryptocarver.model.OperationDetail.Classification.SECRET
            && !AppSettings.isFullLab()) {
            return false;
        }
        return true;
    }

    /** Loads a validated session-only private key without publishing its value. */
    void loadSessionOnlyPrivateKey(String value) {
        if (!AppSettings.isFullLab()) {
            return;
        }
        if (value == null || value.isBlank()) return;
        workbenchInputArea.setText(value);
        workbenchOutputArea.clear();
        handleParse(null);
    }

    private byte[] getRawBytes(String input) {
        if (input.contains("BEGIN") || input.startsWith("{") || input.startsWith("ssh-")) {
            return input.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        } else {
            if (input.matches("^[0-9a-fA-F\\s]+$")) {
                return com.cryptocarver.util.DataConverter.hexToBytes(input.replaceAll("\\s", ""));
            } else {
                return Base64.getDecoder().decode(input.replaceAll("\\s", ""));
            }
        }
    }

    private void clearUI() {
        workbenchDetectionArea.clear();
        workbenchOutputArea.clear();
        showEntries(null);
        lastParsedResult = null;
        lastParsedInput = null;
        shelfOutputState = ShelfOutputState.NONE;
        currentOutputClassification = OperationDetail.Classification.PUBLIC;
    }

    @FXML
    private void handleParse(ActionEvent event) {
        String inputStr = workbenchInputArea.getText().trim();
        if (inputStr.isEmpty()) {
            clearUI();
            // Only when asked to analyse: loading something also comes through here.
            if (event != null) InlineValidationSupport.missing(statusReporter,
                    InlineValidationSupport.need(workbenchInputArea, "Paste the key or the certificate to analyse"));
            return;
        }

        clearUI();

        byte[] input;
        try {
            input = getRawBytes(inputStr);
        } catch (Exception e) {
            InlineValidationSupport.noResult(statusReporter, workbenchDetectionArea, "Paste PEM, JWK, OpenSSH, hexadecimal or Base64", "workbenchInputArea", e);
            return;
        }

        char[] password = null;
        try {
            if (!workbenchPasswordField.getText().isEmpty()) {
                password = workbenchPasswordField.getText().toCharArray();
            }

            String explicitStoreType = storeTypeCombo.getValue();
            DetectionResult result;

            if (!"Auto".equals(explicitStoreType)) {
                result = formatService.inspectKeystore(input, explicitStoreType, password);
            } else {
                result = formatService.detect(input, password);
                if (result.type == KeyCertificateFormatService.FormatType.PKCS12) {
                    // Re-parse with inspectKeystore to get table entries
                    result = formatService.inspectKeystore(input, "PKCS12", password);
                }
            }

            lastParsedResult = result;
            lastParsedInput = inputStr;

            showEntries(result.keystoreEntries);
            workbenchDetectionArea.setText(describe(result));
            if (statusReporter != null) statusReporter.updateStatus("Parsed as " + UiText.localize(format(result)));
        } catch (Exception e) {
            lastParsedResult = null;
            lastParsedInput = null;
            shelfOutputState = ShelfOutputState.ERROR;
            InlineValidationSupport.noResult(statusReporter, workbenchDetectionArea, e.getMessage(), "workbenchInputArea", e);
        } finally {
            if (password != null) {
                java.util.Arrays.fill(password, '\0');
            }
            // An open store asks for it again with every entry that is taken out.
            if (lastParsedResult == null || lastParsedResult.keystoreEntries == null) workbenchPasswordField.clear();
        }
    }

    /** The entries of a store, to choose the one to take out. */
    private void showEntries(List<KeyCertificateFormatService.KeystoreEntrySummary> entries) {
        if (keystoreTable == null) return;
        keystoreTable.setItems(FXCollections.observableArrayList(entries == null ? List.of() : entries));
        keystoreTable.setVisible(entries != null);
        keystoreTable.setManaged(entries != null);
    }

    private static String format(DetectionResult result) {
        return result.formatString != null ? result.formatString : result.keystoreEntries != null ? "Keystore" : "Unknown";
    }

    /** Only what the material has: a public key has no subject and no validity to leave blank. */
    private static String describe(DetectionResult result) {
        StringBuilder text = new StringBuilder("Format Detected: ").append(format(result));
        if (result.keystoreEntries != null) {
            return text.append("\nEntries: ").append(result.keystoreEntries.size()).toString();
        }
        if (result.algorithm != null) text.append("\nAlgorithm: ").append(result.algorithm);
        if (result.keySize > 0) text.append("\nKey Size: ").append(result.keySize).append(" bits");
        text.append("\nContains Private Key: ").append(result.hasPrivateKey ? (result.isEncrypted ? "Yes (Encrypted)" : "Yes") : "No");
        if (result.subject != null) text.append("\nSubject: ").append(result.subject);
        if (result.sha256Fingerprint != null) text.append("\nSHA-256 Fingerprint: ").append(result.sha256Fingerprint.replace(":", ""));
        if (result.notBefore != null && result.notAfter != null) {
            text.append("\nValid from: ").append(result.notBefore).append("\nValid until: ").append(result.notAfter);
        }
        return text.toString();
    }

    @FXML
    private void handleConvert(ActionEvent event) {
        if (InlineValidationSupport.incomplete(statusReporter, workbenchOutputArea, workbenchInputArea)) return;
        // Another key may have been pasted since: what is converted is what is on screen.
        if (lastParsedResult == null || !matchesLastParsedInput(workbenchInputArea.getText().trim())) {
            handleParse(null);
            if (lastParsedResult == null) return;
        }

        shelfOutputState = ShelfOutputState.NONE;

        String targetFormat = convertToCombo.getValue();
        char[] password = null;
        try {
            if (lastParsedResult.keystoreEntries != null) {
                // Keystore extraction
                KeyCertificateFormatService.KeystoreEntrySummary selected = keystoreTable.getSelectionModel().getSelectedItem();
                if (selected == null) {
                    if (statusReporter != null) statusReporter.showMissing("Please select an alias from the table first.");
                    return;
                }

                String storeType = lastParsedResult.type == KeyCertificateFormatService.FormatType.PKCS12 ? "PKCS12" :
                                   lastParsedResult.type == KeyCertificateFormatService.FormatType.JKS ? "JKS" :
                                   lastParsedResult.type == KeyCertificateFormatService.FormatType.BKS ? "BKS" : "PKCS12";

                if (!workbenchPasswordField.getText().isEmpty()) {
                    password = workbenchPasswordField.getText().toCharArray();
                }

                String converted = formatService.extractFromKeystore(
                        lastParsedResult.rawBytes,
                        storeType,
                        password,
                        selected.getAlias(),
                        targetFormat,
                        AppSettings.getInstance().getSecretVisibilityProfile());

                workbenchOutputArea.setText(converted);
                shelfOutputState = isShelfMaterialOutput(converted)
                        ? ShelfOutputState.CONVERTED_MATERIAL : ShelfOutputState.SUMMARY;

                // Do not leak alias data unnecessarily, but it is useful for history
                String safeOpDetail = "Extracted " + targetFormat + " for alias: " + selected.getAlias();

                List<OperationDetail> details = new ArrayList<>();
                if (targetFormat.contains("Private")) {
                    currentOutputClassification = OperationDetail.Classification.SECRET;
                    details.add(new OperationDetail("Export Private Key", safeOpDetail, OperationDetail.Classification.SECRET, false, null));
                } else {
                    currentOutputClassification = OperationDetail.Classification.PUBLIC;
                    details.add(new OperationDetail("Export Public Material", safeOpDetail, OperationDetail.Classification.PUBLIC, false, null));
                }

                OperationResult opRes = OperationResult.forOperation("Format Workbench: Keystore Export")
                    .input(new byte[0])
                    .output(new byte[0])
                    .details(details)
                    .status(safeOpDetail)
                    .build();

                if (statusReporter != null) {
                    statusReporter.publish(opRes);
                }

                return;
            }

            // Single item conversion
            if (lastParsedResult.type == KeyCertificateFormatService.FormatType.PKCS12) {
                password = workbenchPasswordField.getText().toCharArray();
                if ("PKCS12 Summary".equals(targetFormat)) {
                    String summary = formatService.getChainSummary(lastParsedResult.rawBytes, password);
                    workbenchOutputArea.setText(summary);
                    shelfOutputState = ShelfOutputState.SUMMARY;
                    currentOutputClassification = OperationDetail.Classification.PUBLIC;
                    publishResult("PKCS12 Chain Summary", summary);
                    return;
                } else {
                    throw new Exception("Use 'PKCS12 Summary' or explicitly load as Keystore to extract aliases.");
                }
            }

            if ("PKCS12 Summary".equals(targetFormat) || targetFormat.contains("Chain") || targetFormat.contains("Cert") || targetFormat.contains("Public") || targetFormat.contains("Private")) {
                throw new Exception("Target format " + targetFormat + " is only for Keystore extractions.");
            }

            String converted = formatService.convert(lastParsedResult, targetFormat, AppSettings.getInstance().getSecretVisibilityProfile());
            workbenchOutputArea.setText(converted);
            shelfOutputState = isShelfMaterialOutput(converted)
                    ? ShelfOutputState.CONVERTED_MATERIAL : ShelfOutputState.SUMMARY;
            currentOutputClassification = (lastParsedResult != null && lastParsedResult.hasPrivateKey) ? OperationDetail.Classification.SECRET : OperationDetail.Classification.PUBLIC;
            publishResult("Convert to " + targetFormat, converted);

        } catch (Exception e) {
            shelfOutputState = ShelfOutputState.ERROR;
            if (statusReporter != null) {
                statusReporter.showError("Conversion Error", e.getMessage());
            }
        } finally {
            if (password != null) {
                java.util.Arrays.fill(password, '\0');
            }
        }
    }

    @FXML
    private void handleValidate(ActionEvent event) {
        if (InlineValidationSupport.incomplete(statusReporter, workbenchOutputArea, workbenchInputArea, validationSecondaryInput)) return;
        if (lastParsedResult == null || !matchesLastParsedInput(workbenchInputArea.getText().trim())) handleParse(null);
        if (lastParsedResult == null) return;
        shelfOutputState = ShelfOutputState.VALIDATION;
        String secondaryStr = validationSecondaryInput.getText().trim();

        byte[] secondaryBytes = getRawBytes(secondaryStr);
        boolean isValid = formatService.validatePair(lastParsedResult.rawBytes, secondaryBytes);

        if (isValid) {
            workbenchOutputArea.setText(UiText.localize("VALID PAIR: The public key (or certificate) matches the private key."));
            publishResult("Validate Key Pair", "Valid Match");
            if (statusReporter != null) {
                statusReporter.updateStatus("Keys match successfully.");
            }
        } else {
            workbenchOutputArea.setText(UiText.localize("INVALID PAIR: The provided keys do not match, or could not be processed as a pair."));
            publishResult("Validate Key Pair", "Invalid / No Match");
            if (statusReporter != null) {
                statusReporter.showError("Validation", "Keys do NOT match or error parsing inputs.");
            }
        }
    }

    @FXML
    private void handleCopyOutput(ActionEvent event) {
        TextArea shown = workbenchResultCard == null ? workbenchOutputArea : workbenchResultCard.getOutput();
        String text = shown.getText();
        if (text == null || text.trim().isEmpty()) return;

        boolean isSecret = shown == workbenchOutputArea && (currentOutputClassification == OperationDetail.Classification.SECRET);
        if (isSecret) {
            com.cryptocarver.model.SecretVisibilityProfile vis = AppSettings.getInstance().getSecretVisibilityProfile();
            if (!AppSettings.isFullLab()) {
                if (statusReporter != null) {
                    statusReporter.showError("Security Policy", "Cannot copy SECRET material while environment is " + vis);
                }
                return;
            }
        }

        javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
        javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
        content.putString(workbenchResultCard == null ? text : workbenchResultCard.readable(text));
        clipboard.setContent(content);
        if (statusReporter != null) {
            statusReporter.updateStatus("Output copied to system clipboard");
        }
    }

    @FXML
    private void handleSendToShelf(ActionEvent event) {
        sendCurrentMaterialToShelf();
    }

    /** Shared by the Workbench button and the shell's global Add to Shelf action. */
    void sendCurrentMaterialToShelf() {
        ShelfResolution resolution = resolveShelfMaterial();
        if (resolution.material() == null) {
            if (statusReporter != null) statusReporter.updateStatus(resolution.blockedMessage());
            return;
        }

        ShelfMaterial material = resolution.material();
        if (material.privateMaterial()) {
            if (!AppSettings.isFullLab()) {
                if (statusReporter != null) {
                    statusReporter.updateStatus("Action blocked: private key material requires FULL_LAB.");
                }
                return;
            }
            try {
                ClipboardEntry sessionEntry = ClipboardShelfManager.getInstance().addSessionOnlyPrivateKey(
                        material.text(), "Key & Certificate Format Workbench", material.algorithm());
                if (sessionEntry == null) {
                    if (statusReporter != null) {
                        statusReporter.updateStatus("Action blocked: private key material requires FULL_LAB.");
                    }
                    return;
                }
                revealShelfEntry(sessionEntry);
                if (statusReporter != null) {
                    statusReporter.updateStatus("Added private key to Clipboard Shelf (session only).");
                }
            } catch (Exception e) {
                if (statusReporter != null) {
                    statusReporter.updateStatus("Action blocked: unable to add private key to Clipboard Shelf.");
                }
            }
            return;
        }

        try {
            ClipboardEntry entry = new ClipboardEntry(
                    "Public Key",
                    material.text(),
                    ClipboardEntry.Format.inferFormat(material.text()),
                    OperationDetail.Classification.PUBLIC,
                    "Key & Certificate Format Workbench",
                    material.algorithm());
            ClipboardShelfManager.getInstance().addEntry(entry);
            revealShelfEntry(entry);
            if (statusReporter != null) {
                statusReporter.updateStatus("Added public key material to Clipboard Shelf.");
            }
        } catch (Exception e) {
            if (statusReporter != null) {
                statusReporter.updateStatus("Action blocked: unable to add public key material to Clipboard Shelf.");
            }
        }
    }

    /** True only when the Workbench pane containing the detected material is visible. */
    boolean isShelfMaterialViewVisible() {
        if (workbenchInputArea == null) return false;
        for (javafx.scene.Node node = workbenchInputArea; node != null; node = node.getParent()) {
            if (!node.isVisible()) return false;
            if (node instanceof javafx.scene.control.TitledPane pane && !pane.isExpanded()) return false;
        }
        return true;
    }

    private ShelfResolution resolveShelfMaterial() {
        String currentInput = workbenchInputArea == null ? "" : workbenchInputArea.getText().trim();
        String currentOutput = workbenchOutputArea == null ? "" : workbenchOutputArea.getText().trim();

        if (shelfOutputState == ShelfOutputState.VALIDATION) {
            return ShelfResolution.blocked("Action blocked: validation results cannot be sent to Clipboard Shelf.");
        }
        if (shelfOutputState == ShelfOutputState.ERROR) {
            return ShelfResolution.blocked("Action blocked: conversion errors cannot be sent to Clipboard Shelf.");
        }
        if (shelfOutputState == ShelfOutputState.SUMMARY) {
            return ShelfResolution.blocked("Action blocked: summaries and keystore containers must be explicitly converted before sending to Clipboard Shelf.");
        }

        if (shelfOutputState == ShelfOutputState.CONVERTED_MATERIAL && !currentOutput.isEmpty()) {
            if (!matchesLastParsedInput(currentInput)) {
                return ShelfResolution.blocked("Action blocked: re-run Detect & Parse before sending the current material to Clipboard Shelf.");
            }
            ShelfMaterial converted = detectShelfMaterial(currentOutput);
            if (converted != null) return ShelfResolution.accepted(converted);
            return ShelfResolution.blocked("Action blocked: conversion did not produce complete key material.");
        }

        if (lastParsedResult == null || !matchesLastParsedInput(currentInput)) {
            return ShelfResolution.blocked("Action blocked: detect and parse valid key material before sending to Clipboard Shelf.");
        }
        if (isKeystoreResult(lastParsedResult)) {
            return ShelfResolution.blocked("Action blocked: keystore containers must be explicitly converted before sending to Clipboard Shelf.");
        }
        if (lastParsedResult.validationError != null || !isSupportedDirectResult(lastParsedResult)) {
            return ShelfResolution.blocked("Action blocked: no valid complete key material was detected.");
        }

        ShelfMaterial inputMaterial = detectShelfMaterial(currentInput, lastParsedResult);
        if (inputMaterial == null) {
            return ShelfResolution.blocked("Action blocked: material is incomplete or was not detected as a standalone key or certificate.");
        }
        return ShelfResolution.accepted(inputMaterial);
    }

    private boolean matchesLastParsedInput(String currentInput) {
        return currentInput != null && !currentInput.isEmpty()
                && lastParsedInput != null && lastParsedInput.equals(currentInput);
    }

    private boolean isKeystoreResult(DetectionResult result) {
        return result != null
                && (result.keystoreEntries != null
                || result.type == KeyCertificateFormatService.FormatType.JKS
                || result.type == KeyCertificateFormatService.FormatType.PKCS12
                || result.type == KeyCertificateFormatService.FormatType.BKS);
    }

    private boolean isSupportedDirectResult(DetectionResult result) {
        if (result == null || result.parsedObject == null || result.isEncrypted || isKeystoreResult(result)) {
            return false;
        }
        return isPrivateType(result.type) || isPublicType(result.type);
    }

    private ShelfMaterial detectShelfMaterial(String text) {
        try {
            DetectionResult detected = formatService.detect(getRawBytes(text.trim()), null);
            return detectShelfMaterial(text, detected);
        } catch (Exception ignored) {
            return null;
        }
    }

    private ShelfMaterial detectShelfMaterial(String text, DetectionResult detected) {
        if (text == null || text.isBlank() || isPrivateMaterialPlaceholder(text)
                || detected == null || detected.validationError != null
                || detected.parsedObject == null || isKeystoreResult(detected)) {
            return null;
        }
        if (isPrivateType(detected.type)) {
            if (!detected.hasPrivateKey || detected.isEncrypted) return null;
            if (detected.type == KeyCertificateFormatService.FormatType.PEM_PRIVATE_KEY
                    && !isCompletePrivateKeyMaterial(text)) return null;
            return new ShelfMaterial(text.trim(), true, detected.algorithm);
        }
        if (isPublicType(detected.type)) {
            return new ShelfMaterial(text.trim(), false, detected.algorithm);
        }
        return null;
    }

    private boolean isShelfMaterialOutput(String text) {
        return detectShelfMaterial(text) != null;
    }

    private boolean isPrivateType(KeyCertificateFormatService.FormatType type) {
        return type == KeyCertificateFormatService.FormatType.PEM_PRIVATE_KEY
                || type == KeyCertificateFormatService.FormatType.DER_PRIVATE_KEY
                || type == KeyCertificateFormatService.FormatType.JWK_PRIVATE;
    }

    private boolean isPublicType(KeyCertificateFormatService.FormatType type) {
        return type == KeyCertificateFormatService.FormatType.PEM_CERTIFICATE
                || type == KeyCertificateFormatService.FormatType.DER_CERTIFICATE
                || type == KeyCertificateFormatService.FormatType.PEM_PUBLIC_KEY
                || type == KeyCertificateFormatService.FormatType.DER_PUBLIC_KEY
                || type == KeyCertificateFormatService.FormatType.JWK_PUBLIC
                || type == KeyCertificateFormatService.FormatType.OPENSSH_PUBLIC_KEY;
    }

    private void revealShelfEntry(ClipboardEntry entry) {
        if (entry != null && statusReporter instanceof ModernMainController modern) {
            modern.revealShelfEntry(entry);
        }
    }

    private boolean isPrivateMaterialPlaceholder(String text) {
        if (text == null) return false;
        String normalized = text.toUpperCase(java.util.Locale.ROOT);
        return normalized.contains("PRIVATE KEY MATERIAL") && normalized.contains("NOT RECORDED");
    }

    private boolean isCompletePrivateKeyMaterial(String text) {
        if (text == null || isPrivateMaterialPlaceholder(text)) return false;
        String normalized = text.toUpperCase(java.util.Locale.ROOT);
        return normalized.contains("-----BEGIN ")
                && normalized.contains("PRIVATE KEY-----")
                && normalized.contains("-----END ")
                && normalized.contains("PRIVATE KEY-----");
    }

    private void publishResult(String operationSuffix, String output) {
        if (statusReporter != null) {
            String inputStr = workbenchInputArea.getText().trim();
            // Private-key material is never sent to history, inspector or
            // reports. FULL_LAB authorizes on-screen lab use, not recording.
            if (lastParsedResult != null && lastParsedResult.hasPrivateKey) {
                inputStr = "*** PRIVATE KEY INPUT — NOT RECORDED ***";
                if (currentOutputClassification == OperationDetail.Classification.SECRET
                        || (!operationSuffix.contains("Summary") && !operationSuffix.contains("Validate"))) {
                    output = "*** PRIVATE KEY MATERIAL — NOT RECORDED ***";
                }
            }

            List<OperationDetail> details = new ArrayList<>();
            details.add(new OperationDetail("Detected Format", lastParsedResult == null ? "Unknown" : format(lastParsedResult), OperationDetail.Classification.PUBLIC, false, null));
            details.add(new OperationDetail("Algorithm", lastParsedResult == null || lastParsedResult.algorithm == null ? "N/A" : lastParsedResult.algorithm, OperationDetail.Classification.PUBLIC, false, null));

            OperationResult result = OperationResult.forOperation("Format Workbench: " + operationSuffix)
                .input(inputStr.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .output(output.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .details(details)
                .status("Operation completed: " + operationSuffix)
                .build();
            statusReporter.publish(result);
        }
    }
}
