package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.BatchInputFormat;
import com.cryptocarver.crypto.icsf.BatchItem;
import com.cryptocarver.crypto.icsf.ExportProfile;
import com.cryptocarver.crypto.icsf.Finding;
import com.cryptocarver.crypto.icsf.FindingCode;
import com.cryptocarver.crypto.icsf.IcsfBatchAnalyzer;
import com.cryptocarver.crypto.icsf.IcsfBatchRenderer;
import com.cryptocarver.crypto.icsf.IcsfBatchReport;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfSamples;
import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.IcsfTokenReport;
import com.cryptocarver.crypto.icsf.InventoryColumn;
import com.cryptocarver.crypto.icsf.InventoryRow;
import com.cryptocarver.crypto.icsf.Origin;
import com.cryptocarver.crypto.icsf.Tr31Usage;
import com.cryptocarver.crypto.icsf.diff.IcsfInventorySnapshots;
import com.cryptocarver.service.I18nService;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The batch view of the ICSF / CCA analyser.
 *
 * <p>Four outputs on screen — statistics, findings, inventory and the report as it
 * is saved — plus the two files. Every value shown here is the single-token
 * analyser's own verdict, translated for display but never re-decided.</p>
 */
public final class IcsfBatchController {
    /** Held so the locale listener stays registered: I18nService keeps only a weak reference. */
    private java.util.function.Consumer<java.util.Locale> localeChangeListener;


    /** One line of the statistics table. */
    public record StatisticRow(String dimension, String value, String count, String percentage) { }

    /** One line of the findings table. */
    public record FindingRow(FindingCode code, String severity, String title, String count,
                             String tokens) { }

    @FXML private TitledPane icsfBatchPane;
    @FXML private VBox icsfBatchRoot;
    @FXML private ComboBox<Origin> icsfBatchOriginCombo;
    @FXML private ComboBox<BatchInputFormat> icsfBatchFormatCombo;
    @FXML private TextArea icsfBatchInputArea;
    @FXML private CheckBox icsfBatchLabelsCheck;
    @FXML private CheckBox icsfBatchDetailCheck;
    @FXML private ComboBox<ExportProfile> icsfBatchProfileCombo;
    @FXML private Button icsfBatchAnalyzeButton;
    @FXML private Button icsfBatchSaveTextButton;
    @FXML private Button icsfBatchSaveCsvButton;
    @FXML private Button icsfBatchSaveHistoryButton;
    @FXML private Button icsfBatchSaveSnapshotButton;
    @FXML private Button icsfBatchClearButton;
    @FXML private Button icsfBatchResetButton;
    @FXML private Button icsfBatchCancelButton;
    @FXML private ProgressIndicator icsfBatchProgress;
    @FXML private Label icsfBatchFeedbackLabel;
    @FXML private TabPane icsfBatchTabs;
    @FXML private VBox icsfBatchResults;
    @FXML private Tab icsfBatchInventoryTab;
    @FXML private Tab icsfBatchDetailTab;
    @FXML private Button icsfBatchOpenDetailButton;
    @FXML private Button icsfBatchBackToInventoryButton;
    @FXML private Label icsfBatchDetailPlaceholderLabel;
    @FXML private VBox icsfBatchDetailContent;
    @FXML private Label icsfBatchDetailTitleLabel;
    @FXML private Label icsfBatchDetailWarningLabel;
    @FXML private Label icsfBatchDetailFindingsLabel;
    @FXML private TableView<IcsfTokenController.SummaryRow> icsfBatchDetailSummaryTable;
    @FXML private TableColumn<IcsfTokenController.SummaryRow, String> icsfBatchDetailFieldColumn;
    @FXML private TableColumn<IcsfTokenController.SummaryRow, String> icsfBatchDetailValueColumn;
    @FXML private TableColumn<IcsfTokenController.SummaryRow, String> icsfBatchDetailDetailColumn;
    @FXML private IcsfDetailView icsfBatchDetailView;
    @FXML private TextArea icsfBatchDetailArea;

    @FXML private TableView<StatisticRow> icsfBatchStatisticsTable;
    @FXML private TableColumn<StatisticRow, String> icsfStatDimensionColumn;
    @FXML private TableColumn<StatisticRow, String> icsfStatValueColumn;
    @FXML private TableColumn<StatisticRow, String> icsfStatCountColumn;
    @FXML private TableColumn<StatisticRow, String> icsfStatPercentColumn;

    @FXML private TableView<FindingRow> icsfBatchFindingsTable;
    @FXML private TableColumn<FindingRow, String> icsfFindingSeverityColumn;
    @FXML private TableColumn<FindingRow, String> icsfFindingCodeColumn;
    @FXML private TableColumn<FindingRow, String> icsfFindingTitleColumn;
    @FXML private TableColumn<FindingRow, String> icsfFindingCountColumn;
    @FXML private TextArea icsfBatchFindingDetailArea;

    @FXML private TextField icsfBatchFilterField;
    @FXML private TableView<InventoryRow> icsfBatchInventoryTable;
    /** The usage somebody needs the keys to leave as, and what each token says to that. */
    @FXML private ComboBox<IcsfTr31Choice> icsfBatchTr31Combo;
    @FXML private CheckBox icsfBatchTr31HideCheck;
    @FXML private Label icsfBatchTr31CountLabel;
    @FXML private Label icsfBatchDetailTr31Label;
    private final TableColumn<InventoryRow, String> tr31AnswerColumn = new TableColumn<>();
    private final java.util.Map<InventoryRow, BatchItem> itemsByRow = new java.util.IdentityHashMap<>();
    @FXML private TextArea icsfBatchReportArea;

