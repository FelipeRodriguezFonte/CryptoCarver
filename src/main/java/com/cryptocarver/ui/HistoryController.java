package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardShelfManager;
import com.cryptocarver.model.HistoryCommand;
import com.cryptocarver.model.HistoryManager;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFacts;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationRecipe;
import com.cryptocarver.model.RecipeVariables;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.utils.HistoryComparator;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.SessionExport;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

public class HistoryController {
    /** Held so the locale listener stays registered: I18nService keeps only a weak reference. */
    private java.util.function.Consumer<java.util.Locale> localeChangeListener;


    private final DialogService dialogService = new DialogService();

    @FXML private VBox mainHistoryContainer;
    @FXML private ComboBox<SecretVisibilityProfile> visibilityCombo;
    @FXML private Label unsafeVisibilityWarningLabel;
    @FXML private TextField historyFilterField;
    @FXML private ComboBox<String> historyModuleFilterCombo;
    @FXML private Label historySummaryLabel;
    @FXML private Button compareBtn;
    @FXML private Button editLabelBtn;
    @FXML private Button deleteSelectedBtn;
    @FXML private MenuItem copyReportBtn;
    @FXML private MenuItem exportRecipeBtn;
    @FXML private Button openHistoryDetailBtn;
    @FXML private Button copyHistoryDetailBtn;
    @FXML private Button addHistoryToShelfBtn;
    @FXML private Button clearHistoryFilterBtn;
    @FXML private MenuButton historyExportMenu;
    @FXML private Button clearHistoryBtn;
    @FXML private VBox historyDetailCard;
    @FXML private MenuItem exportSelectedBtn;
    @FXML private MenuItem exportVisibleBtn;
    @FXML private TableView<HistoryCommand> historyTable;
    @FXML private TableColumn<HistoryCommand, String> timeCol;
    @FXML private TableColumn<HistoryCommand, String> opCol;
    @FXML private TableColumn<HistoryCommand, String> actionCol;
    @FXML private TableView<OperationDetail> detailsTable;
    @FXML private TableColumn<OperationDetail, String> nameCol;
    @FXML private TableColumn<OperationDetail, String> valCol;
    @FXML private TableColumn<OperationDetail, String> classCol;
    private ModuleI18n.Binding moduleI18n;

    private String t(String key, Object... args) {
        return I18nService.getInstance().text(key, args);
    }

    private OperationNavigator navigator;
    private HistoryManager historyManager;
    private final ExpandedTextViewer expandedDetailViewer = new ExpandedTextViewer();
    private final ExpandedTableViewer expandedComparisonViewer = new ExpandedTableViewer();

    /** What fits in a row of a table: a report shows how it begins, and "Open" has it whole. */
    private static final int LINES_SHOWN = 4;

    static String opening(String value) {
        if (value == null || value.lines().count() <= LINES_SHOWN) return value;
        java.util.List<String> written = value.lines().filter(line -> line.chars().anyMatch(Character::isLetterOrDigit)).toList();
        return written.size() <= LINES_SHOWN ? String.join("\n", written) : String.join("\n", written.subList(0, LINES_SHOWN)) + "\n…";
    }

