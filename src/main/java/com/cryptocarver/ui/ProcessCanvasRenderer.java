package com.cryptocarver.ui;

import com.cryptocarver.model.process.FlowRepresentations;
import com.cryptocarver.model.process.NodeCatalog;
import com.cryptocarver.model.process.NodeDescriptor;
import com.cryptocarver.model.process.ProcessDefinition;
import com.cryptocarver.model.process.ProcessEngine;
import com.cryptocarver.model.process.ProcessNodeHandler;
import com.cryptocarver.model.process.Representation;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurve;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/** Draws process nodes, ports, and connections on the JavaFX canvas. */
final class ProcessCanvasRenderer {
    record PortHandleData(ProcessDefinition.Node node, ProcessNodeHandler.PortDefinition port) { }

    @FunctionalInterface
    interface InteractiveCurveUpdater {
        void update(double startX, double startY, double endX, double endY);
    }

    @FunctionalInterface
    interface PortDropHandler {
        void drop(ProcessDefinition.Node from, ProcessDefinition.Node to, String targetPort);
    }

    @FunctionalInterface
    interface ScreenDropHandler {
        void drop(ProcessDefinition.Node from, ProcessDefinition.Node to, double screenX, double screenY);
    }

    record View(Supplier<Pane> workflowCanvas,
                Supplier<List<ProcessDefinition.Node>> nodes,
                Supplier<List<ProcessDefinition.Connection>> connections,
                Supplier<ProcessDefinition> currentDefinition,
                Supplier<LinkedHashSet<String>> selectedNodeIds,
                Supplier<ProcessDefinition.Node> selectedNode,
                Supplier<ProcessDefinition.Connection> selectedConnection,
                Consumer<ProcessDefinition.Connection> selectConnection,
                Supplier<Boolean> snapToGrid,
                BooleanSupplier connectionDragging,
                Supplier<ProcessDefinition.Node> connectionDragSourceNode,
                Consumer<ProcessDefinition.Node> select,
                Consumer<ProcessDefinition.Node> startConnectionDrag,
                InteractiveCurveUpdater updateInteractiveCurve,
                Runnable cancelConnectionDrag,
                PortDropHandler completeConnectionDragToPort,
                BiConsumer<ProcessDefinition.Node, ProcessDefinition.Node> completeConnectionDrag,
                ScreenDropHandler completeConnectionDragAtScreen,
                Runnable updateCanvasGeometry,
                Runnable incrementValidationCounter,
                BiConsumer<String, ProcessDefinition> recordStateChange,
                Function<String, String> portLabel,
                Function<String, String> problem) {
        View {
            java.util.Objects.requireNonNull(workflowCanvas);
            java.util.Objects.requireNonNull(nodes);
            java.util.Objects.requireNonNull(connections);
            java.util.Objects.requireNonNull(currentDefinition);
            java.util.Objects.requireNonNull(selectedNodeIds);
            java.util.Objects.requireNonNull(selectedNode);
            java.util.Objects.requireNonNull(selectedConnection);
            java.util.Objects.requireNonNull(selectConnection);
            java.util.Objects.requireNonNull(snapToGrid);
            java.util.Objects.requireNonNull(connectionDragging);
            java.util.Objects.requireNonNull(connectionDragSourceNode);
            java.util.Objects.requireNonNull(select);
            java.util.Objects.requireNonNull(startConnectionDrag);
            java.util.Objects.requireNonNull(updateInteractiveCurve);
            java.util.Objects.requireNonNull(cancelConnectionDrag);
            java.util.Objects.requireNonNull(completeConnectionDragToPort);
            java.util.Objects.requireNonNull(completeConnectionDrag);
            java.util.Objects.requireNonNull(completeConnectionDragAtScreen);
            java.util.Objects.requireNonNull(updateCanvasGeometry);
            java.util.Objects.requireNonNull(incrementValidationCounter);
            java.util.Objects.requireNonNull(recordStateChange);
            java.util.Objects.requireNonNull(portLabel);
            java.util.Objects.requireNonNull(problem);
        }
    }

