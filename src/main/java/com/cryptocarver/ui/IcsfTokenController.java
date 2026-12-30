package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.IcsfHex;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfSamples;
import com.cryptocarver.crypto.icsf.IcsfTokenParser;
import com.cryptocarver.crypto.icsf.IcsfTokenReport;
import com.cryptocarver.crypto.icsf.Origin;
import com.cryptocarver.crypto.icsf.ParseResult;
import com.cryptocarver.service.I18nService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The single-token view of the ICSF / CCA analyser.
 *
 * <p>A self-contained pane in the manner of the PKCS#11 profiles view: its own
 * FXML, its own controller and its own {@code icsf.*} text namespace, included
 * into the Keys module without adding anything to {@code KeysController}.</p>
 *
 * <p>These are CCA native key tokens, deliberately kept apart from the TR-31 key
 * block pane: the two are different formats and the verbs that handle them
 * (CSNBKEX / CSNBKIM versus TR-31 export/import) are different services.</p>
 */
public final class IcsfTokenController {
    /** Held so the locale listener stays registered: I18nService keeps only a weak reference. */
    private java.util.function.Consumer<java.util.Locale> localeChangeListener;


    /** One line of the summary card. */
    public record SummaryRow(String field, String value, String detail) { }

    /**
     * Anything past this is not a key token. Refusing it keeps a mistaken pick — a dump,
     * a disk image — from flooding the input area with megabytes of hexadecimal.
     */
    static final int MAX_TOKEN_FILE_BYTES = 64 * 1024;

    @FXML private TitledPane icsfTokenPane;
    @FXML private ResponsiveColumns icsfTokenRoot;
    @FXML private ComboBox<Origin> icsfTokenOriginCombo;
    @FXML private ComboBox<InputShape> icsfTokenFormatCombo;
    @FXML private TextArea icsfTokenInputArea;
    /** Named without "token": the history recipe treats any field so named as a secret. */
    @FXML private TextField icsfAnalysisLabelField;
    @FXML private Label icsfTokenFeedbackLabel;
    @FXML private TableView<SummaryRow> icsfTokenSummaryTable;
    @FXML private TableColumn<SummaryRow, String> icsfTokenSummaryFieldColumn;
    @FXML private TableColumn<SummaryRow, String> icsfTokenSummaryValueColumn;
    @FXML private TableColumn<SummaryRow, String> icsfTokenSummaryDetailColumn;
    @FXML private IcsfDetailView icsfTokenDetailView;
    @FXML private TextArea icsfTokenDetailArea;
    @FXML private Label icsfTokenSaveWarningLabel;
    /** What the token can leave as in a TR-31 block and, for whoever needs another usage, what it lacks. */
    @FXML private VBox icsfTr31Box;
    @FXML private Label icsfTr31EmptyLabel;
    @FXML private VBox icsfTr31Rows;
    private final ReportView tr31Rows = new ReportView();
    @FXML private ComboBox<IcsfTr31Choice> icsfTr31UsageCombo;
    @FXML private Label icsfTr31AnswerLabel;

    private final ObservableList<SummaryRow> summaryRows = FXCollections.observableArrayList();
    /** The input text the shown result was produced from, or null when nothing is shown. */
    private String analysedInput;
    /** The label the shown result was recorded under, so a new token does not inherit it. */
    private String analysedLabel;
    /** What is shown, to write it again when the language changes; null when nothing is. */
    private Analysed analysed;
    private WhenSeen resultAgain;
    private StatusReporter statusReporter;
    private ModuleI18n.Binding i18nBinding;

    private record Analysed(ParseResult result, Origin origin, byte[] token) { }

    /** How the pasted token is laid out. */
    public enum InputShape {
        /** Linear hexadecimal, with or without separators. */
        LINEAR,
        /** A host dump in two rows: high digits above, low digits below. */
        TWO_ROW
    }

