package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.model.process.FlowRepresentations;
import com.cryptocarver.model.process.NodeCatalog;
import com.cryptocarver.model.process.NodeDescriptor;
import com.cryptocarver.model.process.NodeExecutionEvent;
import com.cryptocarver.model.process.NodeParameter;
import com.cryptocarver.model.process.ProcessDefinition;
import com.cryptocarver.model.process.ProcessDefinitionCodec;
import com.cryptocarver.model.process.ProcessEngine;
import com.cryptocarver.model.process.Representation;
import com.cryptocarver.service.I18nService;
import javafx.fxml.FXML;
import javafx.beans.value.ChangeListener;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.*;
import javafx.scene.transform.Scale;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * Controller for Process Designer.
 * Phase 5A: Descriptor-driven inspector, expandable canvas, zoom/pan, smooth connections,
 * searchable palette, and undo/redo command stack.
 */
public class ProcessDesignerController {
    /** Held so the locale listener stays registered: I18nService keeps only a weak reference. */
    private java.util.function.Consumer<java.util.Locale> localeChangeListener;

    private final DialogService dialogService = new DialogService();
    private StatusReporter reporter;

    private ModuleI18n.Binding moduleI18n;

    @FXML private TitledPane processDesignerRoot;
    @FXML private Pane workflowCanvas;
    @FXML private TextField processNameField;
    @FXML private Label selectedNodeLabel;
    @FXML private Label inputContractLabel;
    @FXML private Label nodeProblemLabel;
    @FXML private Label outputContractLabel;
    @FXML VBox nodeNameFieldGroup;
    @FXML TextField nodeNameField;
    @FXML private Button connectSelectedButton;
    @FXML private Button deleteSelectedButton;
    @FXML private Button reverseConnectionButton;
    @FXML private Button reverseConnectionToolbarButton;
    @FXML private Button runProcessButton;
    @FXML private Button dryRunProcessButton;
    @FXML private Button openProcessButton;
    @FXML private Button saveProcessButton;
    @FXML private MenuButton editMenuButton;
    @FXML private MenuButton presetsMenuButton;
    @FXML private Button expandResultsButton;
    @FXML private Button openWindowButton;
    @FXML private Button zoomInButton;
    @FXML private Button zoomOutButton;
    @FXML private Button resetZoomButton;
    @FXML private Button zoomFitButton;
    @FXML private Button clearCanvasInspectorButton;
    @FXML Button cancelProcessButton;
    @FXML private Button inspectorToggleButton;
    @FXML private SplitPane designerSplitPane;
    @FXML private SplitPane designerVerticalSplit;
    private boolean runPanelFolded = true;
    @FXML private ScrollPane designerWorkspace;
    @FXML private VBox nodeInspector;
    @FXML private VBox dynamicInspectorContainer;
    @FXML private VBox palettePanel;
    @FXML private TextField paletteSearchField;
    @FXML private VBox paletteItemsContainer;
    @FXML private CheckBox snapToGridCheck;
    @FXML private Button focusModeButton;
    @FXML TableView<ProcessExecutionRow> executionStatusTable;
    @FXML private TableColumn<ProcessExecutionRow, String> stepCol;
    @FXML private TableColumn<ProcessExecutionRow, String> stepNameCol;
    @FXML private TableColumn<ProcessExecutionRow, String> operationCol;
    @FXML private TableColumn<ProcessExecutionRow, String> inputCol;
    @FXML private TableColumn<ProcessExecutionRow, String> outputCol;
    @FXML private TableColumn<ProcessExecutionRow, String> statusCol;
    @FXML private TableColumn<ProcessExecutionRow, String> durationCol;
    @FXML private TableColumn<ProcessExecutionRow, Void> inspectCol;
    @FXML ProgressBar processProgressBar;
    @FXML Label processStatusLabel;
    @FXML TextArea executionOutputArea;
    @FXML MenuButton connectMenuButton;
    private com.cryptocarver.model.help.HelpContextState contextualHelpState;
    private ContextualHelpButtonBinder contextualHelpButtons;
    private ContextualHelpButtonBinder nodeHelpButtons;
    private ContextualHelpButtonBinder paletteHelpButtons;
    private final Map<ComboBox<String>, ChangeListener<String>> nodeOptionContextListeners = new LinkedHashMap<>();
    private java.util.function.Consumer<com.cryptocarver.model.help.HelpContext> contextualHelpOpener = ignored -> { };
    private boolean contextualHelpEnabled;

    // --- State & Canvas ---
    final List<ProcessDefinition.Node> nodes = new ArrayList<>();
    final List<ProcessDefinition.Connection> connections = new ArrayList<>();
    final LinkedHashSet<String> selectedNodeIds = new LinkedHashSet<>();
    private ProcessDefinition.Node selected;
    private ProcessDefinition.Connection selectedConnection;
    /** The process as it was before what is being changed in the inspector, or null. */
    private ProcessDefinition editedFrom;
    private boolean inspectorVisible = true;
    private boolean focusMode = false;
    private double currentZoom = 1.0;
    private final Scale canvasScale = new Scale(1.0, 1.0, 0, 0);
    private boolean snapToGrid = true;
    /** From the left side of a block to that of the next one. */
    private static final double BLOCK_STEP = 230;
    private ProcessExecutionCoordinator processExecutionCoordinator;
    private ProcessPaletteCoordinator processPaletteCoordinator;
    private ProcessCanvasEventsCoordinator processCanvasEventsCoordinator;

    // Secrets in-memory map: nodeId -> (paramKey -> char[])
    final Map<String, Map<String, char[]>> transientSecrets = new HashMap<>();
    private NodeInspectorRenderer dynamicInspectorRenderer;

    // Performance tracking
    public int validationCounter = 0;

    // Command stack for Undo/Redo (>= 50 steps)
    public interface DesignerCommand {
        void undo();
        void redo();
    }

    private final ProcessUndoRedoCoordinator undoRedoCoordinator = new ProcessUndoRedoCoordinator();
    private final ProcessLayoutCoordinator layoutCoordinator = new ProcessLayoutCoordinator();
    private final ProcessSelectionCoordinator selectionCoordinator = new ProcessSelectionCoordinator();
    private final ProcessConnectionCoordinator connectionCoordinator = new ProcessConnectionCoordinator();
    private ProcessCanvasRenderer processCanvasRenderer;
    /** Block to what stops it, in English, since the last simulation or run. */
    private final Map<String, String> problems = new java.util.LinkedHashMap<>();
    private boolean problemsFromRun;

    public Runnable onExecutionFinished;
    public java.util.function.Consumer<NodeExecutionEvent> onNodeExecutionEvent;

    @FXML public void initialize() {
        moduleI18n = ModuleI18n.bind(processDesignerRoot, ModuleTextCatalog.processDesigner());
        localeChangeListener = locale -> {
            if (executionStatusTable != null) {
                executionStatusTable.setPlaceholder(new Label(t("module.process.executionPlaceholder")));
            }
            updateSelectionUi();
            buildPalette();
        };
        I18nService.getInstance().addLocaleChangeListener(localeChangeListener);
        configureExecutionStatusTable();
        if (executionStatusTable != null) {
            executionStatusTable.getSelectionModel().selectedItemProperty().addListener((observed, before, row) -> {
                if (row != null && isBlock(row.getNodeId()) && (selected == null || !selected.id.equals(row.getNodeId()))) openBlock(row.getNodeId());
            });
        }
        if (executionStatusTable != null) executionStatusTable.setPlaceholder(new Label(t("module.process.executionPlaceholder")));
        // The narrow inspector must accommodate localized captions on GTK and macOS.
        if (nodeInspector != null) {
            for (var node : nodeInspector.lookupAll(".button")) {
                if (node instanceof Button button) {
                    button.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                    button.setWrapText(true);
                    button.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                }
            }
        }

        if (nodeNameField != null) {
            nodeNameField.textProperty().addListener((observed, before, now) -> {
                if (selected != null && !now.isBlank() && !now.trim().equals(selected.label == null ? "" : selected.label.trim()))
                    settingChanged(false);
            });
            recordEditsWhenLeft(nodeNameField);
        }

        // Canvas Scale & Zoom setup
        if (workflowCanvas != null) {
            workflowCanvas.getTransforms().setAll(canvasScale);
            workflowCanvas.setFocusTraversable(true);
            initCanvasEventHandlers();
            processPaletteCoordinator().acceptBlocks(workflowCanvas, this::paletteView);
            updateCanvasGeometry();
        }

        buildPalette();
        if (paletteSearchField != null) {
            paletteSearchField.textProperty().addListener((obs, oldV, newV) -> filterPalette(newV));
            paletteSearchField.setOnAction(event -> processPaletteCoordinator().addFirst(paletteView(), paletteSearchField.getText()));
        }

        setZoom(1.0);

        ProcessDefinition.Node input = addNode("CONSOLE_INPUT", UiText.localize("Console input"), 40, 60);
        ProcessDefinition.Node hash = addNode("HASH", "SHA-256", 270, 60);
        ProcessDefinition.Node output = addNode("CONSOLE_OUTPUT", UiText.localize("Console output"), 500, 60);
        connections.add(new ProcessDefinition.Connection(input.id, hash.id));
        connections.add(new ProcessDefinition.Connection(hash.id, output.id));
        select(input);
        redraw();
        if (processNameField != null) processNameField.setText(t("module.process.untitled"));
        unfoldRunPanelWithFirstRun();
    }