    private static final double DROP_REACH = 25;
    private final Map<String, StackPane> views = new LinkedHashMap<>();
    private final List<Circle> inputPortHandles = new ArrayList<>();

    void redraw(View view) {
        Pane workflowCanvas = view.workflowCanvas().get();
        if (workflowCanvas == null) return;
        workflowCanvas.getChildren().clear();
        views.clear();
        inputPortHandles.clear();

        Map<String, Representation> reps = new HashMap<>();
        try {
            view.incrementValidationCounter().run();
            // Validation normalizes default ports and derived flow markers, so it must only see a snapshot.
            reps = ProcessEngine.validate(ProcessUndoRedoCoordinator.snapshot(view.currentDefinition().get()));
        } catch (Exception ignored) { }

        FlowRepresentations flow = new FlowRepresentations(view.currentDefinition().get());
        for (ProcessDefinition.Connection connection : view.connections().get()) {
            ProcessDefinition.Node from = view.nodes().get().stream()
                    .filter(node -> node.id.equals(connection.from)).findFirst().orElse(null);
            ProcessDefinition.Node to = view.nodes().get().stream()
                    .filter(node -> node.id.equals(connection.to)).findFirst().orElse(null);
            if (from != null && to != null) addConnectionView(view, connection, from, to, flow);
        }

        for (ProcessDefinition.Node node : view.nodes().get()) {
            StackPane nodeView = createNodeView(view, node, reps.get(node.id));
            views.put(node.id, nodeView);
            workflowCanvas.getChildren().add(nodeView);
        }

        view.updateCanvasGeometry().run();
    }

    /** The connection that passes by a point of the canvas, or null. */
    ProcessDefinition.Connection connectionAt(Pane canvas, double x, double y) {
        CubicCurve nearest = null;
        double best = DROP_REACH;
        for (javafx.scene.Node child : canvas.getChildren()) {
            if (!(child instanceof CubicCurve curve) || !(curve.getUserData() instanceof ProcessDefinition.Connection)) continue;
            for (int step = 0; step <= 60; step++) {
                double t = step / 60.0;
                double u = 1 - t;
                double curveX = u * u * u * curve.getStartX() + 3 * u * u * t * curve.getControlX1()
                        + 3 * u * t * t * curve.getControlX2() + t * t * t * curve.getEndX();
                double curveY = u * u * u * curve.getStartY() + 3 * u * u * t * curve.getControlY1()
                        + 3 * u * t * t * curve.getControlY2() + t * t * t * curve.getEndY();
                double distance = Math.hypot(curveX - x, curveY - y);
                if (distance <= best) {
                    best = distance;
                    nearest = curve;
                }
            }
        }
        return nearest == null ? null : (ProcessDefinition.Connection) nearest.getUserData();
    }

    /** Marks the connection where the block being dragged would go; null marks none. */
    void markDropTarget(Pane canvas, ProcessDefinition.Connection target, ProcessDefinition.Connection selected) {
        for (javafx.scene.Node child : canvas.getChildren()) {
            if (!(child instanceof CubicCurve curve) || !(curve.getUserData() instanceof ProcessDefinition.Connection connection)) continue;
            boolean marked = connection == target || connection == selected;
            curve.getStyleClass().remove("active");
            if (marked) curve.getStyleClass().add("active");
            curve.setStrokeWidth(marked ? 4.0 : 2.5);
        }
    }

    void removeView(String nodeId) {
        views.remove(nodeId);
    }

    void clearViews() {
        views.clear();
    }

    List<Circle> inputPortHandles() {
        return inputPortHandles;
    }

    void updateCurveControls(CubicCurve curve) {
        double startX = curve.getStartX();
        double startY = curve.getStartY();
        double endX = curve.getEndX();
        double endY = curve.getEndY();
        double offset = Math.max(40, Math.abs(endX - startX) * 0.5);
        curve.setControlX1(startX + offset);
        curve.setControlY1(startY);
        curve.setControlX2(endX - offset);
        curve.setControlY2(endY);
    }