    private final ObservableList<StatisticRow> statisticRows = FXCollections.observableArrayList();
    private final ObservableList<FindingRow> findingRows = FXCollections.observableArrayList();
    private final ObservableList<InventoryRow> inventoryRows = FXCollections.observableArrayList();
    private FilteredList<InventoryRow> filteredInventory;
    private final ObservableList<IcsfTokenController.SummaryRow> detailRows =
            FXCollections.observableArrayList();
    /** The item whose detail is open; a view over the report, never a copy of its bytes. */
    private BatchItem detailItem;
    private WhenSeen detailRowsAgain;
    private final SimpleBooleanProperty busyFlag = new SimpleBooleanProperty(false);

    private IcsfBatchReport report;

    /** Bumped on every start and cancel: a result from an older generation is discarded. */
    private long generation;
    private Task<?> activeTask;
    private boolean activeIsAnalysis;
    private ExecutorService worker;
    private volatile boolean busy;
    /** Asked before a file with full tokens is written; replaced by tests. */
    private Supplier<Boolean> localDetailConfirmation = this::confirmLocalDetail;
    private StatusReporter statusReporter;
    private ModuleI18n.Binding i18nBinding;

    @FXML
    private void initialize() {
        PageExamples.addPart(icsfBatchInputArea, this::handleLoadSample);
        setUpCombos();
        setUpProfileCombo();
        updateLabelsText();
        icsfBatchLabelsCheck.disableProperty().bind(
                icsfBatchProfileCombo.valueProperty().isEqualTo(ExportProfile.LOCAL_DETAIL));
        setUpStatisticsTable();
        setUpFindingsTable();
        setUpInventoryTable();
        setUpDetailTab();
        // Until a batch is analysed there is nothing to read or to save.
        icsfBatchResults.visibleProperty().bind(icsfBatchReportArea.textProperty().isNotEmpty());
        icsfBatchResults.managedProperty().bind(icsfBatchResults.visibleProperty());

        i18nBinding = ModuleI18n.bind(icsfBatchPane, ModuleTextCatalog.icsf());
        detailRowsAgain = new WhenSeen(icsfBatchPane, this::showDetailRows);
        localeChangeListener = locale -> refreshLocalizedRuntimeText();
        I18nService.getInstance().addLocaleChangeListener(localeChangeListener);
    }