    /** Until something is run there is nothing to read below, so the canvas takes that room. */
    private void unfoldRunPanelWithFirstRun() {
        if (designerVerticalSplit == null || executionOutputArea == null || executionStatusTable == null) return;
        Runnable unfold = () -> {
            if (runPanelFolded) designerVerticalSplit.setDividerPositions(0.62);
            runPanelFolded = false;
        };
        executionOutputArea.textProperty().addListener((observed, before, now) -> {
            if (now != null && !now.isBlank()) unfold.run();
        });
        executionStatusTable.getItems().addListener((javafx.collections.ListChangeListener<ProcessExecutionRow>) change -> unfold.run());
        executionStatusTable.itemsProperty().addListener(rows -> unfold.run());
        if (cancelProcessButton != null && processProgressBar != null) {
            processProgressBar.visibleProperty().bind(cancelProcessButton.disableProperty().not());
            processProgressBar.managedProperty().bind(processProgressBar.visibleProperty());
        }
    }

    public void configureContextualHelp(com.cryptocarver.model.help.HelpContextState state,
            java.util.function.Consumer<com.cryptocarver.model.help.HelpContext> opener) {
        if (state == null || contextualHelpButtons != null) return;
        contextualHelpState = state;
        contextualHelpOpener = opener == null ? ignored -> { } : opener;
        contextualHelpButtons = new ContextualHelpButtonBinder(state, this::openProcessHelp);
        bindProcessHelp("run", "run_mode", runProcessButton);
        bindProcessHelp("dry_run", "validation", dryRunProcessButton);
        bindProcessHelp("cancel", "progress", cancelProcessButton);
        bindProcessHelp("load", "process_file", openProcessButton);
        bindProcessHelp("save", "process_file", saveProcessButton);
        bindProcessHelp("save", "process_name", processNameField);
        bindProcessHelp("edit_menu", "canvas", editMenuButton);
        bindProcessHelp("presets", "canvas", presetsMenuButton);
        bindProcessHelp("reverse_connection", "ports", reverseConnectionToolbarButton);
        bindProcessHelp("clear", "canvas", editMenuButton);
        bindProcessHelp("toggle_inspector", "inspector", inspectorToggleButton);
        bindProcessHelp("focus_mode", "focus_mode", focusModeButton);
        bindProcessHelp("expand_results", "result", expandResultsButton);
        bindProcessHelp("open_window", "canvas", openWindowButton);
        bindProcessHelp("zoom_in", "zoom", zoomInButton);
        bindProcessHelp("zoom_out", "zoom", zoomOutButton);
        bindProcessHelp("zoom_reset", "zoom", resetZoomButton);
        bindProcessHelp("zoom_fit", "zoom", zoomFitButton);
        bindProcessHelp("snap_to_grid", "snap_to_grid", snapToGridCheck);
        bindProcessHelp("search_palette", "palette", paletteSearchField);
        bindProcessHelp("connect", "ports", connectSelectedButton);
        bindProcessHelp("connect", "target_port", connectMenuButton);
        bindProcessHelp("reverse_connection", "connection", reverseConnectionButton);
        bindProcessHelp("delete", "selection", deleteSelectedButton);
        bindProcessHelp("clear", "clear_canvas", clearCanvasInspectorButton);
        bindProcessHelp("configure_node", "node", selectedNodeLabel);
        bindProcessHelp("configure_node", "node_name", nodeNameField);
        bindProcessHelp("run", "result", executionOutputArea);
        bindProcessHelp("run", "status", executionStatusTable);
        bindProcessHelp("run", "progress", processProgressBar);
        bindProcessHelp("run", "status_summary", processStatusLabel);
        setActiveContextualHelpOperation("", false);
        publishSelectedNodeHelpContext();
        buildPalette();
    }

    private void bindProcessHelp(String action, String field, javafx.scene.Node target) {
        if (contextualHelpButtons != null && target != null)
            contextualHelpButtons.bind("op_gen_process_designer", "op_gen_process_designer", action, field, target);
    }

    public void setActiveContextualHelpOperation(String operationId, boolean enabled) {
        contextualHelpEnabled = enabled;
        if (contextualHelpButtons != null) {
            contextualHelpButtons.setActiveRoute(operationId);
            contextualHelpButtons.setEnabled(enabled && com.cryptocarver.model.AppSettings.getInstance().isContextualHelpEnabled());
        }
        if (!"op_gen_process_designer".equals(operationId)) {
            clearSelectedNodeHelpBindings();
        } else {
            refreshSelectedNodeHelpBindings();
            publishSelectedNodeHelpContext();
        }
        if (paletteHelpButtons != null) {
            paletteHelpButtons.setActiveRoute(operationId);
            paletteHelpButtons.setEnabled(enabled && com.cryptocarver.model.AppSettings.getInstance().isContextualHelpEnabled());
        }
        buildPalette();
    }

    private void openProcessHelp(com.cryptocarver.model.help.HelpContext context) {
        if (context == null || !"op_gen_process_designer".equals(context.operationId())) return;
        syncNodeParameterSelections(context);
        contextualHelpOpener.accept(contextualHelpState.current());
    }