    @FXML
    private void initialize() {
        PageExamples.addPart(icsfTokenInputArea, this::handleSampleAesFixed);
        icsfTokenOriginCombo.setItems(FXCollections.observableArrayList(Origin.values()));
        icsfTokenOriginCombo.setValue(Origin.INFER);
        icsfTokenOriginCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Origin origin) {
                return origin == null ? "" : t("icsf.origin." + origin.name(), origin.value());
            }
            @Override public Origin fromString(String value) {
                return Origin.INFER;
            }
        });

        icsfTokenFormatCombo.setItems(FXCollections.observableArrayList(InputShape.values()));
        icsfTokenFormatCombo.setValue(InputShape.LINEAR);
        icsfTokenFormatCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(InputShape shape) {
                return shape == null ? "" : t("icsf.shape." + shape.name(), shape.name());
            }
            @Override public InputShape fromString(String value) {
                return InputShape.LINEAR;
            }
        });

        icsfTokenSummaryFieldColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().field()));
        icsfTokenSummaryValueColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().value()));
        icsfTokenSummaryDetailColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().detail()));
        // In half a page the texts need more than one line; cut short, they would explain nothing.
        icsfTokenSummaryFieldColumn.setCellFactory(WrappedTextCell::new);
        icsfTokenSummaryValueColumn.setCellFactory(WrappedTextCell::new);
        icsfTokenSummaryDetailColumn.setCellFactory(WrappedTextCell::new);
        icsfTokenSummaryTable.setItems(summaryRows);
        // A result describes the text it was produced from. Once that text changes — edited,
        // replaced, or rewritten by a History reopen — the card and report no longer apply.
        icsfTokenInputArea.textProperty().addListener((observable, previous, current) -> {
            if (analysedInput == null || analysedInput.equals(current)) return;
            // A label still equal to the previous token's belongs to that token. One already
            // typed for the new token (label first, paste second) differs and is kept.
            if (analysedLabel != null && analysedLabel.equals(icsfAnalysisLabelField.getText())) {
                icsfAnalysisLabelField.clear();
            }
            clearResult();
        });
        // The handling warning sits beside Save and shows whenever there is a result to save.
        icsfTokenSaveWarningLabel.visibleProperty().bind(icsfTokenDetailArea.textProperty().isNotEmpty());
        icsfTokenSaveWarningLabel.managedProperty().bind(icsfTokenSaveWarningLabel.visibleProperty());
        icsfTokenSummaryTable.setPlaceholder(new Label(t("icsf.token.noAnalysis",
                "Paste a key token and press Analyze.")));

        IcsfTr31Choice.setUp(icsfTr31UsageCombo, IcsfTr31Choice.NONE);
        icsfTr31UsageCombo.valueProperty().addListener((observable, previous, current) -> showTr31Answer());
        icsfTr31Rows.getChildren().add(tr31Rows);
        icsfTr31Box.managedProperty().bind(icsfTr31Box.visibleProperty());
        icsfTr31EmptyLabel.visibleProperty().bind(icsfTr31Box.visibleProperty().not());
        icsfTr31EmptyLabel.managedProperty().bind(icsfTr31EmptyLabel.visibleProperty());

        // Binding the pane, not the inner box: ModuleI18n reaches the content through
        // TitledPane.getContent(), so one binding covers the title and everything below it.
        i18nBinding = ModuleI18n.bind(icsfTokenPane, ModuleTextCatalog.icsf());
        resultAgain = new WhenSeen(icsfTokenPane, () -> {
            if (analysed != null) showResult();
        });
        localeChangeListener = locale -> refreshLocalizedRuntimeText();
        I18nService.getInstance().addLocaleChangeListener(localeChangeListener);
    }

    public void setStatusReporter(StatusReporter reporter) {
        this.statusReporter = reporter;
    }

    /** Opens this pane, for navigation from the operation tree. */
    public void expand() {
        if (icsfTokenPane != null) icsfTokenPane.setExpanded(true);
    }

    // =====================================================================
    // Actions
    // =====================================================================
    @FXML
    private void handleAnalyze() {
        String raw = icsfTokenInputArea.getText();
        if (raw == null || raw.isBlank()) {
            String request = t("icsf.token.inputRequired", "Paste a key token first.");
            if (!InlineValidationSupport.missing(statusReporter, InlineValidationSupport.need(icsfTokenInputArea, request)) || statusReporter == null) feedback(request, true);
            return;
        }
        byte[] token;
        try {
            token = icsfTokenFormatCombo.getValue() == InputShape.TWO_ROW
                    ? IcsfHex.deinterleaveTwoRows(raw)
                    : IcsfHex.clean(raw);
        } catch (IllegalArgumentException exception) {
            clearResult();
            feedback(exception.getMessage(), true);
            if (statusReporter != null) statusReporter.showError("Operation Failed", exception.getMessage(), icsfTokenInputArea.getId());
            return;
        }

        Origin origin = icsfTokenOriginCombo.getValue() == null
                ? Origin.INFER : icsfTokenOriginCombo.getValue();
        ParseResult result = IcsfTokenParser.parse(token, origin);

        analysedInput = raw;
        analysed = new Analysed(result, origin, token);
        showResult();

        if (!result.isOk()) {
            feedback(result.error(), true);
            return;
        }
        String label = IcsfTokenPublication.effectiveLabel(icsfAnalysisLabelField.getText(), token, result);
        analysedLabel = icsfAnalysisLabelField.getText();
        String message = t("icsf.token.analysedLabelled", "Token analysed: {0}, {1} bytes, {2} warning(s). Saved to History as \"{3}\".",
                result.tokenFamily().code(), token.length, result.warnings().size(), label);
        feedback(message, false);
        if (statusReporter != null) {
            statusReporter.publish(IcsfTokenPublication.build(token, origin, result, message,
                    label, I18nService.getInstance().getLocale()));
        }
    }

    @FXML
    private void handleSaveReport() {
        String report = icsfTokenDetailArea.getText();
        if (report == null || report.isBlank()) {
            feedback(t("icsf.token.nothingToSave", "Analyze a token before saving the report."), true);
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("icsf.token.saveTitle", "Save key token analysis"));
        chooser.setInitialFileName("icsf-token-analysis.txt");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(t("icsf.file.text", "Text report"), "*.txt"));
        File target = chooser.showSaveDialog(icsfTokenRoot.getScene() == null
                ? null : icsfTokenRoot.getScene().getWindow());
        if (target == null) return;
        try {
            Files.writeString(target.toPath(), report, StandardCharsets.UTF_8);
            // The saved file carries the token in full, so say so rather than
            // reporting a bare success.
            feedback(t("icsf.token.saved",
                    "Report written to {0}. It carries the token in hexadecimal: handle it like the "
                            + "dump it came from.", target.getName()), false);
        } catch (Exception exception) {
            feedback(t("icsf.token.saveFailed", "Could not write the report: {0}",
                    String.valueOf(exception.getMessage())), true);
        }
    }

    @FXML
    private void handleClear() {
        icsfTokenInputArea.clear();
        icsfAnalysisLabelField.clear();
        clearResult();
        feedback(t("icsf.token.cleared", "Key token analyzer cleared."), false);
    }

    @FXML
    private void handleReset() {
        handleClear();
        icsfTokenOriginCombo.setValue(Origin.INFER);
        icsfTokenFormatCombo.setValue(InputShape.LINEAR);
        feedback(t("icsf.token.reset", "Defaults restored."), false);
    }

    @FXML
    private void handleLoadBinary() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("icsf.token.loadBinaryTitle", "Load a binary key token"));
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(t("icsf.file.binary", "Binary key token"),
                        "*.bin", "*.tok", "*.key", "*.dat"),
                new FileChooser.ExtensionFilter(t("icsf.file.all", "All files"), "*.*"));
        File source = chooser.showOpenDialog(icsfTokenRoot.getScene() == null
                ? null : icsfTokenRoot.getScene().getWindow());
        if (source != null) loadBinary(source.toPath());
    }

    /** Puts a binary token file into the input as hexadecimal. Kept apart from the dialog for tests. */
    void loadBinary(Path source) {
        String name = String.valueOf(source.getFileName());
        try {
            long size = Files.size(source);
            if (size > MAX_TOKEN_FILE_BYTES) {
                feedback(t("icsf.token.binaryTooLarge",
                        "{0} is {1} bytes, far more than any key token: it is not one.", name, size), true);
                return;
            }
            byte[] data = Files.readAllBytes(source);
            if (data.length == 0) {
                feedback(t("icsf.token.binaryEmpty", "{0} is empty: there is no token in it.", name), true);
                return;
            }
            showInput(IcsfHex.hex(data));
            // A new token: the file name is a better default label than the previous token's.
            icsfAnalysisLabelField.setText(name);
            feedback(t("icsf.token.loadedBinary", "Loaded {0} ({1} bytes). Press Analyze token.",
                    name, data.length), false);
        } catch (IOException exception) {
            feedback(t("icsf.token.loadBinaryFailed", "Could not read the file: {0}",
                    String.valueOf(exception.getMessage())), true);
        }
    }

    @FXML
    private void handleSampleAesFixed() {
        loadSample(IcsfSamples.aesFixed(), "AES fixed");
    }

    @FXML
    private void handleSampleVariableCipher() {
        loadSample(IcsfSamples.variableLengthCipher(), "AES CIPHER var-length");
    }

    @FXML
    private void handleSampleDesTriple() {
        loadSample(IcsfSamples.desTripleK1K2K1(), "3DES K1|K2|K1");
    }

    @FXML
    private void handleSamplePkaRsa() {
        loadSample(IcsfSamples.pkaRsa2048(), "PKA RSA 2048");
    }

    private void loadSample(byte[] token, String name) {
        showInput(IcsfHex.hex(token));
        icsfAnalysisLabelField.setText(name);
        feedback(t("icsf.token.sampleLoaded", "Example loaded: {0}. Press Analyze token.", name), false);
    }

    /** New input: always linear hex, and whatever was analysed before no longer describes it. */
    private void showInput(String hex) {
        icsfTokenFormatCombo.setValue(InputShape.LINEAR);
        icsfTokenInputArea.setText(hex);
        clearResult();
    }

    private void clearResult() {
        analysedInput = null;
        analysedLabel = null;
        summaryRows.clear();
        icsfTokenDetailArea.clear();
        icsfTokenDetailView.show(java.util.List.of());
        analysed = null;
        // The question was about the token that goes away.
        icsfTr31UsageCombo.setValue(IcsfTr31Choice.NONE);
        showTr31();
    }

    // =====================================================================
    // Presentation
    // =====================================================================
    private void showResult() {
        java.util.Locale locale = I18nService.getInstance().getLocale();
        summaryRows.setAll(IcsfSummaryRows.build(analysed.result(), locale));
        icsfTokenDetailArea.setText(IcsfTokenReport.renderText(analysed.result(), analysed.origin(), analysed.token(), locale));
        icsfTokenDetailArea.positionCaret(0);
        icsfTokenDetailView.show(IcsfDetailRows.build(analysed.result(), analysed.origin(), analysed.token(), locale));
        showTr31();
    }

    private void showTr31() {
        ParseResult result = analysed == null ? null : analysed.result();
        icsfTr31Box.setVisible(result != null && result.isOk());
        tr31Rows.show(IcsfDetailRows.tr31(result, I18nService.getInstance().getLocale()));
        showTr31Answer();
    }

    private void showTr31Answer() {
        com.cryptocarver.crypto.icsf.Tr31Export.Analysis tr31Export =
                analysed == null || !analysed.result().isOk() ? null : analysed.result().tr31Export();
        IcsfTr31Choice choice = icsfTr31UsageCombo.getValue();
        boolean asked = tr31Export != null && choice != null && choice.usage() != null;
        icsfTr31AnswerLabel.setText(!asked ? ""
                : IcsfMessages.resolve(tr31Export.answer(choice.usage()), I18nService.getInstance().getLocale()));
        icsfTr31AnswerLabel.getStyleClass().removeAll("report-good", "report-warning");
        if (asked) {
            icsfTr31AnswerLabel.getStyleClass().add(
                    tr31Export.allows(choice.usage()) ? "report-good" : "report-warning");
        }
    }

    /** Reapplies the text this controller writes itself, which ModuleI18n cannot reach. */
    private void refreshLocalizedRuntimeText() {
        if (icsfTokenSummaryTable == null) return;
        icsfTokenSummaryTable.setPlaceholder(new Label(t("icsf.token.noAnalysis",
                "Paste a key token and press Analyze.")));
        // Force the combo converters to run again against the new locale.
        Origin origin = icsfTokenOriginCombo.getValue();
        icsfTokenOriginCombo.setValue(null);
        icsfTokenOriginCombo.setValue(origin);
        InputShape shape = icsfTokenFormatCombo.getValue();
        icsfTokenFormatCombo.setValue(null);
        icsfTokenFormatCombo.setValue(shape);
        IcsfTr31Choice.refresh(icsfTr31UsageCombo);
        resultAgain.run();
    }

    private void feedback(String message, boolean problem) {
        // What went well is told by the status bar; the page only keeps what there is to solve.
        if (!problem && statusReporter != null) statusReporter.updateStatus(message);
        if (icsfTokenFeedbackLabel == null) return;
        icsfTokenFeedbackLabel.setText(message);
        icsfTokenFeedbackLabel.setVisible(problem || statusReporter == null);
        icsfTokenFeedbackLabel.setManaged(icsfTokenFeedbackLabel.isVisible());
        icsfTokenFeedbackLabel.getStyleClass().removeAll("error-text", "helper-text");
        icsfTokenFeedbackLabel.getStyleClass().add(problem ? "error-text" : "helper-text");
    }

    /** Bundle lookup with an English fallback, so a missing key never blanks the UI. */
    private static String t(String key, String fallback, Object... arguments) {
        try {
            I18nService i18n = I18nService.getInstance();
            if (i18n.getBundle() != null && i18n.getBundle().containsKey(key)) {
                return i18n.text(key, arguments);
            }
        } catch (RuntimeException ignored) {
            // No bundle yet (headless tests, early startup).
        }
        return arguments == null || arguments.length == 0
                ? fallback : java.text.MessageFormat.format(fallback, arguments);
    }
}