    private StackPane createNodeView(View view, ProcessDefinition.Node node, Representation rep) {
        Label label = new Label(node.label);
        label.setWrapText(true);
        label.setTextAlignment(TextAlignment.CENTER);
        label.setAlignment(Pos.CENTER);
        label.setMaxSize(135, 40);
        label.getStyleClass().add("process-block-name");
        StackPane.setAlignment(label, Pos.TOP_CENTER);
        StackPane.setMargin(label, new Insets(6, 0, 0, 0));

        // What kind of block it is and, once it is connected, what comes out of it.
        Label produces = new Label(rep == null ? "" : name(rep));
        produces.setGraphic(IconRegistry.processCategory(NodeCatalog.descriptor(node.type)
                .map(NodeDescriptor::category).orElse("")));
        produces.getStyleClass().add("process-block-output");
        StackPane.setAlignment(produces, Pos.BOTTOM_CENTER);
        StackPane.setMargin(produces, new Insets(0, 0, 6, 0));

        StackPane nodeView = new StackPane(label, produces);
        nodeView.setLayoutX(node.x);
        nodeView.setLayoutY(node.y);
        double height = ProcessBlockGeometry.height(node);
        nodeView.setPrefSize(ProcessBlockGeometry.WIDTH, height);

        List<ProcessNodeHandler.PortDefinition> ports = ProcessBlockGeometry.ports(node);
        for (int index = 0; index < ports.size(); index++) {
            ProcessNodeHandler.PortDefinition port = ports.get(index);
            double yOffset = ProcessBlockGeometry.portY(index, ports.size()) - height / 2;

            Circle inHandle = new Circle(5);
            inHandle.getStyleClass().add("process-port");
            inHandle.setTranslateX(-70);
            inHandle.setTranslateY(yOffset);
            inHandle.setUserData(new PortHandleData(node, port));

            String representations = port.acceptedRepresentations() == null || port.acceptedRepresentations().isEmpty()
                    ? UiText.localize("any")
                    : port.acceptedRepresentations().stream().map(accepted -> UiText.localize(accepted.name())).collect(Collectors.joining(", "));
            Tooltip.install(inHandle, new Tooltip(view.portLabel().apply(port.name()) + " (" + representations + ")"));

            inHandle.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
                if (view.connectionDragging().getAsBoolean()) {
                    ProcessDefinition.Node dragSource = view.connectionDragSourceNode().get();
                    if (!dragSource.id.equals(node.id)) {
                        view.completeConnectionDragToPort().drop(dragSource, node, port.name());
                    } else {
                        view.cancelConnectionDrag().run();
                    }
                    event.consume();
                }
            });

            nodeView.getChildren().add(inHandle);
            inputPortHandles.add(inHandle);