    /** Adds the focused node parameter (never a sensitive one) to the shared help state. */
    private void syncNodeParameterSelections(com.cryptocarver.model.help.HelpContext context) {
        if (context == null || !"op_gen_process_designer".equals(context.operationId())) return;
        if (context.actionId() != null && context.actionId().startsWith("node_")) {
            NodeDescriptor descriptor = selected == null ? null : NodeCatalog.getDescriptor(selected.type).orElse(null);
            NodeParameter parameter = descriptor == null ? null : descriptor.parameters().stream()
                    .filter(item -> item.key().equals(context.fieldId())).findFirst().orElse(null);
            if (parameter != null && !parameter.sensitive()) {
                contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_PARAMETER,
                        com.cryptocarver.model.help.HelpContext.PublicSelection.of(parameter.key()));
                if (parameter.options().isEmpty()) {
                    contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_OPTION, null);
                } else if (dynamicInspectorRenderer != null
                        && dynamicInspectorRenderer.getControl(parameter.key()) instanceof ComboBox<?> combo
                        && combo.getValue() instanceof String value && parameter.options().contains(value)) {
                    contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_OPTION,
                            com.cryptocarver.model.help.HelpContext.PublicSelection.of(
                                    com.cryptocarver.model.help.B05HelpCatalog.slug(value)));
                }
            } else {
                contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_PARAMETER, null);
                contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_OPTION, null);
            }
        } else {
            contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_PARAMETER, null);
            contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_OPTION, null);
        }
    }

    private void publishSelectedNodeHelpContext() {
        if (contextualHelpState == null || !"op_gen_process_designer".equals(contextualHelpState.current().operationId())) return;
        NodeDescriptor descriptor = selected == null ? null : NodeCatalog.getDescriptor(selected.type).orElse(null);
        String action = descriptor == null ? "" : com.cryptocarver.model.help.B05HelpCatalog.nodeActionId(descriptor.type());
        contextualHelpState.setAction(action);
        contextualHelpState.setField("");
        contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_PARAMETER, null);
        contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_OPTION, null);
        contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_TYPE,
                descriptor == null ? null : com.cryptocarver.model.help.HelpContext.PublicSelection.of(descriptor.type()));
    }

    private void refreshSelectedNodeHelpBindings() {
        clearSelectedNodeHelpBindings();
        if (!contextualHelpEnabled || dynamicInspectorRenderer == null || selected == null) return;
        NodeDescriptor descriptor = NodeCatalog.getDescriptor(selected.type).orElse(null);
        if (descriptor == null) return;
        nodeHelpButtons = new ContextualHelpButtonBinder(contextualHelpState, this::openProcessHelp,
                this::syncNodeParameterSelections);
        String action = com.cryptocarver.model.help.B05HelpCatalog.nodeActionId(descriptor.type());
        dynamicInspectorRenderer.getControls().forEach((key, control) -> {
            nodeHelpButtons.bind("op_gen_process_designer", "op_gen_process_designer", action, key, control);
            if (control instanceof ComboBox<?> rawCombo && !rawCombo.getItems().isEmpty()) {
                @SuppressWarnings("unchecked") ComboBox<String> combo = (ComboBox<String>) rawCombo;
                NodeParameter parameter = descriptor.parameters().stream().filter(item -> item.key().equals(key)).findFirst().orElse(null);
                if (parameter == null || parameter.sensitive()) return;
                ChangeListener<String> listener = (obs, oldValue, newValue) -> {
                    if (newValue == null || !parameter.options().contains(newValue) || !contextualHelpEnabled
                            || !"op_gen_process_designer".equals(contextualHelpState.current().operationId())) return;
                    contextualHelpState.setAction(action);
                    contextualHelpState.setField(key);
                    contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_PARAMETER,
                            com.cryptocarver.model.help.HelpContext.PublicSelection.of(key));
                    contextualHelpState.setSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_OPTION,
                            com.cryptocarver.model.help.HelpContext.PublicSelection.of(
                                    com.cryptocarver.model.help.B05HelpCatalog.slug(newValue)));
                };
                combo.valueProperty().addListener(listener);
                nodeOptionContextListeners.put(combo, listener);
            }
        });
        nodeHelpButtons.setActiveRoute("op_gen_process_designer");
        nodeHelpButtons.setEnabled(com.cryptocarver.model.AppSettings.getInstance().isContextualHelpEnabled());
    }

    private void clearSelectedNodeHelpBindings() {
        nodeOptionContextListeners.forEach((combo, listener) -> combo.valueProperty().removeListener(listener));
        nodeOptionContextListeners.clear();
        if (nodeHelpButtons != null) { nodeHelpButtons.close(); nodeHelpButtons = null; }
    }

    private ProcessCanvasEventsCoordinator processCanvasEventsCoordinator() {
        if (processCanvasEventsCoordinator == null) processCanvasEventsCoordinator = new ProcessCanvasEventsCoordinator();
        return processCanvasEventsCoordinator;
    }

    private ProcessCanvasEventsCoordinator.View canvasEventsView() {
        return new ProcessCanvasEventsCoordinator.View(() -> workflowCanvas, () -> currentZoom, this::setZoom,
                this::handleDeleteSelected, this::handleUndo, this::handleRedo, this::handleDuplicateSelected,
                () -> selected, () -> { selected = null; selectedNodeIds.clear(); selectedConnection = null; },
                this::updateSelectionUi, this::redraw, this::updateCanvasGeometry,
                connectionCoordinator::isDragging, connectionCoordinator::dragSourceNode,
                () -> connectionCoordinator.interactiveCurve() != null,
                this::cancelConnectionDrag, this::updateInteractiveCurve);
    }

    private void initCanvasEventHandlers() { processCanvasEventsCoordinator().initCanvasEventHandlers(canvasEventsView()); }

    // --- Searchable Palette ---
    private ProcessPaletteCoordinator processPaletteCoordinator() {
        if (processPaletteCoordinator == null) processPaletteCoordinator = new ProcessPaletteCoordinator();
        return processPaletteCoordinator;
    }

    private ProcessPaletteCoordinator.View paletteView() {
        return new ProcessPaletteCoordinator.View(() -> paletteItemsContainer, this::t,
                () -> nodes.size(), this::addBlock, this::dropBlock, this::hintDrop, node -> { select(nextToEdit(node)); redraw(); }, this::bindPaletteNodeHelp);
    }

    private void buildPalette() {
        if (paletteHelpButtons != null) { paletteHelpButtons.close(); paletteHelpButtons = null; }
        processPaletteCoordinator().buildPalette(paletteView(), paletteSearchField == null ? null : paletteSearchField.getText());
    }

    private void filterPalette(String filter) {
        if (paletteHelpButtons != null) { paletteHelpButtons.close(); paletteHelpButtons = null; }
        processPaletteCoordinator().filterPalette(paletteView(), filter);
    }

    private void bindPaletteNodeHelp(NodeDescriptor descriptor, VBox target) {
        if (!contextualHelpEnabled || contextualHelpState == null || target == null) return;
        if (paletteHelpButtons == null)
            paletteHelpButtons = new ContextualHelpButtonBinder(contextualHelpState, this::openProcessHelp);
        String action = com.cryptocarver.model.help.B05HelpCatalog.nodeActionId(descriptor.type());
        target.setFocusTraversable(true); // palette entries are help targets: reachable by keyboard
        paletteHelpButtons.bind("op_gen_process_designer", "op_gen_process_designer", action, "node_purpose", target,
                next -> next.withSelection(com.cryptocarver.model.help.HelpContext.Selection.PROCESS_NODE_TYPE,
                        com.cryptocarver.model.help.HelpContext.PublicSelection.of(descriptor.type())));
        paletteHelpButtons.setActiveRoute("op_gen_process_designer");
        paletteHelpButtons.setEnabled(contextualHelpEnabled
                && com.cryptocarver.model.AppSettings.getInstance().isContextualHelpEnabled());
    }

    // --- Expandable Canvas Geometry ---
    public void updateCanvasGeometry() {
        if (workflowCanvas == null) return;
        double maxX = 1200;
        double maxY = 800;
        for (ProcessDefinition.Node n : nodes) {
            maxX = Math.max(maxX, n.x + ProcessBlockGeometry.WIDTH + 270);
            maxY = Math.max(maxY, n.y + ProcessBlockGeometry.height(n) + 250);
        }
        workflowCanvas.setPrefWidth(maxX);
        workflowCanvas.setPrefHeight(maxY);
        workflowCanvas.setMinWidth(maxX);
        workflowCanvas.setMinHeight(maxY);
    }

    // --- Zoom & Pan ---
    public void setZoom(double zoom) {
        currentZoom = Math.max(0.25, Math.min(4.0, zoom));
        canvasScale.setX(currentZoom);
        canvasScale.setY(currentZoom);
        if (resetZoomButton != null) {
            resetZoomButton.setText(Math.round(currentZoom * 100) + "%");
        }
    }

    public double getZoom() {
        return currentZoom;
    }

    @FXML public void handleZoomIn() { setZoom(currentZoom + 0.15); }
    @FXML public void handleZoomOut() { setZoom(currentZoom - 0.15); }
    @FXML public void handleResetZoom() { setZoom(1.0); }

    @FXML public void handleZoomFit() {
        if (nodes.isEmpty() || designerWorkspace == null) {
            setZoom(1.0);
            return;
        }
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
        double maxX = 0, maxY = 0;
        for (ProcessDefinition.Node n : nodes) {
            minX = Math.min(minX, n.x);
            minY = Math.min(minY, n.y);
            maxX = Math.max(maxX, n.x + 180);
            maxY = Math.max(maxY, n.y + 90);
        }
        double vpW = designerWorkspace.getViewportBounds().getWidth();
        double vpH = designerWorkspace.getViewportBounds().getHeight();
        if (vpW <= 0) vpW = 800;
        if (vpH <= 0) vpH = 500;
        double scaleX = (vpW - 40) / Math.max(100, maxX - minX + 40);
        double scaleY = (vpH - 40) / Math.max(100, maxY - minY + 40);
        setZoom(Math.min(scaleX, scaleY));
    }

    @FXML public void handleSnapToGridToggled() {
        snapToGrid = snapToGridCheck == null || snapToGridCheck.isSelected();
    }

    // --- Undo / Redo Command Pattern ---
    public void executeCommand(DesignerCommand command) {
        undoRedoCoordinator.execute(command);
    }

    private void recordStateChange(String desc, ProcessDefinition before) {
        forgetRunFailure();
        recordEdits(before);
        undoRedoCoordinator.recordStateChange(desc, before, undoRedoView());
    }

    @FXML public void handleUndo() { recordEdits(toDefinition()); undoRedoCoordinator.undo(undoRedoView()); }

    @FXML public void handleRedo() { recordEdits(toDefinition()); undoRedoCoordinator.redo(undoRedoView()); }

    private ProcessUndoRedoCoordinator.View undoRedoView() {
        return new ProcessUndoRedoCoordinator.View(this::toDefinition, this::load);
    }

    // --- Duplicate & Tidy Layout ---
    @FXML public void handleDuplicateSelected() { layoutCoordinator.duplicateSelected(layoutView()); }

    @FXML public void handleTidyLayout() { layoutCoordinator.tidyLayout(layoutView()); }

    private ProcessLayoutCoordinator.View layoutView() {
        return new ProcessLayoutCoordinator.View(() -> selected, this::toDefinition, nodes::add,
                this::select, () -> { updateCanvasGeometry(); redraw(); }, this::recordStateChange);
    }

    // --- Detached Window & Focus Mode ---
    @FXML public void handleOpenWindow() {
        if (processDesignerRoot == null) return;
        javafx.scene.Node content = processDesignerRoot.getContent();
        if (content == null) return;

        Label placeholder = new Label(t("module.process.windowPlaceholder"));
        placeholder.getStyleClass().add("helper-text");
        placeholder.setPadding(new javafx.geometry.Insets(30));
        processDesignerRoot.setContent(placeholder);

        Stage owner = (processDesignerRoot.getScene() != null && processDesignerRoot.getScene().getWindow() instanceof Stage s) ? s : null;
        ProcessDesignerWindow.open(owner, content, t("module.process.title"), () -> {
            processDesignerRoot.setContent(content);
        });
    }

    @FXML public void handleToggleFocusMode() {
        focusMode = !focusMode;
        if (focusModeButton != null) {
            focusModeButton.setText(focusMode ? t("module.process.exitFocusMode") : t("module.process.focusMode"));
        }
        if (focusMode) {
            if (designerSplitPane != null) designerSplitPane.setDividerPositions(0.0, 1.0);
        } else {
            if (designerSplitPane != null) designerSplitPane.setDividerPositions(0.18, 0.76);
        }
    }

    // --- Node Selection & Descriptor Inspector ---
    void select(ProcessDefinition.Node node) { selectionCoordinator.select(selectionView(), node); }

    private ProcessSelectionCoordinator.View selectionView() {
        return new ProcessSelectionCoordinator.View(
                () -> nodes,
                () -> connections,
                () -> selectedNodeIds,
                () -> selected,
                node -> { selected = node; publishSelectedNodeHelpContext(); },
                () -> selectedConnection,
                connection -> selectedConnection = connection,
                this::saveSelectedNodeSettings,
                () -> selectedNodeLabel,
                () -> nodeNameFieldGroup,
                () -> nodeNameField,
                () -> dynamicInspectorContainer,
                () -> transientSecrets,
                renderer -> { dynamicInspectorRenderer = renderer; recordTextEditsWhenLeft(renderer); refreshSelectedNodeHelpBindings(); },
                this::updateRepresentationContract,
                key -> settingChanged(!(getInspectorControl(key) instanceof TextInputControl)),
                this::redraw,
                () -> connectSelectedButton,
                () -> connectMenuButton,
                () -> reverseConnectionButton,
                () -> reverseConnectionToolbarButton,
                () -> deleteSelectedButton,
                this::orderedConnectionPair,
                this::outputRepresentationOf,
                this::connectionBetweenSelectedNodes,
                this::nodeLabel,
                this::portLabel,
                this::connectToPort,
                key -> t(key));
    }

    /** Every change is applied as it is made; this one closes it, so that it is one step to undo. */
    private void saveSelectedNodeSettings() {
        if (selected != null) {
            applyEdits();
            updateRepresentationContract(selected);
        }
        recordEdits(toDefinition());
    }

    /** Takes what the inspector says into the selected block, without a step to undo yet. */
    private void applyEdits() {
        if (selected == null) return;
        if (editedFrom == null) editedFrom = snapshot(toDefinition());
        if (nodeNameField != null && !nodeNameField.getText().isBlank()) {
            selected.label = nodeNameField.getText().trim();
            selectedNodeLabel.setText(ProcessSelectionCoordinator.titleOf(selected, this::t));
        }
        if (dynamicInspectorRenderer != null && dynamicInspectorRenderer.edits(selected)) {
            Map<String, char[]> sec = transientSecrets.computeIfAbsent(selected.id, k -> new HashMap<>());
            dynamicInspectorRenderer.save(selected, sec);
        }
    }

    /** @param complete whether the change is whole, as an option is; what is typed is once the field is left */
    private void settingChanged(boolean complete) {
        if (selected == null) return;
        forgetRunFailure();
        applyEdits();
        if (complete) recordEdits(toDefinition());
        redraw();
    }

    private void recordTextEditsWhenLeft(NodeInspectorRenderer renderer) {
        renderer.getControls().values().stream().filter(TextInputControl.class::isInstance).forEach(this::recordEditsWhenLeft);
    }

    private void recordEditsWhenLeft(Control field) {
        field.focusedProperty().addListener((observed, before, focused) -> { if (!focused) recordEdits(toDefinition()); });
    }

    /** One step to undo for what the inspector has changed until {@code after}. */
    private void recordEdits(ProcessDefinition after) {
        ProcessDefinition before = editedFrom;
        editedFrom = null;
        if (before == null) return;
        boolean changed = before.nodes.stream().anyMatch(old -> after.nodes.stream().anyMatch(now -> now.id.equals(old.id)
                && (!Objects.equals(now.label, old.label) || !settingsOf(now).equals(settingsOf(old)))));
        if (changed) undoRedoCoordinator.recordStateChange("Change configuration", before, after);
    }

    /** A setting that a saved process does not mention has its default value: writing it down changes nothing. */
    private static Map<String, String> settingsOf(ProcessDefinition.Node node) {
        Map<String, String> settings = NodeCatalog.defaultConfiguration(node.type);
        settings.putAll(node.configuration);
        return settings;
    }

    public Control getInspectorControl(String key) {
        return dynamicInspectorRenderer != null ? dynamicInspectorRenderer.getControl(key) : null;
    }

    public VBox getInspectorGroup(String key) {
        return dynamicInspectorRenderer != null ? dynamicInspectorRenderer.getGroup(key) : null;
    }

    // --- Redraw and Node/Connection Rendering ---
    void redraw() {
        reviewProblems();
        processCanvasRenderer().redraw(canvasView());
        updateRepresentationContract(selected);
    }

    private ProcessCanvasRenderer processCanvasRenderer() {
        if (processCanvasRenderer == null) processCanvasRenderer = new ProcessCanvasRenderer();
        return processCanvasRenderer;
    }

    private ProcessCanvasRenderer.View canvasView() {
        return new ProcessCanvasRenderer.View(
                () -> workflowCanvas,
                () -> nodes,
                () -> connections,
                this::toDefinition,
                () -> selectedNodeIds,
                () -> selected,
                () -> selectedConnection,
                this::selectConnection,
                () -> snapToGrid,
                connectionCoordinator::isDragging,
                connectionCoordinator::dragSourceNode,
                this::select,
                this::startConnectionDrag,
                this::updateInteractiveCurve,
                this::cancelConnectionDrag,
                this::completeConnectionDragToPort,
                (from, to) -> completeConnectionDrag(from, to),
                (from, to, screenX, screenY) -> completeConnectionDrag(from, to, screenX, screenY),
                this::updateCanvasGeometry,
                () -> validationCounter++,
                this::recordStateChange,
                this::portLabel,
                this::problemOf);
    }

    private void startConnectionDrag(ProcessDefinition.Node sourceNode) { connectionCoordinator.startConnectionDrag(connectionView(), sourceNode); }

    private void updateInteractiveCurve(double startX, double startY, double endX, double endY) { connectionCoordinator.updateInteractiveCurve(connectionView(), startX, startY, endX, endY); }

    void cancelConnectionDrag() { connectionCoordinator.cancelConnectionDrag(connectionView()); }

    void completeConnectionDragToPort(ProcessDefinition.Node from, ProcessDefinition.Node to, String targetPort) { connectionCoordinator.completeConnectionDragToPort(connectionView(), from, to, targetPort); }

    void completeConnectionDrag(ProcessDefinition.Node from, ProcessDefinition.Node to) { connectionCoordinator.completeConnectionDrag(connectionView(), from, to); }

    void completeConnectionDrag(ProcessDefinition.Node from, ProcessDefinition.Node to, double screenX, double screenY) { connectionCoordinator.completeConnectionDrag(connectionView(), from, to, screenX, screenY); }

    private ProcessConnectionCoordinator.View connectionView() {
        return new ProcessConnectionCoordinator.View(
                () -> nodes,
                () -> connections,
                () -> selectedNodeIds,
                () -> selected,
                node -> selected = node,
                () -> workflowCanvas,
                () -> processCanvasRenderer().inputPortHandles(),
                this::outputRepresentationOf,
                processCanvasRenderer()::updateCurveControls,
                this::toDefinition,
                this::orderedConnectionPair,
                this::nodeLabel,
                this::portLabel,
                this::t,
                () -> executionOutputArea,
                this::updateSelectionUi,
                this::redraw,
                this::recordStateChange);
    }

    void selectConnection(ProcessDefinition.Connection connection) {
        saveSelectedNodeSettings();
        selected = null;
        selectedNodeIds.clear();
        selectedConnection = connection;
        selectedNodeLabel.setText(UiText.localize("Connection: " + nodeLabel(connection.from) + " → " + nodeLabel(connection.to)));
        if (nodeNameFieldGroup != null) {
            nodeNameFieldGroup.setVisible(false);
            nodeNameFieldGroup.setManaged(false);
        }
        if (dynamicInspectorContainer != null) {
            dynamicInspectorContainer.getChildren().clear();
        }
        updateSelectionUi();
        redraw();
    }

    // --- Node and Connection Management ---
    private ProcessDefinition.Node addNode(String type, String label, double x, double y) {
        ProcessDefinition before = toDefinition();
        ProcessDefinition.Node node = new ProcessDefinition.Node(UUID.randomUUID().toString(), type, label, x, y);
        node.configuration.putAll(NodeCatalog.defaultConfiguration(type));
        nodes.add(node);
        updateCanvasGeometry();
        redraw();
        recordStateChange("Add node " + type, before);
        return node;
    }

    /** Adds a block of the list next to the selected one and connects them, when they fit. */
    private ProcessDefinition.Node addBlock(String type, String label, double x, double y) {
        return addWith(type, label, x, y, (source, node) -> {
            if (connectToSelected(source, node)) {
                node.x = source.x + BLOCK_STEP;
            } else if (feedSelected(node, source)) {
                double missing = BLOCK_STEP + 20 - source.x;
                if (missing > 0) nodes.stream().filter(other -> other != node).forEach(other -> other.x += missing);
                node.x = source.x - BLOCK_STEP;
            } else {
                return;
            }
            node.y = source.y;
            while (nodes.stream().anyMatch(other -> other != node && ProcessBlockGeometry.collide(node, other))) node.y += 20;
        });
    }

    /** Adds a block where it is dropped: inside the connection that passes there, or after the selected block. */
    private ProcessDefinition.Node dropBlock(String type, String label, double x, double y) {
        ProcessDefinition.Connection connection = processCanvasRenderer().connectionAt(workflowCanvas, x, y);
        return addWith(type, label, Math.max(0, x - ProcessBlockGeometry.WIDTH / 2), Math.max(0, y - 35), (source, node) -> {
            if (connection == null) {
                if (!connectToSelected(source, node)) feedSelected(node, source);
            } else if (connectionCoordinator.insert(connectionView(), connection, node)) {
                makeRoom(connection, node);
                selectedNodeIds.clear();
            } else if (executionOutputArea != null) {
                executionOutputArea.setText(t("module.process.feedback.notInserted", node.label,
                        nodeLabel(connection.from), nodeLabel(connection.to)));
            }
        });
    }

    private void hintDrop(boolean over, double x, double y) {
        processCanvasRenderer().markDropTarget(workflowCanvas,
                over ? processCanvasRenderer().connectionAt(workflowCanvas, x, y) : null, selectedConnection);
    }

    private ProcessDefinition.Node addWith(String type, String label, double x, double y,
            java.util.function.BiConsumer<ProcessDefinition.Node, ProcessDefinition.Node> connect) {
        saveSelectedNodeSettings();
        ProcessDefinition before = snapshot(toDefinition());
        ProcessDefinition.Node node = new ProcessDefinition.Node(UUID.randomUUID().toString(), type, label, x, y);
        node.configuration.putAll(NodeCatalog.defaultConfiguration(type));
        nodes.add(node);
        connect.accept(selected, node);
        updateCanvasGeometry();
        redraw();
        recordStateChange("Add node " + type, before);
        return node;
    }

    private boolean connectToSelected(ProcessDefinition.Node source, ProcessDefinition.Node node) {
        if (source == null || isOutputNode(source) || !connectionCoordinator.connectNew(connectionView(), source, node)) return false;
        selectedNodeIds.clear();
        return true;
    }

    /** A key, a nonce or a text added with the block that waits for it selected goes into that block. */
    private boolean feedSelected(ProcessDefinition.Node node, ProcessDefinition.Node target) {
        if (target == null || !ProcessBlockGeometry.ports(node).isEmpty()
                || !connectionCoordinator.connectNew(connectionView(), node, target)) return false;
        selectedNodeIds.clear();
        return true;
    }

    /** What stays selected after adding a block: a generator needs nothing more, so the block it feeds goes on. */
    private ProcessDefinition.Node nextToEdit(ProcessDefinition.Node added) {
        if ("CONSOLE_INPUT".equals(added.type) || "FILE_INPUT".equals(added.type)
                || !ProcessBlockGeometry.ports(added).isEmpty()) return added;
        return connections.stream().filter(connection -> connection.from.equals(added.id)).findFirst()
                .flatMap(connection -> nodes.stream().filter(node -> node.id.equals(connection.to)).findFirst()).orElse(added);
    }

    /** Puts an inserted block between its two neighbours and moves what is to the right when it does not fit. */
    private void makeRoom(ProcessDefinition.Connection split, ProcessDefinition.Node node) {
        ProcessDefinition.Node from = nodes.stream().filter(n -> n.id.equals(split.from)).findFirst().orElseThrow();
        ProcessDefinition.Node to = nodes.stream().filter(n -> n.id.equals(split.to)).findFirst().orElseThrow();
        if (to.x <= from.x) return;
        double edge = to.x;
        double missing = 2 * BLOCK_STEP - (edge - from.x);
        if (missing <= 0) return;
        node.x = from.x + BLOCK_STEP;
        node.y = Math.round((from.y + to.y) / 20) * 10;
        nodes.stream().filter(other -> other != node && other != from && other.x >= edge).forEach(other -> other.x += missing);
    }

    ProcessDefinition toDefinition() {
        ProcessDefinition definition = new ProcessDefinition();
        definition.name = processNameField != null ? processNameField.getText().trim() : "Untitled process";
        definition.nodes = new ArrayList<>(nodes);
        definition.connections = new ArrayList<>(connections);
        return definition;
    }

    static ProcessDefinition snapshot(ProcessDefinition def) {
        return ProcessUndoRedoCoordinator.snapshot(def);
    }

    ProcessDefinition toExecutableDefinition() {
        ProcessDefinition execDef = snapshot(toDefinition());
        for (ProcessDefinition.Node n : execDef.nodes) {
            Map<String, char[]> sec = transientSecrets.get(n.id);
            if (sec != null) {
                sec.forEach((k, v) -> {
                    if (v != null && v.length > 0) {
                        n.configuration.put(k, new String(v));
                    }
                });
            }
        }
        return execDef;
    }

    public Map<String, char[]> getTransientSecrets(String nodeId) {
        return transientSecrets.get(nodeId);
    }

    public char[] getTransientSecret(String nodeId, String key) {
        Map<String, char[]> sec = transientSecrets.get(nodeId);
        return sec != null ? sec.get(key) : null;
    }

    private void load(ProcessDefinition definition) {
        if (processNameField != null) processNameField.setText(normalizedProcessName(definition.name));
        nodes.clear();
        nodes.addAll(definition.nodes);
        connections.clear();
        connections.addAll(definition.connections);
        selected = null;
        selectedConnection = null;
        selectedNodeIds.clear();
        transientSecrets.clear();
        forgetRunFailure();
        updateSelectionUi();
        updateCanvasGeometry();
        redraw();
    }

    /** Another process: neither the last run nor the inspector goes on showing the one before. */
    private void open(ProcessDefinition definition) {
        load(definition);
        clearRunPanel();
        if (!nodes.isEmpty()) select(nodes.get(0));
        redraw();
    }

    private void loadPreset(ProcessDefinition preset) {
        open(preset);
        if (executionOutputArea != null) {
            executionOutputArea.setText(t("module.process.presetLoaded", preset.name));
        }
    }

    private String normalizedProcessName(String name) {
        return name == null || name.isBlank() ? "Untitled process" : name.trim();
    }

    private static String safeProcessFileName(String processName) {
        String safe = processName.replaceAll("[^a-zA-Z0-9._-]+", "-").replaceAll("^-+|-+$", "");
        return safe.isBlank() ? "process" : safe;
    }

    /** What reaches the block and what comes out of it, as it is connected and set up now. */
    private void updateRepresentationContract(ProcessDefinition.Node node) {
        if (nodeProblemLabel != null) show(nodeProblemLabel, node == null ? null : problemOf(node.id));
        if (inputContractLabel == null || outputContractLabel == null || node == null) return;
        FlowRepresentations flow = new FlowRepresentations(toDefinition());
        com.cryptocarver.model.process.ProcessNodeHandler.PortDefinition port = FlowRepresentations.mainInput(node);
        Map<String, Representation> inputs = flow.inputs(node);
        boolean connected = port != null && inputs.containsKey(port.name());
        show(inputContractLabel, port == null ? null : connected
                ? t("module.process.flow.input", formatName(inputs.get(port.name()))) : t("module.process.flow.inputMissing"));
        // Nothing comes out of a block that waits for its data and writes it as it comes.
        boolean unknown = isOutputNode(node) && !connected
                && com.cryptocarver.model.process.OutputFormat.representation(node, null) == null;
        show(outputContractLabel, unknown ? null : t("module.process.flow.output", formatName(flow.output(node))));
    }

    private static void show(Label label, String text) {
        label.setText(text == null ? "" : text);
        label.setVisible(text != null);
        label.setManaged(text != null);
    }

    private static String formatName(Representation representation) {
        return representation == null ? "—" : UiText.localize(representation.name()).replace('_', ' ');
    }

    private void updateSelectionUi() { selectionCoordinator.updateSelectionUi(selectionView()); }

    private Representation outputRepresentationOf(ProcessDefinition.Node node) {
        return new FlowRepresentations(toDefinition()).output(node);
    }

    private String nodeLabel(String id) {
        return nodes.stream().filter(n -> n.id.equals(id)).findFirst().map(n -> n.label).orElse(id);
    }

    private List<String> orderedConnectionPair() {
        List<String> pair = new ArrayList<>(selectedNodeIds);
        if (pair.size() != 2) return pair;
        ProcessDefinition.Node first = nodes.stream().filter(n -> n.id.equals(pair.get(0))).findFirst().orElse(null);
        ProcessDefinition.Node second = nodes.stream().filter(n -> n.id.equals(pair.get(1))).findFirst().orElse(null);
        if (first == null || second == null) return pair;
        if ((isOutputNode(first) && !isOutputNode(second)) || (isInputNode(second) && !isInputNode(first))) {
            return List.of(second.id, first.id);
        }
        return pair;
    }

    private static boolean isInputNode(ProcessDefinition.Node node) {
        return "CONSOLE_INPUT".equals(node.type) || "FILE_INPUT".equals(node.type)
                || "RANDOM_BYTES".equals(node.type) || "AES_KEY_GENERATE".equals(node.type)
                || "KDF_PBKDF2".equals(node.type) || "RSA_KEYPAIR_GENERATE".equals(node.type);
    }

    private static boolean isOutputNode(ProcessDefinition.Node node) {
        return "CONSOLE_OUTPUT".equals(node.type) || "FILE_OUTPUT".equals(node.type);
    }

    private ProcessDefinition.Connection connectionBetweenSelectedNodes() {
        if (selectedNodeIds.size() != 2) return null;
        List<String> pair = orderedConnectionPair();
        String source = pair.get(0);
        String destination = pair.get(1);
        return connections.stream().filter(c -> (c.from.equals(source) && c.to.equals(destination))
                || (c.from.equals(destination) && c.to.equals(source))).findFirst().orElse(null);
    }

    private void connectToPort(String targetPort) { connectionCoordinator.connectToPort(connectionView(), targetPort); }

    @FXML public void handleConnectSelected() { connectToPort(null); }
    public void handleSaveNodeSettings() { saveSelectedNodeSettings(); redraw(); }

    @FXML public void handleDeleteSelected() {
        ProcessDefinition before = toDefinition();
        ProcessDefinition.Connection connection = selectedConnection != null ? selectedConnection : connectionBetweenSelectedNodes();
        if (connection != null) {
            connections.remove(connection);
            executionOutputArea.setText(t("module.process.deletedConnection", portLabel(connection.targetPort)));
            selectedConnection = null;
            updateSelectionUi();
            redraw();
            recordStateChange("Delete connection", before);
            return;
        }
        if (selected == null) return;
        connections.removeIf(c -> c.from.equals(selected.id) || c.to.equals(selected.id));
        nodes.remove(selected);
        processCanvasRenderer().removeView(selected.id);
        selectedNodeIds.remove(selected.id);
        transientSecrets.remove(selected.id);
        selected = null;
        updateSelectionUi();
        redraw();
        recordStateChange("Delete node", before);
    }

    @FXML public void handleReverseSelectedConnection() {
        ProcessDefinition before = snapshot(toDefinition());
        ProcessDefinition.Connection connection = selectedConnection != null ? selectedConnection : connectionBetweenSelectedNodes();
        if (connection == null) return;
        String previousSource = connection.from;
        connection.from = connection.to;
        connection.to = previousSource;
        selectedConnection = connection;
        selectedNodeIds.clear();
        selected = null;
        selectedNodeLabel.setText(t("module.process.feedback.connectionReversed", nodeLabel(connection.from), nodeLabel(connection.to)));
        executionOutputArea.setText(t("module.process.connectionReversed"));
        updateSelectionUi();
        redraw();
        recordStateChange("Reverse connection", before);
    }

    @FXML public void handleClearCanvas() {
        ProcessDefinition before = toDefinition();
        ModuleResetPolicy.apply(processDesignerRoot, ModuleResetPolicy.Action.CLEAR, () -> {
            nodes.clear();
            connections.clear();
            processCanvasRenderer().clearViews();
            selectedNodeIds.clear();
            selected = null;
            selectedConnection = null;
            transientSecrets.clear();
            clearRunPanel();
            if (workflowCanvas != null) workflowCanvas.getChildren().clear();
            updateSelectionUi();
            updateCanvasGeometry();
        }, null);
        if (processStatusLabel != null) processStatusLabel.setText(t("module.process.clearStatus"));
        recordStateChange("Clear canvas", before);
    }

    @FXML public void handleResetDefaults() {
        ModuleResetPolicy.apply(processDesignerRoot, ModuleResetPolicy.Action.RESET_DEFAULTS, null, () -> {
            handleClearCanvas();
            handleLoadSha256Preset();
        });
        if (processStatusLabel != null) processStatusLabel.setText(t("module.common.resetStatus"));
    }



    // --- Node adding shortcuts for UI & test parity ---
    @FXML public void handleAddConsoleInput() { addNode("CONSOLE_INPUT", UiText.localize("Console input"), 60, 180); }
    @FXML public void handleAddFileInput() { addNode("FILE_INPUT", "File input", 60, 180); }
    @FXML public void handleAddHash() { addNode("HASH", "SHA-256", 280, 180); }
    @FXML public void handleAddEncrypt() { addNode("ENCRYPT", "Encrypt", 280, 180); }
    @FXML public void handleAddDecrypt() { addNode("DECRYPT", "Decrypt", 280, 180); }
    @FXML public void handleAddSign() { addNode("SIGN", "Sign", 280, 180); }
    @FXML public void handleAddVerify() { addNode("VERIFY", "Verify", 280, 180); }
    @FXML public void handleAddMac() { addNode("MAC", "MAC", 280, 180); }
    @FXML public void handleAddWssEncryptBody() { addNode("WSS_ENCRYPT_BODY", "WSS Encrypt SOAP Body", 280, 180); }
    @FXML public void handleAddWssDecryptBody() { addNode("WSS_DECRYPT_BODY", "WSS Decrypt SOAP Body", 280, 180); }
    @FXML public void handleAddWssSignBody() { addNode("WSS_SIGN_BODY", "WSS Sign SOAP Body", 280, 180); }
    @FXML public void handleAddWssVerifySignature() { addNode("WSS_VERIFY_SIGNATURE", "WSS Verify Signature", 280, 180); }
    @FXML public void handleAddWssUsernameToken() { addNode("WSS_USERNAME_TOKEN_ADD", "Add WSS UsernameToken", 280, 180); }
    @FXML public void handleAddWssVerifyUsernameToken() { addNode("WSS_USERNAME_TOKEN_VERIFY", "Verify WSS UsernameToken", 280, 180); }
    @FXML public void handleAddAesKeyGenerate() { addNode("AES_KEY_GENERATE", UiText.localize("Generate AES key"), 180, 180); }
    @FXML public void handleAddPbkdf2() { addNode("KDF_PBKDF2", "PBKDF2", 240, 180); }
    @FXML public void handleAddRsaKeypairGenerate() { addNode("RSA_KEYPAIR_GENERATE", "Generate RSA key pair", 180, 180); }
    @FXML public void handleAddRandomBytes() { addNode("RANDOM_BYTES", "Random bytes", 60, 180); }
    @FXML public void handleAddBase64Encode() { addNode("BASE64_ENCODE", UiText.localize("Base64 Encode"), 250, 150); }
    @FXML public void handleAddBase64Decode() { addNode("BASE64_DECODE", "Base64 Decode", 250, 150); }
    @FXML public void handleAddBase64UrlEncode() { addNode("BASE64URL_ENCODE", "Base64URL Encode", 250, 150); }
    @FXML public void handleAddBase64UrlDecode() { addNode("BASE64URL_DECODE", "Base64URL Decode", 250, 150); }
    @FXML public void handleAddHexEncode() { addNode("HEX_ENCODE", "Hex encode", 280, 180); }
    @FXML public void handleAddHexDecode() { addNode("HEX_DECODE", "Hex decode", 280, 180); }
    @FXML public void handleAddUtf8Encode() { addNode("UTF8_ENCODE", "UTF-8 encode", 280, 180); }
    @FXML public void handleAddUtf8Decode() { addNode("UTF8_DECODE", "UTF-8 decode", 280, 180); }
    @FXML public void handleAddFileOutput() { addNode("FILE_OUTPUT", "File output", 500, 180); }
    @FXML public void handleAddConsoleOutput() { addNode("CONSOLE_OUTPUT", UiText.localize("Console output"), 500, 180); }

    @FXML public void handleToggleInspector() {
        inspectorVisible = !inspectorVisible;
        nodeInspector.setManaged(inspectorVisible);
        nodeInspector.setVisible(inspectorVisible);
        if (inspectorVisible) {
            nodeInspector.setMinWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            nodeInspector.setPrefWidth(280);
            nodeInspector.setMaxWidth(Double.MAX_VALUE);
            if (designerSplitPane != null) designerSplitPane.setDividerPositions(0.18, 0.76);
            inspectorToggleButton.setText(t("module.process.hideInspector"));
        } else {
            nodeInspector.setMinWidth(0);
            nodeInspector.setPrefWidth(0);
            nodeInspector.setMaxWidth(0);
            if (designerSplitPane != null) designerSplitPane.setDividerPositions(0.18, 1.0);
            inspectorToggleButton.setText(t("module.process.showInspector"));
        }
    }

    @FXML public void handleOpenExpandedExecutionResult() {
        String trace = executionOutputArea == null ? "" : executionOutputArea.getText();
        if (trace == null || trace.isBlank()) {
            dialogService.info("Process Designer", t("module.process.runBeforeExpand"));
            return;
        }
        javafx.stage.Window owner = workflowCanvas == null || workflowCanvas.getScene() == null ? null : workflowCanvas.getScene().getWindow();
        processExecutionCoordinator().showExpandedResult(owner, trace);
    }

    public void selectNodeById(String nodeId) {
        selectionCoordinator.selectNodeById(selectionView(), nodeId);
    }

    // --- Presets ---
    @FXML public void handleLoadSha256Preset() {
        ProcessDefinition preset = new ProcessDefinition();
        preset.name = UiText.localize("SHA-256 text digest");
        ProcessDefinition.Node input = new ProcessDefinition.Node("input", "CONSOLE_INPUT", UiText.localize("Console input"), 60, 160);
        input.configuration.put("value", "Hello, CryptoForge");
        ProcessDefinition.Node hash = new ProcessDefinition.Node("hash", "HASH", "SHA-256", 260, 160);
        hash.configuration.put("algorithm", "SHA-256");
        ProcessDefinition.Node output = new ProcessDefinition.Node("output", "CONSOLE_OUTPUT", UiText.localize("Console output"), 460, 160);
        preset.nodes.addAll(List.of(input, hash, output));
        preset.connections.add(new ProcessDefinition.Connection("input", "hash", "payload"));
        preset.connections.add(new ProcessDefinition.Connection("hash", "output", "input"));
        loadPreset(preset);
    }

    @FXML public void handleLoadBase64Preset() {
        ProcessDefinition preset = new ProcessDefinition();
        preset.name = UiText.localize("Base64 text encode");
        ProcessDefinition.Node input = new ProcessDefinition.Node("input", "CONSOLE_INPUT", UiText.localize("Console input"), 60, 160);
        input.configuration.put("value", "Hello, CryptoForge");
        ProcessDefinition.Node encode = new ProcessDefinition.Node("encode", "BASE64_ENCODE", UiText.localize("Base64 Encode"), 260, 160);
        ProcessDefinition.Node output = new ProcessDefinition.Node("output", "CONSOLE_OUTPUT", UiText.localize("Console output"), 460, 160);
        preset.nodes.addAll(List.of(input, encode, output));
        preset.connections.add(new ProcessDefinition.Connection("input", "encode", "input"));
        preset.connections.add(new ProcessDefinition.Connection("encode", "output", "input"));
        loadPreset(preset);
    }

    @FXML public void handleLoadAesGcmRoundTripPreset() {
        ProcessDefinition preset = new ProcessDefinition();
        preset.name = UiText.localize("AES-GCM encrypt and decrypt");
        ProcessDefinition.Node input = new ProcessDefinition.Node("input", "CONSOLE_INPUT", UiText.localize("Plaintext"), 40, 140);
        input.configuration.put("value", "Hello, CryptoForge");
        ProcessDefinition.Node key = new ProcessDefinition.Node("key", "AES_KEY_GENERATE", UiText.localize("Generate AES key"), 220, 300);
        key.configuration.put("keySize", "256");
        key.configuration.put("keyAlgorithm", "AES");
        ProcessDefinition.Node iv = new ProcessDefinition.Node("iv", "RANDOM_BYTES", UiText.localize("Random 12-byte IV"), 220, 40);
        iv.configuration.put("length", "12");
        ProcessDefinition.Node encrypt = new ProcessDefinition.Node("encrypt", "ENCRYPT", UiText.localize("Encrypt AES-GCM"), 410, 140);
        encrypt.configuration.put("algorithm", "AES/GCM/NoPadding");
        encrypt.configuration.put("keyFormat", "HEX");
        encrypt.configuration.put("generateNonce", "false");
        encrypt.configuration.put("outputFormat", "RAW");
        ProcessDefinition.Node decrypt = new ProcessDefinition.Node("decrypt", "DECRYPT", UiText.localize("Decrypt AES-GCM"), 620, 140);
        decrypt.configuration.put("algorithm", "AES/GCM/NoPadding");
        decrypt.configuration.put("keyFormat", "HEX");
        decrypt.configuration.put("generateNonce", "false");
        decrypt.configuration.put("outputFormat", "RAW");
        ProcessDefinition.Node decode = new ProcessDefinition.Node("decode", "UTF8_DECODE", UiText.localize("Decode UTF-8"), 820, 140);
        ProcessDefinition.Node output = new ProcessDefinition.Node("output", "CONSOLE_OUTPUT", UiText.localize("Recovered text"), 1000, 140);
        preset.nodes.addAll(List.of(input, key, iv, encrypt, decrypt, decode, output));
        preset.connections.add(new ProcessDefinition.Connection("input", "encrypt", "payload"));
        preset.connections.add(new ProcessDefinition.Connection("key", "encrypt", "key"));
        preset.connections.add(new ProcessDefinition.Connection("key", "decrypt", "key"));
        preset.connections.add(new ProcessDefinition.Connection("iv", "encrypt", "iv"));
        preset.connections.add(new ProcessDefinition.Connection("iv", "decrypt", "iv"));
        preset.connections.add(new ProcessDefinition.Connection("encrypt", "decrypt", "payload"));
        preset.connections.add(new ProcessDefinition.Connection("decrypt", "decode", "input"));
        preset.connections.add(new ProcessDefinition.Connection("decode", "output", "input"));
        loadPreset(preset);
    }

    @FXML public void handleLoadAesCmacPreset() {
        ProcessDefinition preset = new ProcessDefinition();
        preset.name = "AES-CMAC";
        ProcessDefinition.Node input = new ProcessDefinition.Node("input", "CONSOLE_INPUT", UiText.localize("Message"), 60, 140);
        input.configuration.put("value", "Hello, CryptoForge");
        ProcessDefinition.Node key = new ProcessDefinition.Node("key", "AES_KEY_GENERATE", UiText.localize("Generate AES key"), 260, 280);
        key.configuration.put("keySize", "256");
        key.configuration.put("keyAlgorithm", "AES");
        ProcessDefinition.Node mac = new ProcessDefinition.Node("mac", "MAC", "CMAC-AES", 420, 140);
        mac.configuration.put("algorithm", "CMAC-AES");
        mac.configuration.put("keyFormat", "HEX");
        ProcessDefinition.Node output = new ProcessDefinition.Node("output", "CONSOLE_OUTPUT", UiText.localize("CMAC output"), 640, 140);
        preset.nodes.addAll(List.of(input, key, mac, output));
        preset.connections.add(new ProcessDefinition.Connection("input", "mac", "payload"));
        preset.connections.add(new ProcessDefinition.Connection("key", "mac", "key"));
        preset.connections.add(new ProcessDefinition.Connection("mac", "output", "input"));
        loadPreset(preset);
    }

    // --- Save and Load Process Files ---
    @FXML public void handleSaveProcess() {
        saveSelectedNodeSettings();
        FileChooser chooser = new FileChooser();
        chooser.setTitle(UiText.localize("Save Process"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("CryptoForge Process (*.cfprocess.json)"), "*.cfprocess.json"));
        chooser.setInitialFileName(safeProcessFileName(normalizedProcessName(processNameField.getText())) + ".cfprocess.json");
        File file = chooser.showSaveDialog(workflowCanvas.getScene().getWindow());
        if (file == null) return;
        try {
            Files.writeString(file.toPath(), ProcessDefinitionCodec.serialize(toDefinition()), StandardCharsets.UTF_8);
            if (processStatusLabel != null) processStatusLabel.setText(t("module.process.saveSuccess", file.getName(), file.getParent()));
        } catch (Exception e) {
            fileFailed(t("module.process.saveFailed", e.getMessage()), e);
        }
    }

    /** The process on the canvas and its last run have nothing to do with a file that fails: they stay. */
    private void fileFailed(String reason, Exception cause) {
        if (reporter == null) executionOutputArea.setText(reason);
        else InlineValidationSupport.noResult(reporter, null, reason, null, cause);
    }

    public void setStatusReporter(StatusReporter reporter) { this.reporter = reporter; }

    @FXML public void handleLoadProcess() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(UiText.localize("Open Process"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(UiText.localize("CryptoForge Process (*.cfprocess.json)"), "*.cfprocess.json"));
        File file = chooser.showOpenDialog(workflowCanvas.getScene().getWindow());
        if (file == null) return;
        try {
            open(ProcessDefinitionCodec.deserialize(Files.readString(file.toPath(), StandardCharsets.UTF_8)));
        } catch (Exception e) {
            fileFailed(t("module.process.openFailed", e.getMessage()), e);
        }
    }

    // --- Dry Run & Execution ---
    @FXML public void handleDryRunProcess() { processExecutionCoordinator().dryRun(executionView()); }

    @FXML public void handleCancelProcess() { processExecutionCoordinator().cancel(executionView()); }

    @FXML public void handleRunProcess() { processExecutionCoordinator().run(executionView()); }

    private ProcessExecutionCoordinator processExecutionCoordinator() {
        if (processExecutionCoordinator == null) processExecutionCoordinator = new ProcessExecutionCoordinator();
        return processExecutionCoordinator;
    }

    private ProcessExecutionCoordinator.View executionView() {
        return new ProcessExecutionCoordinator.View(this::saveSelectedNodeSettings, this::toExecutableDefinition,
                () -> executionStatusTable, () -> stepCol, () -> stepNameCol, () -> operationCol,
                () -> inputCol, () -> outputCol, () -> statusCol, () -> durationCol, () -> inspectCol,
                () -> runProcessButton, () -> cancelProcessButton, () -> processProgressBar,
                () -> processStatusLabel, () -> executionOutputArea, () -> selected, this::getInspectorControl,
                this::nodeLabel, this::t, this::showProblems, files -> confirmOverwrite.test(files),
                () -> onNodeExecutionEvent, () -> onExecutionFinished);
    }

    /** Marks the blocks that stop the process, and opens the first one when it could not start. */
    private void showProblems(Map<String, String> found, boolean fromRun) {
        problems.clear();
        problems.putAll(found);
        problemsFromRun = fromRun;
        if (!problemsFromRun) found.keySet().stream().filter(this::isBlock).findFirst().ifPresent(this::openBlock);
        redraw();
    }

    private boolean isBlock(String id) { return nodes.stream().anyMatch(node -> node.id.equals(id)); }

    private void openBlock(String id) {
        selectedNodeIds.clear();
        selectNodeById(id);
    }

    /** What has been put right since the last check loses its mark; the rest keeps it, with what it needs now. */
    private void reviewProblems() {
        if (problems.isEmpty() || problemsFromRun) return;
        ProcessDefinition definition = toExecutableDefinition();
        Map<String, String> now = ProcessNotices.byBlock(com.cryptocarver.model.process.ProcessValidator.dryRun(definition));
        problems.keySet().retainAll(now.keySet());
        problems.replaceAll((id, before) -> now.get(id));
    }

    /** A failure while running cannot be checked again without running: any change to the process puts its mark away. */
    private void forgetRunFailure() {
        if (problemsFromRun) problems.clear();
        problemsFromRun = false;
    }

    private String problemOf(String id) {
        String problem = problems.get(id);
        return problem == null ? null : ProcessPortNames.localize(problem);
    }

    /** Asks before a run replaces files; the tests answer it. */
    java.util.function.Predicate<List<File>> confirmOverwrite = this::askOverwrite;

    private boolean askOverwrite(List<File> files) {
        javafx.stage.Window owner = workflowCanvas == null || workflowCanvas.getScene() == null ? null : workflowCanvas.getScene().getWindow();
        return dialogService.confirmDestructive(owner, t("module.process.overwrite.title"),
                t("module.process.overwrite.detail", files.stream().map(File::getPath).collect(java.util.stream.Collectors.joining("\n"))),
                t("module.process.overwrite.confirm"));
    }

    /** What the last run left on screen says nothing about another process. */
    private void clearRunPanel() {
        problems.clear();
        problemsFromRun = false;
        if (executionStatusTable != null) executionStatusTable.getItems().clear();
        if (executionOutputArea != null) executionOutputArea.clear();
        if (processProgressBar != null) processProgressBar.setProgress(0);
        if (processStatusLabel != null) processStatusLabel.setText("");
    }

    String renderExecutionResult(ProcessDefinition definition, Map<String, com.cryptocarver.model.process.FlowValue> result,
            java.util.Collection<NodeExecutionEvent> events, Exception failure) {
        return processExecutionCoordinator().renderExecutionResult(executionView(), definition, result, events, failure);
    }

    private void configureExecutionStatusTable() { processExecutionCoordinator().configureExecutionStatusTable(executionView()); }

    private String t(String key, Object... args) {
        try {
            return I18nService.getInstance().text(key, args);
        } catch (Exception ignored) {
            return key;
        }
    }

    private String portLabel(String name) { return ProcessPortNames.of(name); }
}
