package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.ExportProfile;
import com.cryptocarver.crypto.icsf.IcsfBatchAnalyzer;
import com.cryptocarver.crypto.icsf.IcsfBatchReport;
import com.cryptocarver.crypto.icsf.IcsfSamples;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.InventoryColumn;
import com.cryptocarver.crypto.icsf.diff.DiffKind;
import com.cryptocarver.crypto.icsf.diff.IcsfInventoryComparator;
import com.cryptocarver.crypto.icsf.diff.IcsfInventoryDiffRenderer;
import com.cryptocarver.crypto.icsf.diff.IcsfInventorySnapshot;
import com.cryptocarver.crypto.icsf.diff.IcsfInventorySnapshots;
import com.cryptocarver.crypto.icsf.diff.IcsfInventorySnapshots.ParsedSnapshot;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff.DiffEntry;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff.FieldChange;
import com.cryptocarver.crypto.icsf.diff.SnapshotFormatException;
import com.cryptocarver.service.I18nService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The before / after comparison of two ICSF inventory snapshots.
 *
 * <p>Every value shown is a canonical code decided by {@link IcsfInventoryComparator}; this class
 * only translates them for display. Loading, comparing and writing run off the FX thread, and a
 * generation counter discards whatever an older job produces after a newer one has started.</p>
 */
public final class IcsfInventoryCompareController {
    /** Held so the locale listener stays registered: I18nService keeps only a weak reference. */
    private java.util.function.Consumer<Locale> localeChangeListener;

    /** Which side of the comparison a snapshot belongs to. */
    enum Side { BEFORE, AFTER }

    /** A snapshot on one side, with where it came from. */
    private record Loaded(ParsedSnapshot parsed, String name) { }
    private record Sides(Loaded before, Loaded after) { }

    /** The category filter's choices; a {@code null} kind is "all". */
    private record KindChoice(DiffKind kind) { }

    @FXML private TitledPane icsfComparePane;
    @FXML private VBox icsfCompareRoot;
    @FXML private Button icsfCompareBeforeLoadButton;
    @FXML private Button icsfCompareBeforeBatchButton;
    @FXML private Button icsfCompareAfterLoadButton;
    @FXML private Button icsfCompareAfterBatchButton;
    @FXML private Label icsfCompareBeforeLabel;
    @FXML private Label icsfCompareAfterLabel;
    @FXML private Button icsfCompareRunButton;
    @FXML private Button icsfCompareSaveTextButton;
    @FXML private Button icsfCompareSaveCsvButton;
    @FXML private Button icsfCompareClearButton;
    @FXML private ProgressIndicator icsfCompareProgress;
    @FXML private ComboBox<ExportProfile> icsfCompareProfileCombo;
    @FXML private Label icsfCompareFeedbackLabel;
    @FXML private Label icsfCompareSummaryLabel;
    @FXML private javafx.scene.layout.VBox icsfCompareResults;
    @FXML private ComboBox<KindChoice> icsfCompareKindCombo;
    @FXML private TableView<DiffEntry> icsfCompareTable;
    @FXML private TableColumn<DiffEntry, String> icsfCompareKindColumn;
    @FXML private TableColumn<DiffEntry, String> icsfCompareIdColumn;
    @FXML private TableColumn<DiffEntry, String> icsfCompareChangedColumn;
    @FXML private TableColumn<DiffEntry, String> icsfComparePriorityColumn;
    @FXML private TextArea icsfCompareDetailArea;
    @FXML private ListView<String> icsfCompareWarningsList;

    private final ObservableList<DiffEntry> rows = FXCollections.observableArrayList();
    private FilteredList<DiffEntry> filteredRows;

    private Loaded before;
    private Loaded after;
    private InventoryDiff diff;

    /** Bumped on every start and clear: a result from an older generation is discarded. */
    private long generation;
    private Task<?> activeTask;
    private ExecutorService worker;
    private volatile boolean busy;
    private Supplier<IcsfBatchReport> batchReport = () -> null;
    /** Asked before a file with inventory ids is written; replaced by tests. */
    private Supplier<Boolean> localDetailConfirmation = this::confirmLocalDetail;
    private StatusReporter statusReporter;
    private ModuleI18n.Binding i18nBinding;

