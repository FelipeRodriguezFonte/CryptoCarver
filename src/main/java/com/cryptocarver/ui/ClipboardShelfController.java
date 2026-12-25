package com.cryptocarver.ui;

import com.cryptocarver.service.ErrorWords;
import com.cryptocarver.service.UiText;
import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardShelfManager;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.ResultComparator;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.I18nService;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class ClipboardShelfController {
    private final DialogService dialogService = new DialogService();

    @FXML private javafx.scene.layout.VBox clipboardShelfRoot;
    private ModuleI18n.Binding moduleI18n;
    private ContextualHelpButtonBinder contextualHelpButtons;

    public void configureContextualHelp(com.cryptocarver.model.help.HelpContextState state,
            java.util.function.Consumer<com.cryptocarver.model.help.HelpContext> opener) {
        if (state == null || contextualHelpButtons != null) return;
        contextualHelpButtons = new ContextualHelpButtonBinder(state, opener);
        contextualHelpButtons.bind("op_gen_clipboard", "op_gen_clipboard", "search", "search", searchField);
        contextualHelpButtons.bind("op_gen_clipboard", "op_gen_clipboard", "use", "entry", useInMenu);
        contextualHelpButtons.bind("op_gen_clipboard", "op_gen_clipboard", "compare", "comparison", compareBtn);
        contextualHelpButtons.bind("op_gen_clipboard", "op_gen_clipboard", "copy", "entry", copyBtn);
        contextualHelpButtons.bind("op_gen_clipboard", "op_gen_clipboard", "open_expanded", "details", expandBtn);
        setActiveContextualHelpOperation("", false);
    }

    public void setActiveContextualHelpOperation(String operationId, boolean enabled) {
        if (contextualHelpButtons == null) return;
        contextualHelpButtons.setActiveRoute(operationId);
        contextualHelpButtons.setEnabled(enabled && com.cryptocarver.model.AppSettings.getInstance().isContextualHelpEnabled());
    }

    private static final double ROOM_FOR_TAGS = 780;
    private static final double ROOM_FOR_CLASS = 680;

    @FXML private TextField searchField;
    @FXML private Label itemCountLabel;
    @FXML private Pane shelfFilters;
    @FXML private Button clearShelfBtn;
    @FXML private VBox shelfDetailCard;

    @FXML TableView<ClipboardEntry> shelfTable;
    @FXML private TableColumn<ClipboardEntry, String> pinCol;
    @FXML private TableColumn<ClipboardEntry, String> dateCol;
    @FXML private TableColumn<ClipboardEntry, String> labelCol;
    @FXML private TableColumn<ClipboardEntry, String> sourceCol;
    @FXML private TableColumn<ClipboardEntry, String> algCol;
    @FXML private TableColumn<ClipboardEntry, String> formatCol;
    @FXML private TableColumn<ClipboardEntry, String> classCol;
    @FXML private TableColumn<ClipboardEntry, String> tagsCol;
    @FXML private TableColumn<ClipboardEntry, String> previewCol;

    @FXML private Label warningLabel;
    @FXML private Button pinBtn;
    @FXML private Button editTagsNoteBtn;
    @FXML Button compareBtn;
    @FXML private MenuButton useInMenu;
    @FXML Button copyBtn;
    @FXML private Button expandBtn;
    @FXML private Button renameBtn;
    @FXML private Button deleteBtn;
    @FXML TextArea detailsArea;

    private ClipboardShelfManager manager;
    private final ObservableList<ClipboardEntry> tableData = FXCollections.observableArrayList();
    private OperationNavigator navigator;
    private ModernMainController mainController;
    /** One-shot override used to reveal a just-created entry despite filters. */
    private UUID entryToReveal;
    private Runnable shelfChangeListener;
    private java.util.function.Consumer<java.util.Locale> localeChangeListener;
    private javafx.beans.value.ChangeListener<javafx.scene.Scene> shelfSceneListener;
    private javafx.beans.value.ChangeListener<javafx.stage.Window> shelfWindowListener;
    private javafx.stage.Window observedShelfWindow;
    private javafx.event.EventHandler<javafx.stage.WindowEvent> shelfWindowHiddenHandler;
    private boolean shelfChangeListenerAttached;
    private boolean disposed;

    private String t(String key, Object... args) {
        return I18nService.getInstance().text(key, args);
    }

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    @FXML
    public void initialize() {
        moduleI18n = ModuleI18n.bind(clipboardShelfRoot, ModuleTextCatalog.clipboardShelf());
        localeChangeListener = locale -> {
            if (disposed) return;
            populateUseInMenu();
            refresh();
        };
        I18nService.getInstance().addLocaleChangeListener(localeChangeListener);
        manager = ClipboardShelfManager.getInstance();
        shelfChangeListener = () -> {
            if (disposed) return;
            Runnable refreshTask = () -> {
                if (disposed) return;
                ClipboardEntry newest = manager.getEntries().stream()
                        .max(java.util.Comparator.comparing(ClipboardEntry::getCreatedAt))
                        .orElse(null);
                if (newest != null) refreshAndReveal(newest.getId());
                else refresh();
            };
            if (javafx.application.Platform.isFxApplicationThread()) refreshTask.run();
            else javafx.application.Platform.runLater(refreshTask);
        };

        shelfWindowListener = (observable, oldWindow, newWindow) -> attachShelfWindow(newWindow);
        shelfSceneListener = (observable, oldScene, newScene) -> {
            if (oldScene != null && oldScene != newScene) detachShelfScene(oldScene);
            if (newScene != null) attachShelfScene(newScene);
        };
        clipboardShelfRoot.sceneProperty().addListener(shelfSceneListener);
        if (clipboardShelfRoot.getScene() != null) attachShelfScene(clipboardShelfRoot.getScene());

        shelfTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        pinCol.setGraphic(IconRegistry.icon("pin"));
        pinCol.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().isPinned() ? t("module.shelf.yes") : ""));
        pinCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String pinned, boolean empty) {
                super.updateItem(pinned, empty);
                boolean marked = !empty && pinned != null && !pinned.isEmpty();
                setGraphic(marked ? IconRegistry.icon("pin") : null);
                setAccessibleText(marked ? pinned : null);
            }
        });
        dateCol.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().getCreatedAt().format(TIME_FORMATTER)));
        labelCol.setCellValueFactory(cellData -> new SimpleStringProperty(name(cellData.getValue())));
        labelCol.setCellFactory(javafx.scene.control.cell.TextFieldTableCell.forTableColumn());
        // In a narrow window the name and the value stay; the rest is in the detail of the entry.
        shelfTable.widthProperty().addListener((observable, before, width) -> {
            tagsCol.setVisible(width.doubleValue() >= ROOM_FOR_TAGS);
            algCol.setVisible(width.doubleValue() >= ROOM_FOR_CLASS);
            classCol.setVisible(width.doubleValue() >= ROOM_FOR_CLASS);
        });
        labelCol.setOnEditCommit(edit -> rename(edit.getRowValue(), edit.getNewValue()));
        for (TableColumn<ClipboardEntry, ?> column : shelfTable.getColumns()) if (column != labelCol) column.setEditable(false);
        sourceCol.setCellValueFactory(cellData -> new SimpleStringProperty(source(cellData.getValue())));
        algCol.setCellValueFactory(cellData -> {
            ClipboardEntry entry = cellData.getValue();
            if (entry.getShelfPackage() != null) {
                return new SimpleStringProperty(entry.getShelfPackage().artifact("algorithm") + "/"
                        + entry.getShelfPackage().artifact("mode"));
            }
            return new SimpleStringProperty(entry.getAlgorithm() != null ? entry.getAlgorithm() : "—");
        });
        formatCol.setCellValueFactory(cellData -> new SimpleStringProperty(
                cellData.getValue().isSessionOnlyPrivateKey() || cellData.getValue().getEntryKind() == ClipboardEntry.EntryKind.STRUCTURED
                        ? kind(cellData.getValue()) + " · " + format(cellData.getValue()) : format(cellData.getValue())));
        classCol.setCellValueFactory(cellData -> new SimpleStringProperty(classification(cellData.getValue())));
        tagsCol.setCellValueFactory(cellData -> new SimpleStringProperty(String.join(", ", cellData.getValue().getTags())));
        previewCol.setCellValueFactory(cellData -> new SimpleStringProperty(getMaskedValue(cellData.getValue(), true)));

        shelfTable.setItems(tableData);
        shelfTable.getSelectionModel().getSelectedItems().addListener((javafx.collections.ListChangeListener<ClipboardEntry>) c -> updateSelectionUi());

        shelfDetailCard.visibleProperty().bind(Bindings.isNotEmpty(shelfTable.getSelectionModel().getSelectedItems()));
        for (javafx.scene.Node part : List.of(shelfDetailCard, shelfFilters, clearShelfBtn, warningLabel)) {
            part.managedProperty().bind(part.visibleProperty());
        }

        searchField.textProperty().addListener((obs, oldVal, newVal) -> refresh());

        populateUseInMenu();
        refresh();
    }

    private void attachShelfScene(javafx.scene.Scene scene) {
        scene.windowProperty().addListener(shelfWindowListener);
        attachShelfWindow(scene.getWindow());
        if (!shelfChangeListenerAttached) {
            manager.addChangeListener(shelfChangeListener);
            shelfChangeListenerAttached = true;
        }
    }

    private void detachShelfScene(javafx.scene.Scene scene) {
        if (scene != null) scene.windowProperty().removeListener(shelfWindowListener);
        detachShelfWindow();
        if (shelfChangeListenerAttached) {
            manager.removeChangeListener(shelfChangeListener);
            shelfChangeListenerAttached = false;
        }
    }

    private void attachShelfWindow(javafx.stage.Window window) {
        if (observedShelfWindow == window) return;
        detachShelfWindow();
        if (window == null) return;
        shelfWindowHiddenHandler = event -> dispose();
        window.addEventHandler(javafx.stage.WindowEvent.WINDOW_HIDING, shelfWindowHiddenHandler);
        observedShelfWindow = window;
    }

    private void detachShelfWindow() {
        if (observedShelfWindow != null && shelfWindowHiddenHandler != null) {
            observedShelfWindow.removeEventHandler(javafx.stage.WindowEvent.WINDOW_HIDING, shelfWindowHiddenHandler);
        }
        observedShelfWindow = null;
        shelfWindowHiddenHandler = null;
    }

    /** Releases the Shelf's manager/locale listeners when its view is closed. */
    public void dispose() {
        if (disposed) return;
        disposed = true;
        if (clipboardShelfRoot != null && shelfSceneListener != null) {
            javafx.scene.Scene scene = clipboardShelfRoot.getScene();
            clipboardShelfRoot.sceneProperty().removeListener(shelfSceneListener);
            detachShelfScene(scene);
        } else if (shelfChangeListenerAttached) {
            manager.removeChangeListener(shelfChangeListener);
            shelfChangeListenerAttached = false;
        }
        if (localeChangeListener != null) {
            I18nService.getInstance().removeLocaleChangeListener(localeChangeListener);
        }
    }

    public void setNavigator(OperationNavigator navigator, ModernMainController mainController) {
        this.navigator = navigator;
        this.mainController = mainController;
    }

    public void refresh() {
        String query = searchField.getText();
        List<ClipboardEntry> allEntries = manager.getEntries();
        shelfFilters.setVisible(!allEntries.isEmpty());
        clearShelfBtn.setVisible(!allEntries.isEmpty());
        if (shelfTable.getPlaceholder() instanceof Label nothing) {
            nothing.setText(t(allEntries.isEmpty() ? "module.shelf.empty" : "module.shelf.noMatch"));
        }

        List<ClipboardEntry> filtered = manager.search(query, null, null, null, null);
        tableData.setAll(filtered);

        UUID requestedReveal = entryToReveal;
        ClipboardEntry entryToSelect = null;
        if (requestedReveal != null) {
            entryToSelect = manager.getEntries().stream()
                    .filter(entry -> requestedReveal.equals(entry.getId()))
                    .findFirst().orElse(null);
            if (entryToSelect != null && !tableData.contains(entryToSelect)) {
                // Preserve the user's filters while making the new result
                // visible and selected for this one refresh only.
                tableData.add(0, entryToSelect);
            }
        }
        // Keep the one-shot reveal pinned until another entry is requested.
        // Clearing it merely because the Shelf is visible lets a filter refresh
        // immediately discard the freshly-added row and its selection.
        entryToReveal = entryToSelect != null ? requestedReveal : null;
        itemCountLabel.setText(t("module.shelf.itemCount", String.valueOf(tableData.size())));

        updateSelectionUi();
        if (entryToSelect != null) {
            shelfTable.getSelectionModel().clearAndSelect(tableData.indexOf(entryToSelect));
            shelfTable.scrollTo(entryToSelect);
        }
    }

    /** Refreshes the integrated view and selects a newly-created entry once. */
    public void refreshAndReveal(UUID entryId) {
        if (entryId == null) {
            refresh();
            return;
        }
        entryToReveal = entryId;
        refresh();
    }

    private boolean isShelfViewEffectivelyVisible() {
        for (javafx.scene.Node node = clipboardShelfRoot; node != null; node = node.getParent()) {
            if (!node.isVisible()) return false;
            if (node instanceof TitledPane pane && !pane.isExpanded()) return false;
        }
        return true;
    }

    /** What the entry is called, in the language of the interface unless somebody has renamed it. */
    private String format(ClipboardEntry entry) { return t("module.shelf.format." + entry.getFormat().name()); }

    private String kind(ClipboardEntry entry) { return t("module.shelf.kind." + entry.getEntryKind().name()); }

    private String classification(ClipboardEntry entry) { return t("module.history.class." + entry.getClassification().name()); }

    static String name(ClipboardEntry entry) { return com.cryptocarver.service.FactNames.shown(entry.getLabel()); }

    /** The operation a result came from, in the language of the interface. */
    private static String source(ClipboardEntry entry) {
        return entry.getSourceOperation() == null ? "—" : com.cryptocarver.model.OperationTexts.record(entry.getSourceOperation());
    }

    private void updateSelectionUi() {
        ObservableList<ClipboardEntry> selected = shelfTable.getSelectionModel().getSelectedItems();
        int size = selected.size();

        if (size == 0) {
            clearDetails();
        } else if (size == 1) {
            showDetails(selected.get(0));
            populateUseInMenu(selected.get(0));
            setActionAvailability(compareBtn, false, "Open comparison", "Select exactly two items to compare");
        } else if (size == 2) {
            showComparisonSummary(selected.get(0), selected.get(1));
        } else {
            detailsArea.setText(t("module.shelf.multiSelection", size));
            warningLabel.setVisible(false);
            setActionAvailability(pinBtn, false, "Pin selected entry", "Select one entry to pin or unpin");
            setActionAvailability(editTagsNoteBtn, false, "Edit note and tags", "Select one entry to edit its note and tags");
            setActionAvailability(compareBtn, false, "Open comparison", "Select exactly two items to compare");
            setActionAvailability(useInMenu, false, "Use selected result in an operation", "Select one entry to use its result");
            setActionAvailability(copyBtn, false, "Copy result", "Select one entry to copy its result");
            setActionAvailability(expandBtn, false, "Open full result", "Select one entry to open its result");
            setActionAvailability(renameBtn, false, "Rename entry", "Select one entry to rename it");
            setActionAvailability(deleteBtn, true, "Delete selected entries", "Select an entry to delete it");
        }
    }

    private void clearDetails() {
        detailsArea.clear();
        warningLabel.setVisible(false);
        setActionAvailability(pinBtn, false, "Pin selected entry", "Select one entry to pin or unpin");
        setActionAvailability(editTagsNoteBtn, false, "Edit note and tags", "Select one entry to edit its note and tags");
        setActionAvailability(compareBtn, false, "Open comparison", "Select exactly two items to compare");
        setActionAvailability(useInMenu, false, "Use selected result in an operation", "Select one entry to use its result");
        setActionAvailability(copyBtn, false, "Copy result", "Select one entry to copy its result");
        setActionAvailability(expandBtn, false, "Open full result", "Select one entry to open its result");
        setActionAvailability(renameBtn, false, "Rename entry", "Select one entry to rename it");
        setActionAvailability(deleteBtn, false, "Delete selected entries", "Select an entry to delete it");
    }

    private void showDetails(ClipboardEntry entry) {
        if (entry == null) {
            clearDetails();
            return;
        }

        boolean isSensitive = entry.getClassification() == OperationDetail.Classification.SECRET ||
                              entry.getClassification() == OperationDetail.Classification.SENSITIVE;

        SecretVisibilityProfile visibility = AppSettings.getInstance().getSecretVisibilityProfile();
        boolean isRedacted = isSensitive && visibility == SecretVisibilityProfile.REDACTED;
        boolean isMasked = isSensitive && visibility == SecretVisibilityProfile.MASKED;
        boolean canCopy = !entry.isSessionOnlyPrivateKey() && !isRedacted && !isMasked;
        boolean canUse = entry.isSessionOnlyPrivateKey()
                ? AppSettings.isFullLab()
                : canCopy;

        StringBuilder sb = new StringBuilder();
        sb.append(t("module.shelf.detail.label", name(entry))).append("\n");
        sb.append(t("module.shelf.detail.source", source(entry))).append("\n");
        sb.append(t("module.shelf.detail.algorithm", entry.getAlgorithm() != null ? entry.getAlgorithm() : "—")).append("\n");
        sb.append(t("module.shelf.detail.format", format(entry),
                entry.getByteLength() != null ? entry.getByteLength() + " bytes" : "—")).append("\n");
        sb.append(t("module.shelf.detail.contract", kind(entry)));
        if (entry.isSessionOnlyPrivateKey()) {
            sb.append(" · ").append(t("module.shelf.detail.sessionOnly"));
        }
        if (entry.getShelfPackage() != null) sb.append(" · ").append(com.cryptocarver.service.UiText.localize(entry.getShelfPackage().displaySummary()));
        if (entry.getNonReusableReason() != null) sb.append(" · ").append(entry.getNonReusableReason());
        sb.append("\n");
        sb.append(t("module.shelf.detail.classification", classification(entry))).append("\n");
        sb.append(t("module.shelf.detail.pinned", t(entry.isPinned() ? "module.shelf.yes" : "module.shelf.no"))).append("\n");
        if (!entry.getTags().isEmpty()) {
            sb.append(t("module.shelf.detail.tags", projectAnnotation(String.join(", ", entry.getTags()), visibility, isSensitive))).append("\n");
        }
        if (!entry.getNote().isBlank()) {
            sb.append(t("module.shelf.detail.note", projectAnnotation(entry.getNote(), visibility, isSensitive))).append("\n");
        }
        sb.append("----------------------------------------\n");
        sb.append(getMaskedValue(entry, false));

        detailsArea.setText(sb.toString());

        boolean sessionOnlyNote = entry.isSessionOnlyPrivateKey() && AppSettings.isFullLab();
        boolean sensitiveWarning = isSensitive && LabPrompt.SHELF_SENSITIVE.shouldShow();
        warningLabel.setGraphic(null);
        warningLabel.getStyleClass().remove("ux-inline-caeb0c280b");
        warningLabel.getStyleClass().remove("shelf-session-note");
        warningLabel.getStyleClass().add(sessionOnlyNote ? "shelf-session-note" : "ux-inline-caeb0c280b");
        warningLabel.setVisible(sessionOnlyNote || sensitiveWarning);
        if (sessionOnlyNote) {
            warningLabel.setText(t("module.shelf.sessionOnlyNote"));
        } else if (sensitiveWarning) {
            warningLabel.setText(entry.isSessionOnlyPrivateKey()
                ? t("module.shelf.sessionOnlyBlocked")
                : t("module.shelf.sensitiveMaskedWarning"));
        }

        setActionAvailability(pinBtn, true, entry.isPinned() ? "Unpin entry" : "Pin entry", "Select one entry to pin or unpin");
        pinBtn.setText(entry.isPinned() ? t("module.shelf.unpin") : t("module.shelf.pin"));
        setActionAvailability(editTagsNoteBtn, true, "Edit note and tags", "Select one entry to edit its note and tags");
        setActionAvailability(useInMenu, canUse, "Use selected result in an operation",
                "Unavailable under the active visibility profile");
        setActionAvailability(copyBtn, canCopy, "Copy result", "Unavailable under the active visibility profile");
        setActionAvailability(expandBtn, canCopy, "Open full result", "Unavailable under the active visibility profile");
        setActionAvailability(renameBtn, true, "Rename entry", "Select one entry to rename it");
        setActionAvailability(deleteBtn, true, "Delete selected entries", "Select an entry to delete it");
        populateUseInMenu(entry);
    }

    private void showComparisonSummary(ClipboardEntry e1, ClipboardEntry e2) {
        if (e1.isSessionOnlyPrivateKey() || e2.isSessionOnlyPrivateKey()) {
            detailsArea.setText(UiText.localize("Comparison blocked: session-only private-key entries cannot be compared or exported."));
            warningLabel.setVisible(true);
            warningLabel.setText(UiText.localize("Session-only private keys are excluded from comparison and reports."));
            warningLabel.setGraphic(IconRegistry.icon("cipher"));
            setActionAvailability(pinBtn, false, "Pin selected entry", "Select one entry to pin or unpin");
            setActionAvailability(editTagsNoteBtn, false, "Edit note and tags", "Select one entry to edit its note and tags");
            setActionAvailability(useInMenu, false, "Use selected result in an operation", "Select one entry to use its result");
            setActionAvailability(copyBtn, false, "Copy result", "Session-only private keys cannot be copied");
            setActionAvailability(expandBtn, false, "Open full result", "Session-only private keys cannot be opened here");
            setActionAvailability(renameBtn, false, "Rename entry", "Select one entry to rename it");
            setActionAvailability(deleteBtn, true, "Delete selected entries", "Select an entry to delete it");
            compareBtn.setDisable(true);
            compareBtn.setTooltip(new Tooltip(UiText.localize("Session-only private keys cannot be compared or exported")));
            return;
        }
        SecretVisibilityProfile profile = AppSettings.getInstance().getSecretVisibilityProfile();
        ResultComparator.ComparisonDetails details = ResultComparator.compare(e1, e2, profile);

        StringBuilder sb = new StringBuilder();
        sb.append(t("module.shelf.detail.comparing")).append("\n");
        sb.append("1) ").append(name(e1)).append(" (").append(format(e1)).append(")\n");
        sb.append("2) ").append(name(e2)).append(" (").append(format(e2)).append(")\n");
        sb.append("----------------------------------------\n");
        sb.append(t("module.shelf.detail.status", com.cryptocarver.service.UiText.localize(details.status().getLabel()))).append("\n");
        sb.append(t("module.shelf.detail.summary", com.cryptocarver.service.UiText.localize(details.summary()))).append("\n");

        detailsArea.setText(sb.toString());

        warningLabel.setVisible(false);
        setActionAvailability(pinBtn, false, "Pin selected entry", "Select one entry to pin or unpin");
        setActionAvailability(editTagsNoteBtn, false, "Edit note and tags", "Select one entry to edit its note and tags");
        setActionAvailability(useInMenu, false, "Use selected result in an operation", "Select one entry to use its result");
        setActionAvailability(copyBtn, false, "Copy result", "Select one entry to copy its result");
        setActionAvailability(expandBtn, false, "Open full result", "Select one entry to open its result");
        setActionAvailability(renameBtn, false, "Rename entry", "Select one entry to rename it");
        setActionAvailability(deleteBtn, true, "Delete selected entries", "Select an entry to delete it");

        boolean comparable = details.status() != ResultComparator.Status.NOT_COMPARABLE;
        compareBtn.setDisable(!comparable);
        if (comparable) {
            compareBtn.setTooltip(new Tooltip(t("module.shelf.compareTooltip")));
        } else {
            compareBtn.setTooltip(new Tooltip(details.summary()));
        }
    }

    private void setActionAvailability(Control control, boolean enabled, String enabledTip, String disabledTip) {
        if (control == null) return;
        control.setDisable(!enabled);
        control.setTooltip(new Tooltip(com.cryptocarver.service.UiText.localize(enabled ? enabledTip : disabledTip)));
    }

    private String getMaskedValue(ClipboardEntry entry, boolean truncate) {
        if (entry == null || entry.getValue() == null) return "";
        String val = entry.getValue();

        boolean isSensitive = entry.getClassification() == OperationDetail.Classification.SECRET ||
                              entry.getClassification() == OperationDetail.Classification.SENSITIVE;

        if (isSensitive) {
            SecretVisibilityProfile visibility = AppSettings.getInstance().getSecretVisibilityProfile();
            if (visibility == SecretVisibilityProfile.REDACTED) {
                return "[REDACTED]";
            } else if (visibility == SecretVisibilityProfile.MASKED) {
                if (val.length() <= 8) return "********";
                return val.substring(0, 4) + "...[MASKED]..." + val.substring(val.length() - 4);
            }
        }

        if (truncate && val.length() > 50) {
            return val.substring(0, 47) + "...";
        }
        return val;
    }

    private String projectAnnotation(String annotation, SecretVisibilityProfile visibility, boolean sensitive) {
        if (annotation == null || annotation.isBlank() || !sensitive || visibility == SecretVisibilityProfile.FULL_LAB) {
            return annotation == null ? "" : annotation;
        }
        return visibility == SecretVisibilityProfile.REDACTED ? "[REDACTED]" : "[MASKED]";
    }

    @FXML
    private void handleTogglePin() {
        ClipboardEntry entry = shelfTable.getSelectionModel().getSelectedItem();
        if (entry != null) {
            manager.togglePin(entry.getId());
            refresh();
        }
    }

    @FXML
    private void handleEditTagsNote() {
        ClipboardEntry entry = shelfTable.getSelectionModel().getSelectedItem();
        if (entry != null) {
            Window owner = shelfTable.getScene() == null ? null : shelfTable.getScene().getWindow();
            Optional<EditNoteTagsDialog.Result> result = EditNoteTagsDialog.show(owner, entry);
            result.ifPresent(res -> {
                manager.updateTagsAndNote(entry.getId(), res.tags, res.note);
                refresh();
            });
        }
    }

    @FXML
    private void handleCompare() {
        ObservableList<ClipboardEntry> selected = shelfTable.getSelectionModel().getSelectedItems();
        if (selected.size() != 2) return;
        if (selected.stream().anyMatch(ClipboardEntry::isSessionOnlyPrivateKey)) {
            return;
        }

        try {
            FXMLLoader loader = Fxml.loader(getClass().getResource("/fxml/compare_results.fxml"));
            Parent root = loader.load();
            CompareResultsController controller = loader.getController();
            controller.setEntries(selected.get(0), selected.get(1));

            Stage stage = new Stage();
            stage.setTitle(t("module.compare.title"));
            stage.initModality(Modality.WINDOW_MODAL);
            Window owner = shelfTable.getScene() == null ? null : shelfTable.getScene().getWindow();
            if (owner != null) stage.initOwner(owner);

            stage.setScene(OwnedScene.of(root, 820, 600, owner));
            stage.show();
        } catch (Exception e) {
            dialogService.error(t("module.compare.openError"), t("module.compare.openError", e.getMessage()));
        }
    }

    @FXML
    private void handleClearShelf() {
        // The Shelf is kept between sessions: emptying it loses what was saved in the earlier ones too.
        Window owner = shelfTable.getScene() == null ? null : shelfTable.getScene().getWindow();
        if (!Boolean.getBoolean("test.mode") && !manager.getEntries().isEmpty()
                && !dialogService.confirmDestructive(owner, t("module.shelf.clear"),
                        t("module.shelf.clearConfirm", manager.getEntries().size()), t("dialog.confirm"))) return;
        manager.clear();
        refresh();
    }

    @FXML
    private void handleOpenClipboardWindow() {
        javafx.stage.Window owner = shelfTable.getScene() == null ? null : shelfTable.getScene().getWindow();
        new ClipboardShelfWindow(manager).show(owner);
    }

    @FXML
    private void handleCopy() {
        ClipboardEntry entry = shelfTable.getSelectionModel().getSelectedItem();
        if (entry != null && !entry.isSessionOnlyPrivateKey()) {
            String val = getMaskedValue(entry, false);
            if (!val.equals("[REDACTED]")) {
                ClipboardContent content = new ClipboardContent();
                content.putString(val);
                Clipboard.getSystemClipboard().setContent(content);
            }
        }
    }

    @FXML
    private void handleOpenExpanded() {
        ClipboardEntry entry = shelfTable.getSelectionModel().getSelectedItem();
        if (entry != null && !entry.isSessionOnlyPrivateKey() && mainController != null) {
            String val = getMaskedValue(entry, false);
            if (!val.equals("[REDACTED]")) {
                ExpandedTextViewer viewer = new ExpandedTextViewer();
                viewer.show(null, name(entry), val);
            }
        }
    }

    @FXML
    private void handleRename() {
        ClipboardEntry entry = shelfTable.getSelectionModel().getSelectedItem();
        if (entry != null) shelfTable.edit(shelfTable.getSelectionModel().getSelectedIndex(), labelCol);
    }

    private void rename(ClipboardEntry entry, String called) {
        String wanted = called == null ? "" : called.strip();
        if (!wanted.isEmpty() && !wanted.equals(name(entry))) manager.renameEntry(entry.getId(), wanted);
        refresh();
    }

    @FXML
    private void handleDelete() {
        List<ClipboardEntry> selected = new ArrayList<>(shelfTable.getSelectionModel().getSelectedItems());
        if (selected.isEmpty()) return;
        List<ClipboardEntry> removed = manager.removeEntries(selected.stream().map(ClipboardEntry::getId).toList());
        refresh();
        ShelfPanel.announce(shelfTable, manager, removed);
    }

    private void populateUseInMenu() {
        populateUseInMenu(null);
    }

    private void populateUseInMenu(ClipboardEntry selected) {
        useInMenu.getItems().clear();

        if (selected != null && selected.isSessionOnlyPrivateKey()) {
            if (!AppSettings.isFullLab()) return;
            MenuItem workbench = new MenuItem(UiText.localize("Use in Key & Certificate Workbench"));
            workbench.setOnAction(e -> useInTarget("KEY_CERTIFICATE_WORKBENCH", "KEY_CERTIFICATE_WORKBENCH"));
            useInMenu.getItems().add(workbench);
            return;
        }
        if (selected != null && !selected.isReusable()) return;
        boolean structured = selected != null && selected.getShelfPackage() != null;

        if (!structured) {
            addTarget(selected, t("module.shelf.manualInput"), "op_gen_manual", "MANUAL_CONVERSION");
            addTarget(selected, t("module.shelf.hashInput"), "op_gen_hash", "HASHING");
            addTarget(selected, t("module.shelf.xmlInput"), "XML Security", "XML_SECURITY");
            addTarget(selected, t("module.shelf.wssInput"), "WSS Security", "WSS_SECURITY");
            addTarget(selected, t("module.shelf.paymentsInput"), "Payments", "PAYMENTS");
            addTarget(selected, t("module.shelf.tr31Input"), "TR-31 Key Blocks", "TR31");
            addTarget(selected, "JOSE Payload (JWT)", "op_jose_jwt", "JOSE_JWT");
        }

        addTarget(structured ? null : selected, t("module.shelf.cipherInput"), "op_sym_ciphers", "SYMMETRIC_CIPHER");
    }

    /** A page that would refuse the value is not offered; without a value yet, all are. */
    private void addTarget(ClipboardEntry selected, String text, String operationId, String targetType) {
        if (selected != null && !accepts(selected, targetType)) return;
        MenuItem item = new MenuItem(text);
        item.setOnAction(event -> useInTarget(operationId, targetType));
        useInMenu.getItems().add(item);
    }

    static boolean accepts(ClipboardEntry entry, String targetType) {
        if (!supportsTarget(entry.getFormat(), targetType)) return false;
        return switch (targetType) {
            case "XML_SECURITY", "WSS_SECURITY" -> entry.getValue().stripLeading().startsWith("<");
            case "TR31" -> ShelfFit.roleOf(entry.getLabel(), entry.getValue()) == ShelfFit.Role.KEY_BLOCK
                    || ClipboardEntry.Format.isKeyBlock(entry.getValue());
            default -> true;
        };
    }

    static boolean supportsTarget(ClipboardEntry.Format format, String targetType) {
        if (format == null || targetType == null) return false;
        return switch (targetType) {
            case "MANUAL_CONVERSION", "SYMMETRIC_CIPHER", "HASHING" ->
                    format == ClipboardEntry.Format.TEXT || format == ClipboardEntry.Format.HEX
                            || format == ClipboardEntry.Format.BASE64 || format == ClipboardEntry.Format.BASE64URL;
            case "JOSE_JWT" -> format == ClipboardEntry.Format.TEXT || format == ClipboardEntry.Format.JSON;
            case "XML_SECURITY", "WSS_SECURITY", "TR31" -> format == ClipboardEntry.Format.TEXT;
            case "PAYMENTS" -> format == ClipboardEntry.Format.HEX;
            default -> false;
        };
    }

    private void useInTarget(String operationId, String targetType) {
        ClipboardEntry entry = shelfTable.getSelectionModel().getSelectedItem();
        if (entry == null || navigator == null || mainController == null) return;

        if (entry.isSessionOnlyPrivateKey()) {
            if (!"KEY_CERTIFICATE_WORKBENCH".equals(targetType)
                    || !AppSettings.isFullLab()) {
                navigator.updateStatus("Action blocked: session-only private keys require FULL_LAB.");
                return;
            }
            mainController.loadSessionOnlyPrivateKey(entry);
            navigator.updateStatus("Loaded session-only private key into Key & Certificate Workbench");
            return;
        }

        if (!entry.isReusable()) {
            String message = ErrorWords.localize("This Shelf result is not reusable: " + entry.getNonReusableReason());
            if (navigator != null) navigator.updateStatus(message);
            return;
        }
        if (entry.getShelfPackage() != null && !entry.getShelfPackage().getCompatibleTargets().contains(targetType)) {
            String message = ErrorWords.localize("This structured Shelf package is not compatible with " + targetType);
            if (navigator != null) navigator.updateStatus(message);
            return;
        }

        ClipboardEntry.Format fmt = entry.getFormat();
        if (!supportsTarget(fmt, targetType)) {
            String message = t("module.shelf.incompatible", fmt.name(), targetType);
            dialogService.warning(t("module.shelf.incompatibleTitle"), message);
            if (navigator != null) navigator.updateStatus(message);
            return;
        }

        String val = getMaskedValue(entry, false);
        if (val.equals("[REDACTED]") || val.contains("[MASKED]")) return;

        navigator.navigateTo(operationId);
        mainController.fillClipboardTarget(targetType, val, entry.getFormat(), entry.getShelfPackage());
        navigator.updateStatus(t("module.shelf.injected", format(entry)));
    }
}