    private void setUpCombos() {
        icsfBatchOriginCombo.setItems(FXCollections.observableArrayList(Origin.values()));
        icsfBatchOriginCombo.setValue(Origin.INFER);
        icsfBatchOriginCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Origin origin) {
                return origin == null ? "" : t("icsf.origin." + origin.name(), origin.value());
            }
            @Override public Origin fromString(String value) {
                return Origin.INFER;
            }
        });

        icsfBatchFormatCombo.setItems(FXCollections.observableArrayList(BatchInputFormat.values()));
        icsfBatchFormatCombo.setValue(BatchInputFormat.AUTO);
        icsfBatchFormatCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(BatchInputFormat format) {
                return format == null ? "" : t("icsf.format." + format.name(), format.label());
            }
            @Override public BatchInputFormat fromString(String value) {
                return BatchInputFormat.AUTO;
            }
        });
    }

    private void setUpProfileCombo() {
        icsfBatchProfileCombo.setItems(FXCollections.observableArrayList(ExportProfile.values()));
        icsfBatchProfileCombo.setValue(ExportProfile.SHAREABLE_SUMMARY);
        icsfBatchProfileCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(ExportProfile profile) {
                if (profile == null) return "";
                return profile == ExportProfile.SHAREABLE_SUMMARY
                        ? t("icsf.batch.profileShareable", "Shareable summary (no tokens)")
                        : t("icsf.batch.profileLocal", "Local detail (full tokens)");
            }
            @Override public ExportProfile fromString(String value) {
                return ExportProfile.SHAREABLE_SUMMARY;
            }
        });
        // The per-token detail only exists in the local profile.
        icsfBatchDetailCheck.disableProperty().bind(
                icsfBatchProfileCombo.valueProperty().isNotEqualTo(ExportProfile.LOCAL_DETAIL));
    }

    private void setUpStatisticsTable() {
        icsfStatDimensionColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().dimension()));
        icsfStatValueColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().value()));
        icsfStatCountColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().count()));
        icsfStatPercentColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().percentage()));
        icsfBatchStatisticsTable.setItems(statisticRows);
        icsfBatchStatisticsTable.setPlaceholder(new Label(
                t("icsf.batch.noStatistics", "Analyze a batch to see its statistics.")));
    }

    private void setUpFindingsTable() {
        icsfFindingSeverityColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().severity()));
        icsfFindingCodeColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().code().code()));
        icsfFindingTitleColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().title()));
        icsfFindingCountColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().count()));
        icsfBatchFindingsTable.setItems(findingRows);
        icsfBatchFindingsTable.setPlaceholder(new Label(
                t("icsf.batch.noFindings", "Analyze a batch to see its findings.")));

        icsfBatchFindingsTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, selected) -> showFindingDetail(selected));
        icsfBatchFindingsTable.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                FindingRow selected = icsfBatchFindingsTable.getSelectionModel().getSelectedItem();
                if (selected != null) filterByFinding(selected.code());
            }
        });
    }

    private void setUpInventoryTable() {
        // Built from InventoryColumn so the table cannot drift from the model, and so a
        // column added to the core shows up here without editing the FXML.
        icsfBatchInventoryTable.getColumns().clear();
        for (InventoryColumn column : InventoryColumn.values()) {
            TableColumn<InventoryRow, String> tableColumn =
                    new TableColumn<>(IcsfTextResolver.column(column));
            tableColumn.setCellValueFactory(
                    data -> new ReadOnlyStringWrapper(data.getValue().display(column)));
            tableColumn.setPrefWidth(preferredWidth(column));
            tableColumn.setUserData(column);
            icsfBatchInventoryTable.getColumns().add(tableColumn);
        }
        icsfBatchInventoryTable.setRowFactory(table -> {
            TableRow<InventoryRow> tableRow = new TableRow<>();
            tableRow.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
                        && !tableRow.isEmpty()) {
                    handleOpenDetail();
                }
            });
            return tableRow;
        });
        icsfBatchInventoryTable.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                handleOpenDetail();
                event.consume();
            }
        });
        filteredInventory = new FilteredList<>(inventoryRows, row -> true);
        icsfBatchInventoryTable.setItems(filteredInventory);
        icsfBatchInventoryTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        icsfBatchInventoryTable.setPlaceholder(new Label(
                t("icsf.batch.noRows", "Analyze a batch to see its inventory.")));

        icsfBatchFilterField.textProperty().addListener(observable -> applyFilter());
        setUpTr31Choice();
    }

    private void setUpTr31Choice() {
        IcsfTr31Choice.setUp(icsfBatchTr31Combo, IcsfTr31Choice.ANY);
        tr31AnswerColumn.setPrefWidth(360);
        tr31AnswerColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(tr31Answer(data.getValue())));
        tr31AnswerColumn.setCellFactory(WrappedTextCell::new);
        icsfBatchTr31HideCheck.disableProperty().bind(Bindings.createBooleanBinding(
                () -> chosenUsage() == null, icsfBatchTr31Combo.valueProperty()));
        icsfBatchTr31HideCheck.selectedProperty().addListener(observable -> applyFilter());
        icsfBatchTr31Combo.valueProperty().addListener(observable -> showTr31Answers());
        for (Label label : new Label[]{icsfBatchTr31CountLabel, icsfBatchDetailTr31Label}) {
            label.visibleProperty().bind(label.textProperty().isNotEmpty());
            label.managedProperty().bind(label.visibleProperty());
        }
    }

    private Tr31Usage chosenUsage() {
        IcsfTr31Choice choice = icsfBatchTr31Combo.getValue();
        return choice == null ? null : choice.usage();
    }

    private boolean canLeaveAs(InventoryRow row, Tr31Usage usage) {
        BatchItem item = itemsByRow.get(row);
        return item != null && item.isOk() && item.result().tr31Export().allows(usage);
    }

    private String tr31Answer(InventoryRow row) {
        BatchItem item = itemsByRow.get(row);
        Tr31Usage usage = chosenUsage();
        if (item == null || !item.isOk() || usage == null) return InventoryRow.NONE;
        return resolve(item.result().tr31Export().shortAnswer(usage));
    }

    private void applyFilter() {
        String filter = icsfBatchFilterField.getText();
        Tr31Usage usage = icsfBatchTr31HideCheck.isSelected() ? chosenUsage() : null;
        filteredInventory.setPredicate(row -> row.matches(filter) && (usage == null || canLeaveAs(row, usage)));
    }

    /** Adds the column that answers for each token, and says how many can. */
    private void showTr31Answers() {
        Tr31Usage usage = chosenUsage();
        ObservableList<TableColumn<InventoryRow, ?>> columns = icsfBatchInventoryTable.getColumns();
        if (usage == null) {
            columns.remove(tr31AnswerColumn);
            icsfBatchTr31CountLabel.setText("");
        } else {
            tr31AnswerColumn.setText(t("icsf.batch.tr31Column", "Can it as {0}?", usage.code()));
            // Beside the label, where it can be read without scrolling the table.
            if (!columns.contains(tr31AnswerColumn)) columns.add(InventoryColumn.LABEL.ordinal() + 1, tr31AnswerColumn);
            long can = inventoryRows.stream().filter(row -> canLeaveAs(row, usage)).count();
            icsfBatchTr31CountLabel.setText(report == null ? ""
                    : t("icsf.batch.tr31Count", "{0} ({1}): {2} of {3} tokens can.", usage.code(),
                            resolve(usage.description()), can, report.analysed().size())
                    + " " + t("icsf.batch.tr31Needs", "It asks for {0}.", resolve(usage.requirement())));
        }
        applyFilter();
        icsfBatchInventoryTable.refresh();
        showDetailTr31();
    }

    private void showDetailTr31() {
        Tr31Usage usage = chosenUsage();
        icsfBatchDetailTr31Label.setText(usage == null || detailItem == null || !detailItem.isOk() ? ""
                : resolve(detailItem.result().tr31Export().answer(usage)));
    }

    private static String resolve(IcsfText text) {
        return IcsfMessages.resolve(text, I18nService.getInstance().getLocale());
    }

    private void setUpDetailTab() {
        icsfBatchDetailFieldColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().field()));
        icsfBatchDetailValueColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().value()));
        icsfBatchDetailDetailColumn.setCellValueFactory(
                data -> new ReadOnlyStringWrapper(data.getValue().detail()));
        icsfBatchDetailSummaryTable.setItems(detailRows);
        icsfBatchDetailContent.managedProperty().bind(icsfBatchDetailContent.visibleProperty());
        icsfBatchDetailPlaceholderLabel.visibleProperty()
                .bind(icsfBatchDetailContent.visibleProperty().not());
        icsfBatchDetailPlaceholderLabel.managedProperty()
                .bind(icsfBatchDetailPlaceholderLabel.visibleProperty());
        icsfBatchOpenDetailButton.disableProperty().bind(Bindings
                .size(icsfBatchInventoryTable.getSelectionModel().getSelectedItems()).isNotEqualTo(1)
                .or(busyFlag));
    }

    private static double preferredWidth(InventoryColumn column) {
        return switch (column) {
            case INDEX, BYTES, WARNINGS -> 60;
            case STATUS, TVV, MKVP -> 90;
            case LABEL, KEY_TYPE, MATERIAL, WRAPPING -> 130;
            case KEY_LENGTH, EFFECTIVE_STRENGTH, TR31_USAGES -> 180;
            case FINDINGS -> 320;
            default -> 150;
        };
    }

    public void setStatusReporter(StatusReporter reporter) {
        this.statusReporter = reporter;
    }

    /** Opens this pane, for navigation from the operation tree. */
    public void expand() {
        if (icsfBatchPane != null) icsfBatchPane.setExpanded(true);
    }

    /** The report currently on screen, or {@code null} before the first analysis. */
    public IcsfBatchReport report() {
        return report;
    }

    // =====================================================================
    // Actions
    // =====================================================================
    @FXML
    private void handleAnalyze() {
        if (busy) return;
        String text = icsfBatchInputArea.getText();
        if (text == null || text.isBlank()) {
            feedback(t("icsf.batch.noInput", "Paste the key tokens to analyse first."), true);
            return;
        }
        Origin origin = icsfBatchOriginCombo.getValue() == null
                ? Origin.INFER : icsfBatchOriginCombo.getValue();
        BatchInputFormat format = icsfBatchFormatCombo.getValue() == null
                ? BatchInputFormat.AUTO : icsfBatchFormatCombo.getValue();

        long run = ++generation;
        Task<IcsfBatchReport> task = new Task<>() {
            @Override protected IcsfBatchReport call() {
                return IcsfBatchAnalyzer.analyse(text, format, origin);
            }
        };
        task.setOnSucceeded(event -> {
            if (run != generation || activeTask != task) return; // stale or cancelled
            finishWork();
            report = task.getValue();
            clearDetail();
            showReport();
            String message = t("icsf.batch.analysed",
                    "{0} token(s) read: {1} analysed, {2} with errors, {3} finding code(s).",
                    report.total(), report.analysed().size(), report.failed().size(),
                    report.findings().size());
            feedback(message, !report.failed().isEmpty());
            if (statusReporter != null && !report.failed().isEmpty()) statusReporter.updateStatus(message);
        });
        task.setOnFailed(event -> {
            if (run != generation || activeTask != task) return;
            finishWork();
            feedback(t("icsf.batch.analyseFailed", "Could not analyse the batch: {0}",
                    String.valueOf(task.getException().getMessage())), true);
        });
        startWork(task, true, t("icsf.batch.analysing", "Analysing batch..."));
    }

    @FXML
    void handleCancel() {
        Task<?> task = activeTask;
        if (task == null) return;
        boolean wasAnalysis = activeIsAnalysis;
        generation++;            // whatever the task still produces is now stale
        task.cancel(true);
        finishWork();
        // The analyser has no cancellation points, so its thread may run on to the end;
        // abandon that thread rather than queue the next job behind it.
        if (worker != null) { worker.shutdownNow(); worker = null; }
        feedback(wasAnalysis ? t("icsf.batch.cancelled", "Analysis cancelled.")
                : t("icsf.batch.saveCancelled", "Save cancelled."), false);
    }

    private void startWork(Task<?> task, boolean analysis, String message) {
        activeTask = task;
        activeIsAnalysis = analysis;
        setBusy(true);
        feedback(message, false);
        if (worker == null) {
            worker = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "icsf-batch");
                thread.setDaemon(true);
                return thread;
            });
        }
        worker.execute(task);
    }

    private void finishWork() {
        activeTask = null;
        setBusy(false);
    }

    private void setBusy(boolean working) {
        busy = working;
        busyFlag.set(working);
        for (Button button : new Button[]{icsfBatchAnalyzeButton, icsfBatchSaveTextButton,
                icsfBatchSaveCsvButton, icsfBatchSaveHistoryButton, icsfBatchSaveSnapshotButton, icsfBatchClearButton,
                icsfBatchResetButton}) {
            if (button != null) button.setDisable(working);
        }
        if (icsfBatchProgress != null) {
            icsfBatchProgress.setVisible(working);
            icsfBatchProgress.setManaged(working);
        }
        if (icsfBatchCancelButton != null) {
            icsfBatchCancelButton.setVisible(working);
            icsfBatchCancelButton.setManaged(working);
            icsfBatchCancelButton.setDisable(!working);
        }
    }

    @FXML
    private void handleLoadFile() {
        if (busy) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("icsf.batch.loadTitle", "Load a file of key tokens"));
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(t("icsf.file.text", "Text report"), "*.txt", "*.hex", "*.*"));
        File source = chooser.showOpenDialog(window());
        if (source == null) return;
        try {
            icsfBatchInputArea.setText(Files.readString(source.toPath(), StandardCharsets.UTF_8));
            invalidateAnalysis();
            feedback(t("icsf.batch.loaded", "Loaded {0}.", source.getName()), false);
        } catch (Exception exception) {
            feedback(t("icsf.batch.loadFailed", "Could not read the file: {0}",
                    String.valueOf(exception.getMessage())), true);
        }
    }

    private void handleLoadSample() {
        icsfBatchInputArea.setText(IcsfSamples.batch(I18nService.getInstance().getLocale()));
        // The sample mixes labelled lines with a token in two host rows: only automatic
        // reading takes both, so a forced shape left over from earlier would misread it.
        icsfBatchFormatCombo.setValue(BatchInputFormat.AUTO);
        feedback(t("icsf.batch.sampleLoaded",
                "Example batch loaded: toy tokens, none of them a real key. Press Analyze batch."), false);
    }

    @FXML
    private void handleSaveText() {
        if (busy) return;
        if (report == null) {
            feedback(t("icsf.batch.nothingToSave", "Analyze a batch before saving."), true);
            return;
        }
        ExportProfile profile = selectedProfile();
        if (profile == ExportProfile.LOCAL_DETAIL && !localDetailConfirmation.get()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("icsf.batch.saveTextTitle", "Save the batch report"));
        chooser.setInitialFileName(profile == ExportProfile.SHAREABLE_SUMMARY
                ? (icsfBatchLabelsCheck.isSelected() ? "icsf-batch-labels.txt" : "icsf-batch-summary.txt") : "icsf-batch-detail.txt");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(t("icsf.file.text", "Text report"), "*.txt"));
        File target = chooser.showSaveDialog(window());
        if (target == null) return;
        export(target.toPath(), false, profile, icsfBatchDetailCheck.isSelected());
    }

    private record CsvSelection(List<InventoryColumn> columns, boolean token) {}

    private CsvSelection chooseColumns(ExportProfile profile) {
        Alert dialog = new Alert(Alert.AlertType.CONFIRMATION, "", ButtonType.OK, ButtonType.CANCEL);
        dialog.initOwner(window());
        dialog.setTitle(t("icsf.batch.saveCsvTitle", "Save the inventory"));
        dialog.setHeaderText(t("icsf.batch.columns", "Choose CSV columns"));
        var grid = new javafx.scene.layout.GridPane();
        grid.setHgap(20);
        grid.setVgap(6);
        var boxes = new java.util.LinkedHashMap<InventoryColumn, CheckBox>();
        for (InventoryColumn column : IcsfBatchRenderer.inventoryColumns(profile, icsfBatchLabelsCheck.isSelected())) {
            CheckBox box = new CheckBox(IcsfTextResolver.column(column));
            box.setSelected(true);
            grid.add(box, boxes.size() % 2, boxes.size() / 2);
            boxes.put(column, box);
        }
        CheckBox token = new CheckBox("Token (hex)");
        if (profile == ExportProfile.LOCAL_DETAIL) grid.add(token, 0, (boxes.size() + 1) / 2);
        Button toggle = new Button(t("icsf.batch.toggleColumns", "Select / clear all columns"));
        toggle.setOnAction(event -> {
            boolean select = boxes.values().stream().noneMatch(CheckBox::isSelected);
            boxes.values().forEach(box -> box.setSelected(select));
            token.setSelected(false);
        });
        grid.add(toggle, 0, (boxes.size() + 1) / 2 + 1, 2, 1);
        dialog.getDialogPane().setContent(grid);
        var ok = dialog.getDialogPane().lookupButton(ButtonType.OK);
        Runnable validate = () -> ok.setDisable(!token.isSelected()
                && boxes.values().stream().noneMatch(CheckBox::isSelected));
        boxes.values().forEach(box -> box.selectedProperty().addListener(obs -> validate.run()));
        token.selectedProperty().addListener(obs -> validate.run());
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return null;
        return new CsvSelection(boxes.keySet().stream().filter(c -> boxes.get(c).isSelected()).toList(),
                token.isSelected());
    }

    @FXML
    private void handleSaveCsv() {
        if (busy) return;
        if (report == null) {
            feedback(t("icsf.batch.nothingToSave", "Analyze a batch before saving."), true);
            return;
        }
        ExportProfile profile = selectedProfile();
        if (profile == ExportProfile.LOCAL_DETAIL && !localDetailConfirmation.get()) return;
        CsvSelection selection = chooseColumns(profile);
        if (selection == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("icsf.batch.saveCsvTitle", "Save the inventory"));
        chooser.setInitialFileName(profile == ExportProfile.SHAREABLE_SUMMARY
                ? (icsfBatchLabelsCheck.isSelected() ? "icsf-batch-labels.csv" : "icsf-batch-summary.csv") : "icsf-batch-detail.csv");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(t("icsf.file.csv", "CSV inventory"), "*.csv"));
        File target = chooser.showSaveDialog(window());
        if (target == null) return;
        export(target.toPath(), true, profile, false, selection);
    }

    /**
     * Saves the inventory snapshot the comparison pane reads. It holds inventory identifiers
     * (labels) and verdict codes, never tokens, so it needs no export profile or confirmation.
     */
    @FXML
    private void handleSaveSnapshot() {
        if (busy) return;
        if (report == null) {
            feedback(t("icsf.batch.nothingToSave", "Analyze a batch before saving."), true);
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("icsf.batch.saveSnapshotTitle", "Save the inventory snapshot"));
        chooser.setInitialFileName("icsf-inventory-snapshot.json");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(t("icsf.file.snapshot", "Inventory snapshot"), "*.json"));
        File target = chooser.showSaveDialog(window());
        if (target == null) return;
        exportSnapshot(target.toPath());
    }

    @FXML
    private void handleSaveHistory() {
        if (busy) return;
        if (report == null || report.analysed().isEmpty()) {
            feedback(t("icsf.batch.noHistory", "No successful analyses to export."), true);
            return;
        }
        ExportProfile profile = selectedProfile();
        if (profile == ExportProfile.LOCAL_DETAIL && !localDetailConfirmation.get()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("icsf.batch.saveHistory", "Save History (.json)…"));
        chooser.setInitialFileName("icsf-batch-history.json");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(com.cryptocarver.service.UiText.localize("JSON"), "*.json"));
        File target = chooser.showSaveDialog(window());
        if (target == null) return;
        IcsfBatchReport current = report;
        Locale locale = I18nService.getInstance().getLocale();
        exportJson(target.toPath(), () -> IcsfBatchHistory.render(current, profile, locale),
                t("icsf.batch.savedHistory", "History saved to {0}. Records: {1}. Errors skipped: {2}.",
                        target.getName(), current.analysed().size(), current.failed().size()));
    }

    /** Builds and writes the snapshot in the background, with the same atomic write as the rest. */
    void exportSnapshot(Path target) {
        if (busy || report == null) return;
        IcsfBatchReport current = report;
        exportJson(target, () -> IcsfInventorySnapshots.toJson(IcsfInventorySnapshots.fromReport(current)),
                t("icsf.batch.savedSnapshot", "Snapshot saved to {0}: it contains inventory "
                        + "identifiers, not tokens.", target.getFileName().toString()));
    }

    private void exportJson(Path target, Supplier<String> render, String success) {
        Task<Void> task = new Task<>() {
            @Override protected Void call() throws IOException {
                byte[] bytes = render.get().getBytes(StandardCharsets.UTF_8);
                if (isCancelled()) return null;
                writeAtomically(target, bytes, this::isCancelled);
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            if (activeTask != task) return;
            finishWork();
            feedback(success, false);
        });
        task.setOnFailed(event -> {
            if (activeTask != task) return;
            finishWork();
            feedback(t("icsf.batch.saveFailed", "Could not write the file: {0}",
                    String.valueOf(task.getException().getMessage())), true);
        });
        startWork(task, false, t("icsf.batch.saving", "Writing file..."));
    }

    private ExportProfile selectedProfile() {
        ExportProfile profile = icsfBatchProfileCombo.getValue();
        return profile == null ? ExportProfile.SHAREABLE_SUMMARY : profile;
    }

    private boolean confirmLocalDetail() {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                t("icsf.batch.confirmLocalText", "The local detail file contains the complete key "
                        + "tokens in hexadecimal. Handle it like the dump it came from and do not "
                        + "share it. Save it anyway?"),
                ButtonType.OK, ButtonType.CANCEL);
        alert.setTitle(t("icsf.batch.confirmLocalTitle", "Save with full tokens"));
        alert.setHeaderText(null);
        if (window() != null) alert.initOwner(window());
        return alert.showAndWait().filter(button -> button == ButtonType.OK).isPresent();
    }

    /**
     * Renders and writes in the background. The inputs are captured here, on the FX
     * thread, so the task never touches the scene graph or a report that may change.
     */
    void export(Path target, boolean csv, ExportProfile profile, boolean detail) {
        export(target, csv, profile, detail, null);
    }

    private void export(Path target, boolean csv, ExportProfile profile, boolean detail,
                        CsvSelection selection) {
        boolean labels = profile == ExportProfile.SHAREABLE_SUMMARY && icsfBatchLabelsCheck.isSelected();
        if (busy || report == null) return;
        IcsfBatchReport snapshot = report;
        Locale locale = I18nService.getInstance().getLocale();
        Task<Void> task = new Task<>() {
            @Override protected Void call() throws IOException {
                byte[] bytes = selection != null
                        ? IcsfBatchRenderer.inventoryCsv(snapshot, profile, labels, selection.columns(), selection.token())
                        : csv ? IcsfBatchRenderer.toCsvBytes(snapshot, profile)
                        : (labels ? IcsfBatchRenderer.labeledSummary(snapshot, locale)
                                : IcsfBatchRenderer.renderFull(snapshot, detail, locale, profile))
                                .getBytes(StandardCharsets.UTF_8);
                if (isCancelled()) return null;
                writeAtomically(target, bytes, this::isCancelled);
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            if (activeTask != task) return;
            finishWork();
            boolean shareable = profile == ExportProfile.SHAREABLE_SUMMARY;
            String name = target.getFileName().toString();
            // Say what the file contains, not just that it was written.
            if (selection != null || labels) {
                feedback(t("icsf.batch.savedSelection", "Saved {0}. Check sensitive fields before sharing.", name), false);
                return;
            }
            feedback(csv
                    ? (shareable
                        ? t("icsf.batch.savedCsvShareable", "Shareable inventory written to {0}. It "
                                + "carries verdict columns only, with no token bytes or labels; your "
                                + "classification rules still apply.", name)
                        : t("icsf.batch.savedCsv", "Inventory written to {0}. Every row carries its "
                                + "token in hexadecimal.", name))
                    : (shareable
                        ? t("icsf.batch.savedTextShareable", "Shareable summary written to {0}. It "
                                + "carries no token bytes or labels, but it is not an anonymisation: "
                                + "your classification rules still apply.", name)
                        : t("icsf.batch.savedText", "Report written to {0}. It carries the tokens in "
                                + "hexadecimal: handle it like the dump they came from.", name)),
                    false);
        });
        task.setOnFailed(event -> {
            if (activeTask != task) return;
            finishWork();
            feedback(t("icsf.batch.saveFailed", "Could not write the file: {0}",
                    String.valueOf(task.getException().getMessage())), true);
        });
        startWork(task, false, t("icsf.batch.saving", "Writing file..."));
    }

    /**
     * Writes next to the target and moves into place, so an interrupted or failed write
     * never leaves a partial file under the real name. The temporary file is always removed.
     */
    static void writeAtomically(Path target, byte[] bytes, Supplier<Boolean> cancelled)
            throws IOException {
        Path directory = target.toAbsolutePath().getParent();
        Path temporary = Files.createTempFile(directory, ".icsf-batch-", ".tmp");
        try {
            Files.write(temporary, bytes);
            if (cancelled.get() || Thread.currentThread().isInterrupted()) return;
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    @FXML
    private void handleClearFilter() {
        icsfBatchFilterField.clear();
        icsfBatchTr31Combo.setValue(IcsfTr31Choice.ANY);
        icsfBatchTr31HideCheck.setSelected(false);
    }

    /** Opens the full card of the selected inventory row; the inventory itself is left as is. */
    @FXML
    void handleOpenDetail() {
        if (busy || report == null) return;
        List<InventoryRow> selected = icsfBatchInventoryTable.getSelectionModel().getSelectedItems();
        if (selected.size() != 1) return;
        InventoryRow row = selected.get(0);
        BatchItem item = null;
        for (BatchItem candidate : report.items()) {
            if (candidate.row() == row) {
                item = candidate;
                break;
            }
        }
        if (item == null) return;
        showDetail(item);
        showDetailRows();
        icsfBatchTabs.getSelectionModel().select(icsfBatchDetailTab);
        feedback(t("icsf.batch.detailOpened", "Detail of {0} opened.", item.display()), false);
    }

    /** Returns to the inventory exactly as it was left: filter, selection and scroll untouched. */
    @FXML
    void handleBackToInventory() {
        icsfBatchTabs.getSelectionModel().select(icsfBatchInventoryTab);
        icsfBatchInventoryTable.requestFocus();
    }

    private void showDetail(BatchItem item) {
        detailItem = item;
        Locale locale = I18nService.getInstance().getLocale();
        int bytes = item.entry().data().length;
        String label = item.entry().label();
        icsfBatchDetailTitleLabel.setText(label.isEmpty()
                ? t("icsf.batch.detailTitleNoLabel", "#{0} — {1} bytes", item.entry().index(), bytes)
                : t("icsf.batch.detailTitle", "#{0} ({1}) — {2} bytes", item.entry().index(),
                        label, bytes));
        detailRows.setAll(IcsfSummaryRows.build(item.result(), locale));
        if (item.findings().isEmpty()) {
            icsfBatchDetailFindingsLabel.setText(t("icsf.batch.detailNoFindings",
                    "No findings for this token."));
        } else {
            String findings = item.findings().stream()
                    .map(Finding::code)
                    .map(code -> code.code() + " — " + IcsfTextResolver.findingTitle(code))
                    .collect(Collectors.joining("; "));
            icsfBatchDetailFindingsLabel.setText(
                    t("icsf.batch.detailFindings", "Findings for this token: {0}", findings));
        }
        if (item.entry().failedToRead() || item.result() == null) {
            icsfBatchDetailArea.setText(t("icsf.batch.detailReadError",
                    "This entry could not be read as a token: {0}", item.failureReason()));
        } else {
            icsfBatchDetailArea.setText(IcsfTokenReport.renderText(item.result(), report.origin(),
                    item.entry().data(), locale));
        }
        icsfBatchDetailArea.positionCaret(0);
        showDetailTr31();
        icsfBatchDetailContent.setVisible(true);
    }

    private void showDetailRows() {
        if (detailItem == null) return;
        boolean read = !detailItem.entry().failedToRead() && detailItem.result() != null;
        icsfBatchDetailView.show(!read ? List.of() : IcsfDetailRows.build(detailItem.result(), report.origin(),
                detailItem.entry().data(), I18nService.getInstance().getLocale()));
    }

    /** Empties the detail tab and returns to the inventory if the detail was showing. */
    private void clearDetail() {
        detailItem = null;
        detailRows.clear();
        icsfBatchDetailTitleLabel.setText("");
        icsfBatchDetailFindingsLabel.setText("");
        icsfBatchDetailTr31Label.setText("");
        icsfBatchDetailArea.clear();
        icsfBatchDetailView.show(List.of());
        icsfBatchDetailContent.setVisible(false);
        if (icsfBatchTabs.getSelectionModel().getSelectedItem() == icsfBatchDetailTab) {
            icsfBatchTabs.getSelectionModel().select(icsfBatchInventoryTab);
        }
    }

    @FXML
    private void handleClear() {
        if (busy) return;
        icsfBatchInputArea.clear();
        invalidateAnalysis();
        feedback(t("icsf.batch.cleared", "Batch analysis cleared."), false);
    }

    private void invalidateAnalysis() {
        clearDetail();
        icsfBatchReportArea.clear();
        icsfBatchFindingDetailArea.clear();
        icsfBatchFilterField.clear();
        statisticRows.clear();
        findingRows.clear();
        inventoryRows.clear();
        itemsByRow.clear();
        report = null;
        showTr31Answers();
    }

    @FXML
    private void handleReset() {
        if (busy) return;
        handleClear();
        handleClearFilter();
        icsfBatchProfileCombo.setValue(ExportProfile.SHAREABLE_SUMMARY);
        icsfBatchOriginCombo.setValue(Origin.INFER);
        icsfBatchFormatCombo.setValue(BatchInputFormat.AUTO);
        icsfBatchLabelsCheck.setSelected(false);
        icsfBatchDetailCheck.setSelected(true);
        feedback(t("icsf.batch.reset", "Defaults restored."), false);
    }

    // =====================================================================
    // Presentation
    // =====================================================================
    private void showReport() {
        statisticRows.clear();
        for (IcsfBatchReport.Group group : report.statistics()) {
            String dimension = IcsfTextResolver.dimension(group.dimension());
            for (IcsfBatchReport.Group.Value value : group.values()) {
                statisticRows.add(new StatisticRow(dimension,
                        IcsfTextResolver.value(group.dimension(), value.code()),
                        String.valueOf(value.count()),
                        String.format(java.util.Locale.ROOT, "%.1f%%", value.percentage())));
            }
        }

        String tr31 = t("icsf.batch.tr31Dimension", "Exportable in TR-31 as");
        for (IcsfBatchReport.Tr31Count count : report.tr31Usages()) {
            statisticRows.add(new StatisticRow(tr31,
                    count.usage().code() + " · " + resolve(count.usage().description()),
                    String.valueOf(count.count()),
                    String.format(java.util.Locale.ROOT, "%.1f%%", count.percentage())));
        }

        findingRows.clear();
        for (IcsfBatchReport.AggregatedFinding finding : report.findings()) {
            findingRows.add(new FindingRow(finding.code(),
                    IcsfTextResolver.severity(finding.code().severity()),
                    IcsfTextResolver.findingTitle(finding.code()),
                    String.valueOf(finding.count()),
                    finding.tokens().stream().map(index -> "#" + index)
                            .collect(Collectors.joining(", "))));
        }

        itemsByRow.clear();
        for (BatchItem item : report.items()) itemsByRow.put(item.row(), item);
        inventoryRows.setAll(report.rows());
        showTr31Answers();
        icsfBatchReportArea.setText(IcsfBatchRenderer.renderSummary(report,
                I18nService.getInstance().getLocale()));
        icsfBatchReportArea.positionCaret(0);
        icsfBatchFindingDetailArea.clear();
    }

    private void showFindingDetail(FindingRow selected) {
        if (selected == null || report == null) {
            icsfBatchFindingDetailArea.clear();
            return;
        }
        StringBuilder detail = new StringBuilder();
        detail.append(selected.code().code()).append("  [")
                .append(selected.severity()).append("]").append(System.lineSeparator());
        detail.append(IcsfTextResolver.findingTitle(selected.code())).append(System.lineSeparator())
                .append(System.lineSeparator());
        detail.append(IcsfTextResolver.findingDetail(selected.code())).append(System.lineSeparator())
                .append(System.lineSeparator());
        detail.append(t("icsf.batch.affectedTokens", "Tokens: {0}", selected.tokens()));

        report.findings().stream()
                .filter(finding -> finding.code() == selected.code())
                .findFirst()
                .ifPresent(finding -> {
                    if (finding.notes().isEmpty()) return;
                    detail.append(System.lineSeparator()).append(System.lineSeparator());
                    for (IcsfText note : finding.notes()) {
                        detail.append("  - ")
                                .append(IcsfMessages.resolve(note, I18nService.getInstance().getLocale()))
                                .append(System.lineSeparator());
                    }
                });

        icsfBatchFindingDetailArea.setText(detail.toString());
        icsfBatchFindingDetailArea.positionCaret(0);
    }

    /** Shows only the tokens that raised a given finding, and switches to the inventory. */
    void filterByFinding(FindingCode code) {
        icsfBatchFilterField.setText(code.code());
        if (icsfBatchTabs != null && icsfBatchInventoryTab != null) {
            icsfBatchTabs.getSelectionModel().select(icsfBatchInventoryTab);
        }
        feedback(t("icsf.batch.filteredBy", "Inventory filtered by {0}.", code.code()), false);
    }

    /** Reapplies the text this controller writes itself, which ModuleI18n cannot reach. */
    private void updateLabelsText() {
        icsfBatchLabelsCheck.setText(t("icsf.batch.labels", "Include confidential labels in TXT and CSV (local use)"));
    }

    private void refreshLocalizedRuntimeText() {
        updateLabelsText();
        if (icsfBatchInventoryTable == null) return;
        for (TableColumn<InventoryRow, ?> column : icsfBatchInventoryTable.getColumns()) {
            if (column.getUserData() instanceof InventoryColumn inventoryColumn) {
                column.setText(IcsfTextResolver.column(inventoryColumn));
            }
        }
        icsfBatchStatisticsTable.setPlaceholder(new Label(
                t("icsf.batch.noStatistics", "Analyze a batch to see its statistics.")));
        icsfBatchFindingsTable.setPlaceholder(new Label(
                t("icsf.batch.noFindings", "Analyze a batch to see its findings.")));
        icsfBatchInventoryTable.setPlaceholder(new Label(
                t("icsf.batch.noRows", "Analyze a batch to see its inventory.")));

        ExportProfile profile = icsfBatchProfileCombo.getValue();
        icsfBatchProfileCombo.setValue(null);
        icsfBatchProfileCombo.setValue(profile);
        Origin origin = icsfBatchOriginCombo.getValue();
        icsfBatchOriginCombo.setValue(null);
        icsfBatchOriginCombo.setValue(origin);
        BatchInputFormat format = icsfBatchFormatCombo.getValue();
        icsfBatchFormatCombo.setValue(null);
        icsfBatchFormatCombo.setValue(format);
        IcsfTr31Choice.refresh(icsfBatchTr31Combo);

        if (report != null) {
            showReport();
            if (detailItem != null) showDetail(detailItem);
            detailRowsAgain.run();
        }
    }

    private javafx.stage.Window window() {
        return icsfBatchRoot.getScene() == null ? null : icsfBatchRoot.getScene().getWindow();
    }

    private void feedback(String message, boolean problem) {
        // What went well is told by the status bar; the page only keeps what there is to solve.
        if (!problem && statusReporter != null) statusReporter.updateStatus(message);
        if (icsfBatchFeedbackLabel == null) return;
        icsfBatchFeedbackLabel.setText(message);
        icsfBatchFeedbackLabel.setVisible(problem || statusReporter == null);
        icsfBatchFeedbackLabel.setManaged(icsfBatchFeedbackLabel.isVisible());
        icsfBatchFeedbackLabel.getStyleClass().removeAll("error-text", "helper-text");
        icsfBatchFeedbackLabel.getStyleClass().add(problem ? "error-text" : "helper-text");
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

    /** For tests: whether an analysis or an export is in flight. */
    boolean isBusy() {
        return busy;
    }

    /** For tests: replaces the confirmation shown before a full-token file is saved. */
    void setLocalDetailConfirmation(Supplier<Boolean> confirmation) {
        this.localDetailConfirmation = confirmation;
    }

    /** For tests: the inventory rows currently visible through the filter. */
    List<InventoryRow> visibleInventory() {
        return List.copyOf(filteredInventory);
    }

    /** For tests: the item whose detail is open, or {@code null}. */
    BatchItem openDetailItem() {
        return detailItem;
    }

    /** For tests: the items behind the batch report. */
    List<BatchItem> items() {
        return report == null ? List.of() : report.items();
    }
}