    @FXML
    private void initialize() {
        setUpProfileCombo();
        setUpKindFilter();
        setUpTable();
        showEmpty();
        PageExamples.addPart(icsfCompareRoot, this::loadExample);
        PageUndo.remember(icsfCompareRoot, () -> new Sides(before, after), sides -> {
            generation++;
            setSide(Side.BEFORE, sides.before());
            setSide(Side.AFTER, sides.after());
        });
        // Until two inventories are compared there is nothing to read or to save.
        icsfCompareResults.visibleProperty().bind(icsfCompareSummaryLabel.textProperty().isNotEmpty());
        icsfCompareResults.managedProperty().bind(icsfCompareResults.visibleProperty());

        i18nBinding = ModuleI18n.bind(icsfComparePane, ModuleTextCatalog.icsf());
        localeChangeListener = locale -> refreshLocalizedRuntimeText();
        I18nService.getInstance().addLocaleChangeListener(localeChangeListener);
    }

    // =====================================================================
    // Wiring
    // =====================================================================
    public void setStatusReporter(StatusReporter reporter) {
        this.statusReporter = reporter;
    }

    /** Where "Use current batch" reads from: the batch pane's current report, or {@code null}. */
    public void setBatchReportSupplier(Supplier<IcsfBatchReport> supplier) {
        this.batchReport = supplier == null ? () -> null : supplier;
    }

    /** Opens this pane, for navigation from the operation tree. */
    public void expand() {
        if (icsfComparePane != null) icsfComparePane.setExpanded(true);
    }