    @FXML
    public void initialize() {
        moduleI18n = ModuleI18n.bind(mainHistoryContainer, ModuleTextCatalog.history());
        localeChangeListener = locale -> {
            refresh();
            historyTable.refresh();
        };
        I18nService.getInstance().addLocaleChangeListener(localeChangeListener);
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        detailsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        // Table columns
        timeCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getTimestamp()));
        opCol.setCellValueFactory(data -> new SimpleStringProperty(shownName(data.getValue())));

        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button btn = new Button(t("module.history.reopen"));
            {
                btn.getStyleClass().addAll("secondary-button", "compact-button");
                btn.setOnAction(event -> {
                    HistoryCommand item = getTableView().getItems().get(getIndex());
                    if (navigator != null) {
                        navigator.reopenHistoryOperation(item);
                    }
                });
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    HistoryCommand historyCmd = getTableView().getItems().get(getIndex());
                    btn.setTooltip(new Tooltip(com.cryptocarver.service.UiText.localize(historyCmd.getReproducibilityReason())));
                    if (historyCmd.getReproducibility() == HistoryCommand.Reproducibility.NOT_REPRODUCIBLE) {
                        btn.setDisable(true);
                    } else {
                        btn.setDisable(false);
                    }
                    setGraphic(btn);
                }
            }
        });

        // Details columns
        nameCol.setCellValueFactory(data -> new SimpleStringProperty(UiText.localize(data.getValue().name())));
        valCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().value() == null ? null
                : com.cryptocarver.service.ReportWords.value(data.getValue().name(), data.getValue().value())));
        valCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty ? null : opening(value));
                setTooltip(empty || value == null || value.isBlank() ? null : new Tooltip(value));
            }
        });
        classCol.setCellValueFactory(data -> new SimpleStringProperty(
                t("module.history.class." + data.getValue().classification().name())));

        // Selection Listener
        historyTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        historyTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            showDetailsFor(newVal);
        });

        // Bindings for Buttons
        exportRecipeBtn.disableProperty().bind(Bindings.createBooleanBinding(
            () -> historyTable.getSelectionModel().getSelectedItems().size() != 1,
            historyTable.getSelectionModel().getSelectedItems()
        ));

        exportSelectedBtn.disableProperty().bind(Bindings.isEmpty(historyTable.getSelectionModel().getSelectedItems()));

        copyReportBtn.disableProperty().bind(Bindings.isEmpty(historyTable.getSelectionModel().getSelectedItems()));

        exportVisibleBtn.disableProperty().bind(Bindings.isEmpty(historyTable.getItems()));

        compareBtn.disableProperty().bind(Bindings.createBooleanBinding(
            () -> historyTable.getSelectionModel().getSelectedItems().size() != 2,
            historyTable.getSelectionModel().getSelectedItems()
        ));

        deleteSelectedBtn.disableProperty().bind(Bindings.isEmpty(historyTable.getSelectionModel().getSelectedItems()));

        editLabelBtn.disableProperty().bind(Bindings.createBooleanBinding(
            () -> historyTable.getSelectionModel().getSelectedItems().size() != 1,
            historyTable.getSelectionModel().getSelectedItems()
        ));

        openHistoryDetailBtn.disableProperty().bind(Bindings.isNull(detailsTable.getSelectionModel().selectedItemProperty()));
        copyHistoryDetailBtn.disableProperty().bind(Bindings.isNull(detailsTable.getSelectionModel().selectedItemProperty()));

        addHistoryToShelfBtn.disableProperty().bind(Bindings.createBooleanBinding(
            () -> historyTable.getSelectionModel().getSelectedItems().size() != 1,
            historyTable.getSelectionModel().getSelectedItems()
        ));

        // Without operations there is nothing to detail, to compare or to export.
        javafx.beans.binding.BooleanBinding some = Bindings.isNotEmpty(historyTable.getItems());
        for (javafx.scene.Node part : List.of(historyDetailCard, compareBtn, editLabelBtn, deleteSelectedBtn)) {
            part.visibleProperty().bind(some);
            part.managedProperty().bind(some);
        }
        clearHistoryBtn.disableProperty().bind(Bindings.isEmpty(historyTable.getItems()));
        clearHistoryFilterBtn.managedProperty().bind(clearHistoryFilterBtn.visibleProperty());
        clearHistoryFilterBtn.visibleProperty().bind(Bindings.createBooleanBinding(this::isFiltered,
                historyFilterField.textProperty(), historyModuleFilterCombo.valueProperty()));

        // Combo Box
        visibilityCombo.getItems().setAll(SecretVisibilityProfile.values());
        visibilityCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(SecretVisibilityProfile value) {
                if (value == null) return "";
                return UiText.localize(switch (value) {
                    case FULL_LAB -> "Unsafe lab — show all values";
                    case MASKED -> "Masked — hide sensitive values";
                    case REDACTED -> "Redacted — remove secret values";
                });
            }

            @Override
            public SecretVisibilityProfile fromString(String ignored) {
                return null;
            }
        });
        visibilityCombo.setValue(AppSettings.getInstance().getSecretVisibilityProfile());
        visibilityCombo.setOnAction(e -> {
            AppSettings.getInstance().setSecretVisibilityProfile(selectedVisibility());
            updateVisibilityWarning();
            showDetailsFor(historyTable.getSelectionModel().getSelectedItem());
        });
        updateVisibilityWarning();

        historyFilterField.textProperty().addListener((observable, oldValue, newValue) -> refresh());
        historyModuleFilterCombo.valueProperty().addListener((observable, oldValue, newValue) -> refresh());
        mainHistoryContainer.addEventFilter(KeyEvent.KEY_PRESSED, this::handleHistoryShortcut);
    }

    public void setHistoryManager(HistoryManager historyManager) {
        this.historyManager = historyManager;
        if (this.historyManager != null) {
            refresh();
        }
    }

    public void setOperationNavigator(OperationNavigator navigator) {
        this.navigator = navigator;
    }

    /** Gives the legacy "Export History" navigation route a meaningful target. */
    public void focusExportActions() {
        if (historyExportMenu != null) {
            historyExportMenu.requestFocus();
        }
    }

    public void refresh() {
        if (historyManager != null && historyTable != null) {
            java.util.Set<String> selectedIds = historyTable.getSelectionModel().getSelectedItems().stream()
                    .map(HistoryCommand::getId)
                    .collect(java.util.stream.Collectors.toSet());
            refreshModuleFilterOptions();
            String query = historyFilterField == null ? "" : historyFilterField.getText();
            String module = historyModuleFilterCombo == null ? null : historyModuleFilterCombo.getValue();
            List<HistoryCommand> filtered = historyManager.getHistoryItems().stream()
                    .filter(item -> matchesFilter(item, query) && matchesModule(item, module))
                    .toList();
            historyTable.getItems().setAll(filtered);
            Label nothing = new Label(t(isFiltered() ? "module.history.noMatch" : "module.history.empty"));
            nothing.getStyleClass().add("table-placeholder-cta");
            nothing.setWrapText(true);
            historyTable.setPlaceholder(nothing);
            historyTable.getSelectionModel().clearSelection();
            for (int index = 0; index < filtered.size(); index++) {
                if (selectedIds.contains(filtered.get(index).getId())) {
                    historyTable.getSelectionModel().select(index);
                }
            }
            if (historyTable.getSelectionModel().isEmpty() && !filtered.isEmpty()) {
                historyTable.getSelectionModel().selectFirst();
            }
            if (historySummaryLabel != null) {
                int total = historyManager.getHistoryItems().size();
                historySummaryLabel.setText(filtered.size() == total
                        ? t(total == 1 ? "module.history.oneOperation" : "module.history.operations", total)
                        : t("module.history.filteredOperations", filtered.size(), total));
            }
        }
    }

    private boolean isFiltered() {
        String text = historyFilterField.getText();
        String module = historyModuleFilterCombo.getValue();
        return text != null && !text.isBlank() || module != null && !module.isBlank() && !"All modules".equals(module);
    }

    /** Selects and reveals the exact execution chosen in the global side panel. */
    public void selectHistoryCommand(HistoryCommand command) {
        if (command == null || historyTable == null) return;
        refresh();
        for (int index = 0; index < historyTable.getItems().size(); index++) {
            HistoryCommand candidate = historyTable.getItems().get(index);
            if (java.util.Objects.equals(candidate.getId(), command.getId())) {
                historyTable.getSelectionModel().clearAndSelect(index);
                historyTable.scrollTo(index);
                historyTable.requestFocus();
                return;
            }
        }
    }

    private void handleHistoryShortcut(KeyEvent event) {
        if (event.isShortcutDown() && !event.isShiftDown() && event.getCode() == KeyCode.F) {
            historyFilterField.requestFocus();
            historyFilterField.selectAll();
            event.consume();
        } else if ((event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE)
                && historyTable.isFocused() && !deleteSelectedBtn.isDisable()) {
            // Same path as the button, confirmation included.
            handleDeleteSelected(null);
            event.consume();
        } else if (event.getCode() == KeyCode.ESCAPE && historyFilterField.isFocused()) {
            historyFilterField.clear();
            historyTable.requestFocus();
            event.consume();
        }
    }

    private static String shownName(HistoryCommand item) {
        String name = com.cryptocarver.model.OperationTexts.record(item.getOperation());
        return item.getLabel() == null ? name : name + " — " + item.getLabel();
    }

    /**
     * Search metadata only. Detail values are intentionally excluded so that
     * filtering cannot become an accidental side channel for masked secrets.
     */
    private boolean matchesFilter(HistoryCommand item, String query) {
        if (query == null || query.isBlank()) {
            return true;
        }
        String needle = query.trim().toLowerCase(java.util.Locale.ROOT);
        if (containsIgnoreCase(item.getOperation(), needle) || containsIgnoreCase(shownName(item), needle)
                || containsIgnoreCase(item.getTimestamp(), needle)) {
            return true;
        }
        return item.getStructuredDetails() != null && item.getStructuredDetails().stream()
                .filter(java.util.Objects::nonNull)
                .anyMatch(detail -> containsIgnoreCase(detail.name(), needle)
                        || containsIgnoreCase(detail.classification().name(), needle));
    }

    /** Filters using catalog metadata only; operation values and secret details are never examined. */
    private boolean matchesModule(HistoryCommand item, String module) {
        return module == null || module.isBlank() || "All modules".equals(module)
                || moduleFor(item).equals(module);
    }

    private String moduleFor(HistoryCommand item) {
        if (item == null) {
            return "Other";
        }
        return OperationRegistry.getInstance().resolveNavigation(item.getNavigationOperation())
                .map(com.cryptocarver.model.OperationDescriptor::getCategory)
                .orElse("Other");
    }

    private void refreshModuleFilterOptions() {
        if (historyModuleFilterCombo == null || historyManager == null) {
            return;
        }
        String selected = historyModuleFilterCombo.getValue();
        List<String> modules = historyManager.getHistoryItems().stream()
                .map(this::moduleFor)
                .distinct()
                .sorted()
                .toList();
        java.util.ArrayList<String> options = new java.util.ArrayList<>();
        LocalizedChoices.install(historyModuleFilterCombo);
        options.add("All modules");
        options.addAll(modules);
        if (!historyModuleFilterCombo.getItems().equals(options)) {
            historyModuleFilterCombo.getItems().setAll(options);
        }
        historyModuleFilterCombo.setValue(selected != null && options.contains(selected) ? selected : "All modules");
    }

    private boolean containsIgnoreCase(String value, String lowercaseNeedle) {
        return value != null && value.toLowerCase(java.util.Locale.ROOT).contains(lowercaseNeedle);
    }

    /** Renders operation details according to the explicit visibility policy. */
    private void showDetailsFor(HistoryCommand item) {
        if (detailsTable == null) {
            return;
        }
        detailsTable.getItems().clear();
        if (item == null) {
            return;
        }
        if (item.getStructuredDetails() != null && !item.getStructuredDetails().isEmpty()) {
            detailsTable.getItems().setAll(item.getStructuredDetails().stream()
                    .filter(java.util.Objects::nonNull)
                    .map(this::forSelectedVisibility)
                    .toList());
        } else if (item.getDetails() != null && !item.getDetails().isEmpty()) {
            // Legacy entries do not carry a classification, so treat their raw payload as sensitive.
            detailsTable.getItems().add(forSelectedVisibility(
                    OperationDetail.sensitiveDetail("Legacy details", item.getDetails())));
        }
    }

    private OperationDetail forSelectedVisibility(OperationDetail detail) {
        SecretVisibilityProfile visibility = selectedVisibility();
        String value = detail.value();
        if (visibility == SecretVisibilityProfile.REDACTED
                && detail.classification() == OperationDetail.Classification.SECRET) {
            value = "***REDACTED***";
        } else if (visibility == SecretVisibilityProfile.MASKED
                && detail.classification() != OperationDetail.Classification.PUBLIC) {
            value = "***MASKED***";
        } else if (visibility == SecretVisibilityProfile.REDACTED
                && detail.classification() == OperationDetail.Classification.SENSITIVE) {
            value = "***MASKED***";
        }
        return new OperationDetail(detail.name(), value, detail.classification(), detail.multiline(), detail.format());
    }

    private void updateVisibilityWarning() {
        if (unsafeVisibilityWarningLabel == null) {
            return;
        }
        boolean unsafe = selectedVisibility() == SecretVisibilityProfile.FULL_LAB;
        unsafeVisibilityWarningLabel.setVisible(unsafe);
        unsafeVisibilityWarningLabel.setManaged(unsafe);
    }

    /**
     * JavaFX FXML is untyped at runtime. Old persisted UI state can therefore
     * leave a textual profile in this ComboBox even though its source type is
     * SecretVisibilityProfile. Treat it as a compatibility input, never as a
     * reason for Recent Operations to fail to render.
     */
    private SecretVisibilityProfile selectedVisibility() {
        if (visibilityCombo == null) {
            return SecretVisibilityProfile.REDACTED;
        }
        Object selected = ((ComboBox<?>) visibilityCombo).getValue();
        if (selected instanceof SecretVisibilityProfile profile) {
            return profile;
        }
        if (selected instanceof String name) {
            try {
                return SecretVisibilityProfile.valueOf(name.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Fall through to the persisted/default policy.
            }
        }
        SecretVisibilityProfile configured = AppSettings.getInstance().getSecretVisibilityProfile();
        return configured == null ? SecretVisibilityProfile.REDACTED : configured;
    }

    @FXML
    private void openSelectedHistoryDetail(ActionEvent event) {
        OperationDetail detail = detailsTable == null ? null : detailsTable.getSelectionModel().getSelectedItem();
        if (detail == null) {
            showError("History detail", "Select a detail first.");
            return;
        }
        javafx.stage.Window owner = mainHistoryContainer == null || mainHistoryContainer.getScene() == null
                ? null : mainHistoryContainer.getScene().getWindow();
        expandedDetailViewer.show(owner, com.cryptocarver.service.I18nService.getInstance().text("history.detail.title",
                UiText.localize(detail.name())), detail.value() == null ? null
                : com.cryptocarver.service.ReportWords.value(detail.name(), detail.value()));
    }

    @FXML
    private void copySelectedHistoryDetail(ActionEvent event) {
        OperationDetail detail = detailsTable == null ? null : detailsTable.getSelectionModel().getSelectedItem();
        if (detail == null) {
            showError("History detail", "Select a detail first.");
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(detail.value() == null ? "" : detail.value());
        Clipboard.getSystemClipboard().setContent(content);
        if (navigator != null) navigator.updateStatus("History detail copied to clipboard");
    }

    @FXML
    private void exportSelectedHistory(ActionEvent event) { export(selectedInOrder()); }

    @FXML
    private void exportVisibleHistory(ActionEvent event) { export(List.copyOf(historyTable.getItems())); }

    private void export(List<HistoryCommand> runs) {
        if (navigator != null && !runs.isEmpty()) navigator.exportHistory(runs, selectedVisibility());
    }

    /** As they are in the table, whatever the order in which they were chosen. */
    private List<HistoryCommand> selectedInOrder() {
        return historyTable.getSelectionModel().getSelectedIndices().stream().sorted().map(historyTable.getItems()::get).toList();
    }

    @FXML
    private void handleClearHistoryFilter(ActionEvent event) {
        if (historyFilterField != null) {
            historyFilterField.clear();
        }
        if (historyModuleFilterCombo != null) {
            historyModuleFilterCombo.setValue("All modules");
        }
    }

    @FXML
    private void handleEditLabel(ActionEvent event) {
        HistoryCommand item = historyTable.getSelectionModel().getSelectedItem();
        if (item == null || historyManager == null) return;
        TextInputDialog dialog = new TextInputDialog(item.getLabel() == null ? "" : item.getLabel());
        dialog.setTitle(t("module.history.editLabelTitle"));
        dialog.setHeaderText(t("module.history.editLabelHeader", item.getOperation(), item.getTimestamp()));
        dialog.setContentText(t("module.history.editLabelPrompt"));
        if (mainHistoryContainer != null && mainHistoryContainer.getScene() != null) {
            dialog.initOwner(mainHistoryContainer.getScene().getWindow());
        }
        dialog.showAndWait().ifPresent(label -> applyLabel(item, label));
    }

    /** Renames one entry, saves it and refreshes every view that names it. Kept apart from the dialog for tests. */
    void applyLabel(HistoryCommand item, String label) {
        if (item == null || historyManager == null || !historyManager.relabel(item.getId(), label)) return;
        refresh();
        historyTable.refresh();
        showDetailsFor(historyTable.getSelectionModel().getSelectedItem());
        if (navigator != null) {
            navigator.refreshHistoryNavigation();
            navigator.updateStatus(item.getLabel() == null
                    ? t("module.history.labelCleared", item.getOperation())
                    : t("module.history.labelSet", shownName(item)));
        }
    }

    @FXML
    private void handleDeleteSelected(ActionEvent event) {
        List<HistoryCommand> selected = List.copyOf(historyTable.getSelectionModel().getSelectedItems());
        if (selected.isEmpty() || historyManager == null || !confirmDeleteSelected(selected.size())) return;
        deleteEntries(selected);
    }

    private boolean confirmDeleteSelected(int count) {
        if (Boolean.getBoolean("test.mode")) return true;
        javafx.stage.Window owner = mainHistoryContainer == null || mainHistoryContainer.getScene() == null
                ? null : mainHistoryContainer.getScene().getWindow();
        return dialogService.confirmDestructive(owner, t("module.history.deleteSelectedTitle"),
                t("module.history.deleteSelectedHeader", count) + "\n\n" + t("module.history.clearConfirm"),
                t("dialog.confirm"));
    }

    /** Removes these entries, saves and refreshes every view. Kept apart from the dialog for tests. */
    void deleteEntries(List<HistoryCommand> entries) {
        if (historyManager == null || entries == null || entries.isEmpty()) return;
        int removed = historyManager.removeItems(entries.stream().map(HistoryCommand::getId).toList());
        historyTable.getSelectionModel().clearSelection();
        refresh();
        showDetailsFor(historyTable.getSelectionModel().getSelectedItem());
        if (navigator != null) {
            navigator.refreshHistoryNavigation();
            navigator.updateStatus(t("module.history.deletedSelected", removed));
        }
    }

    @FXML
    private void handleClearHistory(ActionEvent event) {
        if (historyManager != null && confirmClearHistory()) {
            historyManager.clearHistory();
            refresh();
            if (detailsTable != null) {
                detailsTable.getItems().clear();
            }
            if (navigator != null) {
                navigator.refreshHistoryNavigation();
                navigator.updateStatus("History cleared");
            }
        }
    }

    private boolean confirmClearHistory() {
        if (historyManager == null || historyManager.getHistoryItems().isEmpty()) return true;
        if (Boolean.getBoolean("test.mode")) return true;
        javafx.stage.Window owner = mainHistoryContainer == null || mainHistoryContainer.getScene() == null
                ? null : mainHistoryContainer.getScene().getWindow();
        return dialogService.confirmDestructive(owner, t("module.history.clearTitle"),
                t("module.history.clearHeader") + "\n\n" + t("module.history.clearConfirm"),
                t("dialog.confirm"));
    }

    @FXML
    private void exportSelectedHistoryRecipe(ActionEvent event) {
        if (historyTable == null || historyTable.getSelectionModel().getSelectedItem() == null) {
            showError("Recipe Export", "Select a history entry first.");
            return;
        }
        HistoryCommand item = historyTable.getSelectionModel().getSelectedItem();
        OperationRecipe recipe;
        if (item.getStructuredDetails() != null && !item.getStructuredDetails().isEmpty()) {
            recipe = new OperationRecipe(
                item.getOperation(),
                item.getStructuredDetails(),
                AppSettings.getInstance().getSecretVisibilityProfile()
            );
        } else {
            showError("Recipe Export", "Legacy operations without structured details cannot be exported securely.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle(UiText.localize("Export Operation Recipe"));
        chooser.setInitialFileName("cryptocarver-recipe.json");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("Recipe JSON"), "*.json"));
        File file = chooser.showSaveDialog(mainHistoryContainer.getScene().getWindow());
        if (file == null) return;

        try {
            Files.writeString(file.toPath(), recipe.toJson(), StandardCharsets.UTF_8);
            if (navigator != null) {
                navigator.updateStatus("Recipe exported: " + file.getName());
            }
            dialogService.info(mainHistoryContainer.getScene().getWindow(), "Recipe exported",
                    "Recipe saved to:\n" + file.getAbsolutePath());
        } catch (Exception e) {
            showError("Recipe Export", "Unable to write recipe: " + e.getMessage());
        }
    }

    @FXML
    private void copySelectedHistoryReport(ActionEvent event) {
        List<HistoryCommand> runs = selectedInOrder();
        if (runs.isEmpty()) return;
        ClipboardContent content = new ClipboardContent();
        content.putString(report(runs));
        Clipboard.getSystemClipboard().setContent(content);
        if (navigator != null) navigator.updateStatus("Operation report copied to clipboard");
    }

    String report(List<HistoryCommand> runs) {
        return SessionExport.of(runs, SessionExport.Scope.of(selectedVisibility(), true), "").markdown();
    }

    /** The result with its key, its IV and the rest of its data, as when it is saved from its page. */
    @FXML
    private void handleAddSelectedHistoryToShelf(ActionEvent event) {
        HistoryCommand selected = historyTable == null ? null : historyTable.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        List<OperationFact> facts = OperationFacts.of(selected);
        OperationFact output = facts.stream().filter(fact -> fact.kind() == OperationFact.Kind.OUTPUT)
                .min(java.util.Comparator.comparingInt(HistoryController::isTheResult)).orElse(null);
        if (output == null) {
            showError("Clipboard Shelf", "The selected operation has no published output to save.");
            return;
        }
        boolean everything = selectedVisibility() == SecretVisibilityProfile.FULL_LAB;
        if (!everything && output.classification() != OperationDetail.Classification.PUBLIC) {
            showError("Clipboard Shelf", "The selected output is hidden by the active visibility profile.");
            return;
        }
        if (OperationFacts.isHidden(output.value())) {
            showError("Clipboard Shelf", "The selected output is not available under the active visibility profile.");
            return;
        }
        // The report as it is read on its page, not as the operation wrote it.
        String value = output.id().equals(OperationFacts.REPORT_ID) ? ReportText.readable(output.value()) : output.value();
        ClipboardShelfManager shelf = ClipboardShelfManager.getInstance();
        if (shelf.findDuplicate(value, selected.getOperation()).isPresent()) {
            if (navigator != null) navigator.updateStatus("The selected output is already in Clipboard Shelf.");
            return;
        }
        String algorithm = facts.stream().filter(fact -> fact.name().equals("Algorithm") || fact.name().equals("Type"))
                .map(OperationFact::value).findFirst().orElse(null);
        if (PrivateKeyMaterialDetector.containsPrivateMaterial(output.value(), 0)) {
            // Private keys are only lent while the application is open.
            boolean kept = shelf.addSessionOnlyPrivateKey(output.value(), selected.getOperation(), algorithm) != null;
            if (navigator != null) navigator.updateStatus(kept ? "Added private key to Clipboard Shelf (session only)."
                    : "Action blocked: session-only private keys require FULL_LAB.");
            return;
        }
        ClipboardEntry entry = new ClipboardEntry(output.name(), value, output.encoding(), output.classification(),
                selected.getOperation(), algorithm).inGroup(ShelfCapture.newGroup());
        List<ClipboardEntry> saved = new java.util.ArrayList<>(List.of(entry));
        if (everything) ShelfCapture.companions(entry, facts).stream().filter(one -> !OperationFacts.isHidden(one.getValue())).forEach(saved::add);
        shelf.addEntries(saved);
        if (navigator != null) navigator.updateStatus("Saved in the Shelf: " + saved.stream()
                .map(one -> com.cryptocarver.service.FactNames.shown(one.getLabel())).collect(java.util.stream.Collectors.joining(", ")));
    }

    private static int isTheResult(OperationFact fact) {
        return fact.id().equals(OperationFacts.OUTPUT_ID) ? 0 : fact.id().equals(OperationFacts.REPORT_ID) ? 2 : 1;
    }

    @FXML
    private void handleCompareHistory(ActionEvent event) {
        List<HistoryCommand> selected = historyTable.getSelectionModel().getSelectedItems();
        if (selected == null || selected.size() != 2) return;

        SecretVisibilityProfile visibility = selectedVisibility();
        List<HistoryComparator.DiffEntry> diffs = HistoryComparator.compare(selected.get(0), selected.get(1), visibility);

        TableView<HistoryComparator.DiffEntry> diffTable = new TableView<>();
        diffTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<HistoryComparator.DiffEntry, String> keyCol = new TableColumn<>(UiText.localize("Property"));
        keyCol.setCellValueFactory(d -> new SimpleStringProperty(com.cryptocarver.service.FactNames.shown(d.getValue().key)));

        TableColumn<HistoryComparator.DiffEntry, String> val1Col = new TableColumn<>(selected.get(0).getTimestamp());
        val1Col.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().value1));

        TableColumn<HistoryComparator.DiffEntry, String> val2Col = new TableColumn<>(selected.get(1).getTimestamp());
        val2Col.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().value2));

        diffTable.getColumns().addAll(keyCol, val1Col, val2Col);
        int differenceCount = (int) diffs.stream().filter(diff -> diff.isDifferent).count();
        javafx.collections.transformation.FilteredList<HistoryComparator.DiffEntry> visibleDiffs =
                new javafx.collections.transformation.FilteredList<>(
                        javafx.collections.FXCollections.observableArrayList(diffs), ignored -> true);
        diffTable.setItems(visibleDiffs);

        diffTable.setRowFactory(tv -> new TableRow<HistoryComparator.DiffEntry>() {
            @Override
            protected void updateItem(HistoryComparator.DiffEntry item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("row-different");
                if (!empty && item != null && item.isDifferent) getStyleClass().add("row-different");
            }
        });

        Label summary = new Label(t("module.history.compare.summary", differenceCount, diffs.size()));
        CheckBox onlyDifferences = new CheckBox(t("module.history.compare.onlyDifferences"));
        onlyDifferences.setSelected(differenceCount > 0);
        onlyDifferences.selectedProperty().addListener((observable, oldValue, selectedOnly) ->
                visibleDiffs.setPredicate(diff -> !selectedOnly || diff.isDifferent));
        visibleDiffs.setPredicate(diff -> !onlyDifferences.isSelected() || diff.isDifferent);
        VBox content = new VBox(8, summary, onlyDifferences, diffTable);
        content.setPrefSize(600, 400);
        ButtonType openExpanded = new ButtonType(t("module.history.compare.expand"), ButtonBar.ButtonData.OTHER);
        dialogService.show(Alert.AlertType.INFORMATION, mainHistoryContainer == null || mainHistoryContainer.getScene() == null ? null : mainHistoryContainer.getScene().getWindow(),
                t("module.history.compare.title"), shownName(selected.get(0)) + "\n" + shownName(selected.get(1)),
                content, ButtonType.OK, openExpanded).ifPresent(button -> {
            if (button != openExpanded) {
                return;
            }
            javafx.stage.Window owner = mainHistoryContainer == null || mainHistoryContainer.getScene() == null
                    ? null : mainHistoryContainer.getScene().getWindow();
            expandedComparisonViewer.show(owner, t("module.history.compare.title"), diffTable);
        });
    }

    @FXML
    private void importOperationRecipe(ActionEvent event) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(UiText.localize("Import Operation Recipe"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("Recipe JSON"), "*.json"));
        File file = chooser.showOpenDialog(mainHistoryContainer.getScene().getWindow());
        if (file == null) return;

        try {
            OperationRecipe recipe = OperationRecipe.fromJson(
                    Files.readString(file.toPath(), StandardCharsets.UTF_8));
            Set<String> variableNames = new TreeSet<>();
            recipe.parameters().values().forEach(value -> variableNames.addAll(
                    RecipeVariables.referencedVariables(value)));

            Map<String, String> variables = new LinkedHashMap<>();
            for (String name : variableNames) {
                TextInputDialog variableDialog = new TextInputDialog();
                variableDialog.setTitle(UiText.localize("Recipe variable"));
                variableDialog.setHeaderText(UiText.localize("Value required for ${" + name + "}"));
                variableDialog.setContentText(name + ":");
                Optional<String> value = variableDialog.showAndWait();
                if (value.isEmpty()) return;
                variables.put(name, value.get());
            }

            Map<String, String> resolvedParameters = new LinkedHashMap<>();
            recipe.parameters().forEach((key, value) -> resolvedParameters.put(key,
                    RecipeVariables.resolve(value, variables)));

            StringBuilder preview = new StringBuilder("Operation: ").append(recipe.operation())
                    .append("\nVersion: ").append(recipe.version()).append("\nCreated: ").append(recipe.createdAt()).append("\n\nParameters:\n");
            resolvedParameters.forEach((key, value) -> preview.append(key).append(" = ").append(value).append('\n'));

            if (dialogService.show(Alert.AlertType.CONFIRMATION,
                    mainHistoryContainer == null || mainHistoryContainer.getScene() == null ? null : mainHistoryContainer.getScene().getWindow(),
                    "Load Operation Recipe", "Review recipe before restoring its state",
                    new Label(preview.toString()), ButtonType.CANCEL, ButtonType.OK)
                    .orElse(ButtonType.CANCEL) != ButtonType.OK) return;

            Map<String, Object> state = new LinkedHashMap<>();
            resolvedParameters.forEach((key, value) -> { if (!"historyTimestamp".equals(key)) state.put(key, value); });

            if (navigator != null) {
                navigator.restoreOperationState(state, recipe.operation());
                navigator.updateStatus("Recipe loaded: " + recipe.operation() + " (review inputs before running)");
            }
        } catch (Exception e) {
            showError("Recipe Import", "Invalid or unsupported recipe: " + e.getMessage());
        }
    }

    private void showError(String title, String message) {
        javafx.stage.Window owner = mainHistoryContainer == null || mainHistoryContainer.getScene() == null
                ? null : mainHistoryContainer.getScene().getWindow();
        dialogService.error(owner, title, message);
    }
}