            if (ports.size() > 1) {
                Label inputLabel = new Label(view.portLabel().apply(port.name()));
                inputLabel.getStyleClass().add("process-port-name");
                inputLabel.setMaxWidth(ProcessBlockGeometry.WIDTH - 28);
                StackPane.setAlignment(inputLabel, Pos.CENTER_LEFT);
                StackPane.setMargin(inputLabel, new Insets(0, 0, 0, 14));
                inputLabel.setTranslateY(yOffset);
                nodeView.getChildren().add(inputLabel);
            }
        }

        Circle outHandle = new Circle(5);
        outHandle.setTranslateX(70);
        outHandle.getStyleClass().add("process-port");
        outHandle.setOnMousePressed(event -> {
            view.startConnectionDrag().accept(node);
            event.consume();
        });
        outHandle.setOnMouseDragged(event -> {
            if (view.connectionDragging().getAsBoolean()) {
                ProcessDefinition.Node dragSource = view.connectionDragSourceNode().get();
                Point2D local = view.workflowCanvas().get().sceneToLocal(event.getSceneX(), event.getSceneY());
                view.updateInteractiveCurve().update(ProcessBlockGeometry.outputX(dragSource),
                        ProcessBlockGeometry.outputY(dragSource), local.getX(), local.getY());
            }
            event.consume();
        });
        outHandle.setOnMouseReleased(event -> {
            if (view.connectionDragging().getAsBoolean()) {
                ProcessDefinition.Node dragSource = view.connectionDragSourceNode().get();
                Point2D local = view.workflowCanvas().get().sceneToLocal(event.getSceneX(), event.getSceneY());
                Circle targetHandle = null;
                for (Circle circle : inputPortHandles) {
                    Point2D point = circle.sceneToLocal(event.getSceneX(), event.getSceneY());
                    if (circle.contains(point)) {
                        targetHandle = circle;
                        break;
                    }
                }
                if (targetHandle != null && targetHandle.getUserData() instanceof PortHandleData data) {
                    if (!data.node().id.equals(dragSource.id)) {
                        view.completeConnectionDragToPort().drop(dragSource, data.node(), data.port().name());
                    } else {
                        view.cancelConnectionDrag().run();
                    }
                } else {
                    ProcessDefinition.Node target = view.nodes().get().stream()
                            .filter(candidate -> !candidate.id.equals(dragSource.id))
                            .filter(candidate -> ProcessBlockGeometry.contains(candidate, local.getX(), local.getY()))
                            .findFirst().orElse(null);
                    if (target != null) {
                        view.completeConnectionDragAtScreen().drop(dragSource, target,
                                event.getScreenX(), event.getScreenY());
                    } else {
                        view.cancelConnectionDrag().run();
                    }
                }
            }
            event.consume();
        });
        nodeView.getChildren().add(outHandle);

        boolean active = view.selectedNode().get() != null && view.selectedNode().get().id.equals(node.id);
        boolean pending = !active && view.selectedNodeIds().get().contains(node.id);
        nodeView.getStyleClass().add("process-block");
        if (active) {
            nodeView.getStyleClass().add("active");
        } else if (pending) {
            nodeView.getStyleClass().add("source");
            Label sourceMarker = new Label(UiText.localize("SOURCE"));
            sourceMarker.getStyleClass().add("process-marker");
            sourceMarker.setTranslateX(46);
            sourceMarker.setTranslateY(10 - height / 2);
            nodeView.getChildren().add(sourceMarker);
        }
        String problem = view.problem().apply(node.id);
        if (problem != null) {
            nodeView.getStyleClass().add("problem");
            Label problemMarker = new Label("!");
            problemMarker.getStyleClass().addAll("process-marker", "problem");
            StackPane.setAlignment(problemMarker, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(problemMarker, new Insets(0, 8, 6, 0));
            nodeView.getChildren().add(problemMarker);
            nodeView.setAccessibleHelp(problem);
            Tooltip.install(nodeView, new Tooltip(problem));
        }

        final double[] dragStartPos = new double[4];
        nodeView.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (view.connectionDragging().getAsBoolean()) {
                ProcessDefinition.Node dragSource = view.connectionDragSourceNode().get();
                if (!dragSource.id.equals(node.id)) {
                    view.completeConnectionDrag().accept(dragSource, node);
                } else {
                    view.cancelConnectionDrag().run();
                }
                event.consume();
                return;
            }
            view.workflowCanvas().get().requestFocus();
            dragStartPos[0] = node.x;
            dragStartPos[1] = node.y;
            dragStartPos[2] = event.getSceneX();
            dragStartPos[3] = event.getSceneY();
            view.select().accept(node);
            event.consume();
        });

        nodeView.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            Point2D startLocal = view.workflowCanvas().get().sceneToLocal(dragStartPos[2], dragStartPos[3]);
            Point2D currentLocal = view.workflowCanvas().get().sceneToLocal(event.getSceneX(), event.getSceneY());
            double deltaX = currentLocal.getX() - startLocal.getX();
            double deltaY = currentLocal.getY() - startLocal.getY();

            double newX = dragStartPos[0] + deltaX;
            double newY = dragStartPos[1] + deltaY;
            if (view.snapToGrid().get()) {
                newX = Math.round(newX / 10.0) * 10;
                newY = Math.round(newY / 10.0) * 10;
            }
            node.x = Math.max(0, newX);
            node.y = Math.max(0, newY);
            nodeView.setLayoutX(node.x);
            nodeView.setLayoutY(node.y);
            updateConnectedCurves(view, node);
            event.consume();
        });

        nodeView.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
            view.updateCanvasGeometry().run();
            if (node.x != dragStartPos[0] || node.y != dragStartPos[1]) {
                ProcessDefinition before = ProcessUndoRedoCoordinator.snapshot(view.currentDefinition().get());
                before.nodes.stream().filter(candidate -> candidate.id.equals(node.id)).findFirst().ifPresent(previous -> {
                    previous.x = dragStartPos[0];
                    previous.y = dragStartPos[1];
                });
                view.recordStateChange().accept("Move node", before);
            }
            event.consume();
        });

        return nodeView;
    }

    private void updateConnectedCurves(View view, ProcessDefinition.Node node) {
        for (javafx.scene.Node child : view.workflowCanvas().get().getChildren()) {
            if (child instanceof CubicCurve curve) {
                ProcessDefinition.Connection connection = (ProcessDefinition.Connection) curve.getUserData();
                if (connection != null) {
                    if (connection.from.equals(node.id)) {
                        curve.setStartX(ProcessBlockGeometry.outputX(node));
                        curve.setStartY(ProcessBlockGeometry.outputY(node));
                        updateCurveControls(curve);
                    } else if (connection.to.equals(node.id)) {
                        curve.setEndX(node.x);
                        curve.setEndY(ProcessBlockGeometry.inputY(node, connection.targetPort));
                        updateCurveControls(curve);
                    }
                }
            }
        }
    }

    private void addConnectionView(View view, ProcessDefinition.Connection connection,
                                   ProcessDefinition.Node from, ProcessDefinition.Node to, FlowRepresentations flow) {
        CubicCurve curve = new CubicCurve();
        curve.setStartX(ProcessBlockGeometry.outputX(from));
        curve.setStartY(ProcessBlockGeometry.outputY(from));
        curve.setEndX(to.x);
        curve.setEndY(ProcessBlockGeometry.inputY(to, connection.targetPort));
        updateCurveControls(curve);
        curve.setFill(null);

        boolean selected = connection == view.selectedConnection().get();
        curve.getStyleClass().add("process-connection");
        if (selected) curve.getStyleClass().add("active");
        curve.setStrokeWidth(selected ? 4.0 : 2.5);
        curve.setUserData(connection);
        curve.setOnMouseClicked(event -> view.selectConnection().accept(connection));
        view.workflowCanvas().get().getChildren().add(curve);

        Representation leaving = flow.output(from);
        Representation arriving = flow.arriving(connection);
        if (leaving != null && arriving != null && leaving != arriving) {
            view.workflowCanvas().get().getChildren().add(conversionView(view, connection, curve, leaving, arriving));
        }
    }

    /** Says in the middle of the line that the value changes on its way, and follows the line when a block moves. */
    private static Label conversionView(View view, ProcessDefinition.Connection connection, CubicCurve curve,
                                        Representation leaving, Representation arriving) {
        Label conversion = new Label("→ " + name(arriving));
        conversion.getStyleClass().add("process-conversion");
        conversion.setUserData(connection);
        conversion.layoutXProperty().bind(curve.startXProperty().add(curve.endXProperty())
                .subtract(conversion.widthProperty()).divide(2));
        conversion.layoutYProperty().bind(curve.startYProperty().add(curve.endYProperty())
                .subtract(conversion.heightProperty()).divide(2));
        String explained = I18nService.getInstance().text("module.process.flow.converted", name(leaving), name(arriving));
        conversion.setAccessibleText(explained);
        Tooltip.install(conversion, new Tooltip(explained));
        conversion.setOnMouseClicked(event -> view.selectConnection().accept(connection));
        return conversion;
    }

    private static String name(Representation representation) {
        return UiText.localize(representation.name()).replace('_', ' ');
    }
}