    // =====================================================================
    // Setup
    // =====================================================================
    private void setUpProfileCombo() {
        icsfCompareProfileCombo.setItems(FXCollections.observableArrayList(ExportProfile.values()));
        icsfCompareProfileCombo.setValue(ExportProfile.SHAREABLE_SUMMARY);
        icsfCompareProfileCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(ExportProfile profile) {
                if (profile == null) return "";
                return profile == ExportProfile.SHAREABLE_SUMMARY
                        ? t("icsf.compare.profileShareable", "Shareable summary (counts only)")
                        : t("icsf.compare.profileLocal", "Local detail (ids and values)");
            }
            @Override public ExportProfile fromString(String value) {
                return ExportProfile.SHAREABLE_SUMMARY;
            }
        });
    }

    private void setUpKindFilter() {
        List<KindChoice> choices = new ArrayList<>();
        choices.add(new KindChoice(null));
        for (DiffKind kind : DiffKind.values()) choices.add(new KindChoice(kind));
        icsfCompareKindCombo.setItems(FXCollections.observableArrayList(choices));
        icsfCompareKindCombo.setValue(choices.get(0));
        icsfCompareKindCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(KindChoice choice) {
                if (choice == null) return "";
                return choice.kind() == null ? t("icsf.compare.all", "All")
                        : IcsfInventoryDiffRenderer.kindLabel(choice.kind(), locale());
            }
            @Override public KindChoice fromString(String value) {
                return new KindChoice(null);
            }
        });
        icsfCompareKindCombo.valueProperty().addListener((observable, previous, choice) -> applyFilter());
    }

    private void setUpTable() {
        icsfCompareKindColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(
                IcsfInventoryDiffRenderer.kindLabel(data.getValue().kind(), locale())));
        icsfCompareIdColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(
                data.getValue().id().isEmpty()
                        ? t("icsf.compare.detailNoId", "(no id)") : data.getValue().id()));
        icsfCompareChangedColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(
                data.getValue().changes().stream()
                        .map(change -> IcsfTextResolver.column(change.column()))
                        .collect(Collectors.joining(", "))));
        icsfComparePriorityColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(
                data.getValue().priority() ? t("icsf.compare.priorityYes", "Yes") : ""));

        filteredRows = new FilteredList<>(rows, row -> true);
        icsfCompareTable.setItems(filteredRows);
        icsfCompareTable.setPlaceholder(new Label(
                t("icsf.compare.placeholder", "Compare two snapshots to see the result.")));
        icsfCompareTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, selected) -> showDetail(selected));
    }

    private void applyFilter() {
        KindChoice choice = icsfCompareKindCombo.getValue();
        DiffKind kind = choice == null ? null : choice.kind();
        filteredRows.setPredicate(row -> kind == null || row.kind() == kind);
    }

    // =====================================================================
    // Loading the two sides
    // =====================================================================
    @FXML private void handleLoadBefore() { chooseSnapshot(Side.BEFORE); }

    @FXML private void handleLoadAfter() { chooseSnapshot(Side.AFTER); }

    @FXML private void handleBatchBefore() { useCurrentBatch(Side.BEFORE); }

    @FXML private void handleBatchAfter() { useCurrentBatch(Side.AFTER); }

    private void chooseSnapshot(Side side) {
        if (busy) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("icsf.compare.loadTitle", "Load an inventory snapshot"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                t("icsf.file.snapshot", "Inventory snapshot"), "*.json"));
        File source = chooser.showOpenDialog(window());
        if (source != null) loadSnapshot(side, source.toPath());
    }

    /** Reads and parses a snapshot file in the background, then puts it on the given side. */
    void loadSnapshot(Side side, Path source) {
        if (busy) return;
        long run = ++generation;
        Task<Loaded> task = new Task<>() {
            @Override protected Loaded call() throws IOException {
                String json = Files.readString(source, StandardCharsets.UTF_8);
                return new Loaded(IcsfInventorySnapshots.parse(json), source.getFileName().toString());
            }
        };
        task.setOnSucceeded(event -> {
            if (run != generation || activeTask != task) return;
            finishWork();
            Loaded loaded = task.getValue();
            setSide(side, loaded);
            feedback(t("icsf.compare.loadedFeedback", "Snapshot loaded: {0}. {1} warning(s).",
                    loaded.name(), loaded.parsed().warnings().size()),
                    !loaded.parsed().warnings().isEmpty());
        });
        task.setOnFailed(event -> {
            if (run != generation || activeTask != task) return;
            finishWork();
            feedback(t("icsf.compare.loadFailed", "Could not load the snapshot: {0}",
                    reason(task.getException())), true);
        });
        startWork(task, t("icsf.compare.loading", "Reading snapshot..."));
    }

    /** Takes the batch pane's current report as the snapshot of one side. */
    void useCurrentBatch(Side side) {
        if (busy) return;
        IcsfBatchReport report = batchReport.get();
        if (report == null) {
            feedback(t("icsf.compare.noBatch",
                    "There is no analysed batch yet: analyse one in the batch pane first."), true);
            return;
        }
        setSide(side, new Loaded(new ParsedSnapshot(IcsfInventorySnapshots.fromReport(report), List.of()),
                t("icsf.compare.batchName", "current batch")));
        feedback(t("icsf.compare.loadedFeedback", "Snapshot loaded: {0}. {1} warning(s).",
                t("icsf.compare.batchName", "current batch"), 0), false);
    }

    /** The sample batch twice: in the second one a key is missing, another is new and a third has changed. */
    private void loadExample() {
        if (busy) return;
        List<String> entries = IcsfSamples.batch(I18nService.getInstance().getLocale()).lines()
                .filter(line -> line.startsWith("EJ.")).toList();
        String gone = entries.get(1);
        String changed = entries.get(2);
        String added = entries.get(3);
        String afterwards = changed.substring(0, changed.indexOf('|')) + added.substring(added.indexOf('|'));
        setSide(Side.BEFORE, example(entries.stream().filter(line -> !line.equals(added)).toList(), "icsf.compare.before"));
        setSide(Side.AFTER, example(entries.stream().filter(line -> !line.equals(gone))
                .map(line -> line.equals(changed) ? afterwards : line).toList(), "icsf.compare.after"));
    }

    private Loaded example(List<String> entries, String moment) {
        IcsfBatchReport report = IcsfBatchAnalyzer.analyse(String.join("\n", entries));
        return new Loaded(new ParsedSnapshot(IcsfInventorySnapshots.fromReport(report), List.of()),
                t("icsf.compare.exampleName", "example") + " · " + t(moment, moment));
    }

    private void setSide(Side side, Loaded loaded) {
        if (side == Side.BEFORE) before = loaded; else after = loaded;
        clearResult();
        showSides();
    }

    // =====================================================================
    // Comparing
    // =====================================================================
    @FXML
    void handleCompare() {
        if (busy) return;
        if (before == null || after == null) {
            String request = t("icsf.compare.needBoth", "Load or select both snapshots first.");
            if (statusReporter == null) feedback(request, true);
            else statusReporter.showError(new UserFacingError("Validation Error", request, request));
            return;
        }
        Loaded left = before;
        Loaded right = after;
        long run = ++generation;
        Task<InventoryDiff> task = new Task<>() {
            @Override protected InventoryDiff call() {
                List<IcsfText> inherited = new ArrayList<>(left.parsed().warnings());
                inherited.addAll(right.parsed().warnings());
                return IcsfInventoryComparator.compare(left.parsed().snapshot(),
                        right.parsed().snapshot(), inherited);
            }
        };
        task.setOnSucceeded(event -> {
            if (run != generation || activeTask != task) return;
            finishWork();
            diff = task.getValue();
            showDiff();
            String message = t("icsf.compare.done",
                    "Compared {0} before and {1} after. Added: {2} · removed: {3} · changed: {4} · "
                            + "unchanged: {5} · ambiguous: {6} · unreadable: {7}.",
                    diff.beforeTotal(), diff.afterTotal(), diff.count(DiffKind.ADDED),
                    diff.count(DiffKind.REMOVED), diff.count(DiffKind.CHANGED),
                    diff.count(DiffKind.UNCHANGED), diff.count(DiffKind.AMBIGUOUS),
                    diff.count(DiffKind.UNREADABLE));
            feedback(message, !diff.warnings().isEmpty());
            if (statusReporter != null && !diff.warnings().isEmpty()) statusReporter.updateStatus(message);
        });
        task.setOnFailed(event -> {
            if (run != generation || activeTask != task) return;
            finishWork();
            feedback(t("icsf.compare.failed", "Could not compare the snapshots: {0}",
                    reason(task.getException())), true);
        });
        startWork(task, t("icsf.compare.comparing", "Comparing..."));
    }

    @FXML
    private void handleClear() {
        if (busy) return;
        generation++;
        before = null;
        after = null;
        clearResult();
        showSides();
        feedback(t("icsf.compare.cleared", "Comparison cleared."), false);
    }

    private void clearResult() {
        diff = null;
        rows.clear();
        icsfCompareDetailArea.clear();
        icsfCompareSummaryLabel.setText("");
        icsfCompareWarningsList.getItems().clear();
    }

    // =====================================================================
    // Export
    // =====================================================================
    @FXML
    private void handleSaveText() {
        saveWithChooser(false);
    }

    @FXML
    private void handleSaveCsv() {
        saveWithChooser(true);
    }

    private void saveWithChooser(boolean csv) {
        if (busy) return;
        if (diff == null) {
            feedback(t("icsf.compare.nothingToSave", "Compare two snapshots before saving."), true);
            return;
        }
        ExportProfile profile = selectedProfile();
        if (profile == ExportProfile.LOCAL_DETAIL && !localDetailConfirmation.get()) return;
        FileChooser chooser = new FileChooser();
        boolean shareable = profile == ExportProfile.SHAREABLE_SUMMARY;
        chooser.setTitle(csv ? t("icsf.compare.saveCsvTitle", "Save the comparison result")
                : t("icsf.compare.saveTextTitle", "Save the comparison report"));
        chooser.setInitialFileName("icsf-comparison-" + (shareable ? "summary" : "detail")
                + (csv ? ".csv" : ".txt"));
        chooser.getExtensionFilters().add(csv
                ? new FileChooser.ExtensionFilter(t("icsf.file.csv", "CSV inventory"), "*.csv")
                : new FileChooser.ExtensionFilter(t("icsf.file.text", "Text report"), "*.txt"));
        File target = chooser.showSaveDialog(window());
        if (target != null) export(target.toPath(), csv, profile);
    }

    private ExportProfile selectedProfile() {
        ExportProfile profile = icsfCompareProfileCombo.getValue();
        return profile == null ? ExportProfile.SHAREABLE_SUMMARY : profile;
    }

    private boolean confirmLocalDetail() {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                t("icsf.compare.confirmLocalText", "The local detail file contains the inventory ids "
                        + "and every verdict before and after. Handle it like the inventory it came "
                        + "from and do not share it. Save it anyway?"),
                ButtonType.OK, ButtonType.CANCEL);
        alert.setTitle(t("icsf.compare.confirmLocalTitle", "Save with inventory ids"));
        alert.setHeaderText(null);
        if (window() != null) alert.initOwner(window());
        return alert.showAndWait().filter(button -> button == ButtonType.OK).isPresent();
    }

    /** Renders and writes in the background; the result is captured here, on the FX thread. */
    void export(Path target, boolean csv, ExportProfile profile) {
        if (busy || diff == null) return;
        InventoryDiff result = diff;
        Locale locale = locale();
        long run = ++generation;
        Task<Void> task = new Task<>() {
            @Override protected Void call() throws IOException {
                byte[] bytes = csv ? IcsfInventoryDiffRenderer.toCsvBytes(result, profile)
                        : IcsfInventoryDiffRenderer.renderText(result, locale, profile)
                                .getBytes(StandardCharsets.UTF_8);
                if (isCancelled()) return null;
                IcsfBatchController.writeAtomically(target, bytes, this::isCancelled);
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            if (run != generation || activeTask != task) return;
            finishWork();
            String name = target.getFileName().toString();
            feedback(profile == ExportProfile.SHAREABLE_SUMMARY
                    ? t("icsf.compare.savedShareable", "Shareable summary written to {0}. It carries "
                            + "counts only, with no ids; it is not an anonymisation: your "
                            + "classification rules still apply.", name)
                    : t("icsf.compare.savedLocal", "Detail written to {0}. It carries inventory ids "
                            + "and every verdict before and after: handle it with the same care as "
                            + "the inventory.", name), false);
        });
        task.setOnFailed(event -> {
            if (run != generation || activeTask != task) return;
            finishWork();
            feedback(t("icsf.compare.saveFailed", "Could not write the file: {0}",
                    reason(task.getException())), true);
        });
        startWork(task, t("icsf.compare.saving", "Writing file..."));
    }

    // =====================================================================
    // Background work
    // =====================================================================
    private void startWork(Task<?> task, String message) {
        activeTask = task;
        setBusy(true);
        feedback(message, false);
        if (worker == null) {
            worker = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "icsf-compare");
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
        for (Button button : new Button[]{icsfCompareBeforeLoadButton, icsfCompareBeforeBatchButton,
                icsfCompareAfterLoadButton, icsfCompareAfterBatchButton, icsfCompareRunButton,
                icsfCompareSaveTextButton, icsfCompareSaveCsvButton, icsfCompareClearButton}) {
            if (button != null) button.setDisable(working);
        }
        if (icsfCompareProgress != null) {
            icsfCompareProgress.setVisible(working);
            icsfCompareProgress.setManaged(working);
        }
    }

    // =====================================================================
    // Presentation
    // =====================================================================
    private void showEmpty() {
        showSides();
        icsfCompareSummaryLabel.setText("");
    }

    private void showSides() {
        icsfCompareBeforeLabel.setText(describe(before));
        icsfCompareAfterLabel.setText(describe(after));
    }

    private String describe(Loaded loaded) {
        if (loaded == null) return t("icsf.compare.empty", "Nothing loaded.");
        IcsfInventorySnapshot snapshot = loaded.parsed().snapshot();
        return t("icsf.compare.loadedInfo", "{0} — {1} entries — generated {2}", loaded.name(),
                snapshot.entries().size(), snapshot.generated().isEmpty() ? "?" : snapshot.generated());
    }

    private void showDiff() {
        rows.setAll(diff.entries());
        icsfCompareSummaryLabel.setText(summaryLine());
        List<String> warnings = new ArrayList<>();
        for (IcsfText warning : diff.warnings()) warnings.add(IcsfMessages.resolve(warning, locale()));
        if (warnings.isEmpty()) warnings.add(t("icsf.compare.noWarnings", "No warnings."));
        icsfCompareWarningsList.getItems().setAll(warnings);
        icsfCompareDetailArea.clear();
    }

    private String summaryLine() {
        List<String> parts = new ArrayList<>();
        for (DiffKind kind : DiffKind.values()) {
            parts.add(IcsfInventoryDiffRenderer.kindLabel(kind, locale()) + ": " + diff.count(kind));
        }
        return String.join("   |   ", parts);
    }

    private void showDetail(DiffEntry entry) {
        if (entry == null) {
            icsfCompareDetailArea.clear();
            return;
        }
        String eol = System.lineSeparator();
        StringBuilder text = new StringBuilder();
        text.append(t("icsf.compare.detailKind", "Category: {0}",
                IcsfInventoryDiffRenderer.kindLabel(entry.kind(), locale()))).append(eol);
        text.append(t("icsf.compare.detailId", "Id: {0}", entry.id().isEmpty()
                ? t("icsf.compare.detailNoId", "(no id)") : entry.id())).append(eol);
        if (entry.priority()) {
            text.append(t("icsf.compare.detailPriority", "Priority: worth looking at first."))
                    .append(eol);
        }
        text.append(eol);
        for (FieldChange change : entry.changes()) {
            text.append(t("icsf.compare.detailChange", "{0}: {1} → {2}",
                    IcsfTextResolver.column(change.column()),
                    display(change.column(), change.before()),
                    display(change.column(), change.after()))).append(eol);
        }
        if (entry.changes().isEmpty()) {
            appendFields(text, entry.before() != null ? entry.before() : entry.after(), eol);
        }
        for (IcsfText note : entry.notes()) {
            text.append(eol).append(IcsfMessages.resolve(note, locale())).append(eol);
        }
        icsfCompareDetailArea.setText(text.toString());
        icsfCompareDetailArea.positionCaret(0);
    }

    private void appendFields(StringBuilder text, IcsfInventorySnapshot.Entry entry, String eol) {
        if (entry == null) return;
        for (InventoryColumn column : IcsfInventorySnapshot.COLUMNS) {
            text.append(IcsfTextResolver.column(column)).append(": ")
                    .append(display(column, entry.field(column))).append(eol);
        }
    }

    /** A verdict code as the viewer reads it; finding lists and counts stay as the codes they are. */
    private static String display(InventoryColumn column, String code) {
        return column.summaryKey() == null ? code : IcsfTextResolver.value(column.summaryKey(), code);
    }

    /** Reapplies the text this controller writes itself, which ModuleI18n cannot reach. */
    private void refreshLocalizedRuntimeText() {
        if (icsfCompareTable == null) return;
        icsfCompareTable.setPlaceholder(new Label(
                t("icsf.compare.placeholder", "Compare two snapshots to see the result.")));
        ExportProfile profile = icsfCompareProfileCombo.getValue();
        icsfCompareProfileCombo.setValue(null);
        icsfCompareProfileCombo.setValue(profile);
        KindChoice choice = icsfCompareKindCombo.getValue();
        icsfCompareKindCombo.setValue(null);
        icsfCompareKindCombo.setValue(choice);
        showSides();
        if (diff != null) {
            DiffEntry selected = icsfCompareTable.getSelectionModel().getSelectedItem();
            icsfCompareSummaryLabel.setText(summaryLine());
            List<String> warnings = new ArrayList<>();
            for (IcsfText warning : diff.warnings()) warnings.add(IcsfMessages.resolve(warning, locale()));
            if (warnings.isEmpty()) warnings.add(t("icsf.compare.noWarnings", "No warnings."));
            icsfCompareWarningsList.getItems().setAll(warnings);
            icsfCompareTable.refresh();
            showDetail(selected);
        }
    }

    private static String reason(Throwable failure) {
        if (failure instanceof SnapshotFormatException format) {
            return IcsfMessages.resolve(format.text(), locale());
        }
        return String.valueOf(failure == null ? "?" : failure.getMessage());
    }

    private static Locale locale() {
        return I18nService.getInstance().getLocale();
    }

    private javafx.stage.Window window() {
        return icsfCompareRoot.getScene() == null ? null : icsfCompareRoot.getScene().getWindow();
    }

    private void feedback(String message, boolean problem) {
        // What went well is told by the status bar; the page only keeps what there is to solve.
        if (!problem && statusReporter != null) statusReporter.updateStatus(message);
        if (icsfCompareFeedbackLabel == null) return;
        icsfCompareFeedbackLabel.setText(message);
        icsfCompareFeedbackLabel.setVisible(problem || statusReporter == null);
        icsfCompareFeedbackLabel.setManaged(icsfCompareFeedbackLabel.isVisible());
        icsfCompareFeedbackLabel.getStyleClass().removeAll("error-text", "helper-text");
        icsfCompareFeedbackLabel.getStyleClass().add(problem ? "error-text" : "helper-text");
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

    // --- for tests ---------------------------------------------------------
    boolean isBusy() {
        return busy;
    }

    void setLocalDetailConfirmation(Supplier<Boolean> confirmation) {
        this.localDetailConfirmation = confirmation;
    }

    /** The result of the last comparison, or {@code null}. */
    InventoryDiff diff() {
        return diff;
    }

    /** The rows visible through the category filter. */
    List<DiffEntry> visibleRows() {
        return List.copyOf(filteredRows);
    }
}
