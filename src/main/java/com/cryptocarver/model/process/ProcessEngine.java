package com.cryptocarver.model.process;

import com.cryptocarver.model.process.handlers.*;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Executes safe MVP workflows using extensible Node Handlers. */
public final class ProcessEngine {
    private ProcessEngine() { }

    private static final List<ProcessNodeHandler> HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>(List.of(
        new ConsoleNodeHandler(),
        new FileNodeHandler(),
        new HashNodeHandler(),
        new CodecNodeHandler(),
        new JoseCoseNodeHandler(),
        new WalletCredentialNodeHandler(),
        new EnvelopeSignatureNodeHandler(),
        new PaymentOperationsNodeHandler(),
        new HsmHostCommandNodeHandler(),
        new Iso8583NodeHandler(),
        new KeyOperationsNodeHandler(),
        new KeyMaterialNodeHandler(),
        new AdvancedCryptoNodeHandler(),
        new WssNodeHandler(),
        new RandomBytesNodeHandler(),
        new PlumbingNodeHandler(),
        new EncodingFormatNodeHandler(),
        new FormatPreservingEncryptionNodeHandler(),
        new UtilityInspectionNodeHandler()
    ));

    public static void registerHandler(ProcessNodeHandler handler) {
        HANDLERS.add(0, handler);
    }

    public static void unregisterHandler(ProcessNodeHandler handler) {
        HANDLERS.remove(handler);
    }

    public static List<ProcessNodeHandler> handlers() {
        return List.copyOf(HANDLERS);
    }

    /** Names a node the way the canvas does, so an error the user reads is not a raw identifier. */
    static String describe(ProcessDefinition.Node node) {
        if (node == null) return "unknown";
        return node.label == null || node.label.isBlank() ? node.id : node.label;
    }

    public static Map<String, Representation> validate(ProcessDefinition definition) {
        Set<String> ids = new HashSet<>();
        Map<String, ProcessDefinition.Node> nodeMap = new HashMap<>();

        for (ProcessDefinition.Node node : definition.nodes) {
            if (node.id == null || node.id.isBlank()) throw new IllegalArgumentException("Node has empty ID");
            if (!ids.add(node.id)) throw new IllegalArgumentException("Duplicate node ID: " + node.id);
            // These flags are derived from the current graph.  Clear all of them
            // before rebuilding port bindings so deleting a connection cannot leave
            // a node believing that its key, IV, or AAD still comes from the flow.
            node.configuration.keySet().removeIf(key -> key.endsWith("FromFlow"));
            nodeMap.put(node.id, node);

            getHandlerFor(node.type);
        }

        Map<String, List<String>> adj = new HashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        for (String id : ids) {
            adj.put(id, new ArrayList<>());
            inDegree.put(id, 0);
        }

        // targetNodeId -> (targetPortName -> sourceNodeId)
        Map<String, Map<String, String>> portBindings = new HashMap<>();
        for (String id : ids) {
            portBindings.put(id, new HashMap<>());
        }

        for (ProcessDefinition.Connection conn : definition.connections) {
            if (!ids.contains(conn.from)) throw new IllegalArgumentException("Connection from unknown node: " + conn.from);
            if (!ids.contains(conn.to)) throw new IllegalArgumentException("Connection to unknown node: " + conn.to);
            if (conn.from.equals(conn.to)) throw new ProcessNodeException(conn.from, "Self-link on node: " + conn.from);

            ProcessDefinition.Node targetNode = nodeMap.get(conn.to);
            ProcessNodeHandler targetHandler = getHandlerFor(targetNode.type);
            List<ProcessNodeHandler.PortDefinition> targetPorts = targetHandler.inputPorts(targetNode);

            String assignedPort = conn.targetPort;
            if (assignedPort == null || assignedPort.isEmpty()) {
                if (targetPorts.size() == 1) {
                    assignedPort = targetPorts.get(0).name();
                    conn.targetPort = assignedPort; // Set for compatibility
                } else if (targetPorts.stream().anyMatch(port -> "payload".equals(port.name()))
                        && targetPorts.stream().anyMatch(port -> "key".equals(port.name()))) {
                    // Existing process files predate the optional key port. Their sole inbound link is payload.
                    assignedPort = "payload";
                    conn.targetPort = assignedPort;
                } else if (FlowRepresentations.onlyRequired(targetPorts) != null) {
                    // The block had one input when the file was saved; the ones it has gained since are optional.
                    assignedPort = FlowRepresentations.onlyRequired(targetPorts).name();
                    conn.targetPort = assignedPort;
                } else if (targetPorts.size() > 1) {
                    throw new ProcessNodeException(conn.to, "Connection to multi-port node requires explicit targetPort: " + conn.to);
                } else {
                    throw new ProcessNodeException(conn.to, "Connection to node with no input ports: " + conn.to);
                }
            } else {
                boolean portExists = targetPorts.stream().anyMatch(p -> p.name().equals(conn.targetPort));
                if (!portExists) {
                    if (targetPorts.size() == 1 && "payload".equals(assignedPort)
                            && "input".equals(targetPorts.get(0).name())) {
                        assignedPort = "input";
                        conn.targetPort = assignedPort;
                    } else {
                        throw new ProcessNodeException(conn.to, "Unknown target port '" + assignedPort + "' on node: " + describe(targetNode));
                    }
                }
            }

            if (portBindings.get(conn.to).containsKey(assignedPort)) {
                throw new ProcessNodeException(conn.to, "Multiple connections to the same port '" + assignedPort
                        + "' on node: " + describe(nodeMap.get(conn.to)));
            }
            portBindings.get(conn.to).put(assignedPort, conn.from);
            targetNode.configuration.put(assignedPort + "FromFlow", "true");

            adj.get(conn.from).add(conn.to);
            inDegree.put(conn.to, inDegree.get(conn.to) + 1);
        }

        // Validate configuration after graph ports are known: a key may be supplied by an upstream key-material node.
        for (ProcessDefinition.Node node : definition.nodes) {
            try {
                getHandlerFor(node.type).validateConfiguration(node);
            } catch (IllegalArgumentException e) {
                throw new ProcessNodeException(node.id, e.getMessage(), e);
            }
        }

        // Validate missing required ports
        for (String id : ids) {
            ProcessDefinition.Node node = nodeMap.get(id);
            ProcessNodeHandler handler = getHandlerFor(node.type);
            for (ProcessNodeHandler.PortDefinition port : handler.inputPorts(node)) {
                if (port.required() && !portBindings.get(id).containsKey(port.name())) {
                    throw new ProcessNodeException(node.id, "Missing required connection to port '" + port.name() + "' on node: " + node.label);
                }
            }
        }

        // Check input limits and representations
        Map<String, Representation> repMap = new HashMap<>();

        // Cycle detection and representation matching via topological sort
        List<String> sorted = new ArrayList<>();
        List<String> zeroIn = ids.stream().filter(id -> inDegree.get(id) == 0).collect(Collectors.toList());

        while (!zeroIn.isEmpty()) {
            String curr = zeroIn.remove(0);
            sorted.add(curr);

            ProcessDefinition.Node sourceNode = nodeMap.get(curr);
            ProcessNodeHandler sourceHandler = getHandlerFor(sourceNode.type);

            Map<String, Representation> inputsForSource = new HashMap<>();
            for (Map.Entry<String, String> entry : portBindings.get(curr).entrySet()) {
                inputsForSource.put(entry.getKey(), FlowConversion.arriving(
                        repMap.getOrDefault(entry.getValue(), Representation.BINARY), accepted(sourceNode, entry.getKey())));
            }
            Representation outRep = sourceHandler.outputRepresentation(sourceNode, inputsForSource);
            repMap.put(curr, outRep);

            for (String neighbor : adj.get(curr)) {
                ProcessDefinition.Node targetNode = nodeMap.get(neighbor);
                ProcessNodeHandler targetHandler = getHandlerFor(targetNode.type);

                for (ProcessNodeHandler.PortDefinition port : targetHandler.inputPorts(targetNode)) {
                    if (curr.equals(portBindings.get(neighbor).get(port.name())) && !FlowConversion.fits(outRep, port)) {
                        throw new ProcessNodeException(targetNode.id, String.format("Invalid connection: port '%s' on '%s' expects %s but receives %s from '%s'", port.name(), targetNode.label, port.acceptedRepresentations(), outRep, sourceNode.label));
                    }
                }

                int in = inDegree.get(neighbor) - 1;
                inDegree.put(neighbor, in);
                if (in == 0) {
                    zeroIn.add(neighbor);
                }
            }
        }

        if (sorted.size() != ids.size()) {
            throw new IllegalArgumentException("Cycle detected in process workflow");
        }

        return repMap;
    }

    public static Map<String, FlowValue> execute(ProcessDefinition definition, ExecutionContext context) throws Exception {
        validate(definition);

        Map<String, FlowValue> values = new HashMap<>();
        Set<String> completed = new HashSet<>();

        int stepCount = 1;
        String failedId = null;

        try {
            while (completed.size() < definition.nodes.size()) {
                if (context != null && context.isCancelled()) {
                    return values;
                }
                boolean progressed = false;

                for (ProcessDefinition.Node node : definition.nodes) {
                    if (context != null && context.isCancelled()) {
                        return values;
                    }
                    if (completed.contains(node.id) || !inputsReady(node, definition, completed)) {
                        continue;
                    }
                    if (context != null && context.isCancelled()) {
                        return values;
                    }

                    Map<String, FlowValue> inputs = inputFor(node, definition, values);

                    FlowValue primaryInput = inputs.get("payload");
                    if (primaryInput == null) primaryInput = inputs.get("input");

                    Representation inRep = primaryInput != null ? primaryInput.representation() : null;
                    int inSize = primaryInput != null ? primaryInput.bytes().length : 0;

                    if (context.eventListener() != null) {
                        context.eventListener().accept(new NodeExecutionEvent(
                            node.id, stepCount, node.label, node.type, NodeExecutionState.RUNNING, Duration.ZERO,
                            inRep, inSize, null, 0, "Running"
                        ));
                    }

                    long start = System.nanoTime();
                    try {
                        ProcessNodeHandler handler = getHandlerFor(node.type);

                        inputs.replaceAll((port, value) -> FlowConversion.convert(value, accepted(node, port)));
                        FlowValue output = handler.execute(node, inputs, context);
                        values.put(node.id, output);

                        completed.add(node.id);
                        progressed = true;
                        if (context.eventListener() != null) {
                            context.eventListener().accept(new NodeExecutionEvent(
                                node.id, stepCount, node.label, node.type, NodeExecutionState.SUCCESS, Duration.ofNanos(System.nanoTime() - start),
                                inRep, inSize, output != null ? output.representation() : null, output != null ? output.bytes().length : 0, "Success"
                            ));
                        }
                        stepCount++;
                        if (context != null && context.isCancelled()) {
                            return values;
                        }
                    } catch (Exception e) {
                        if (context != null && context.isCancelled()) {
                            return values;
                        }
                        failedId = node.id;
                        if (context.eventListener() != null) {
                            context.eventListener().accept(new NodeExecutionEvent(
                                node.id, stepCount, node.label, node.type, NodeExecutionState.ERROR, Duration.ofNanos(System.nanoTime() - start),
                                inRep, inSize, null, 0, e.getMessage()
                            ));
                        }
                        throw e;
                    }
                }

                if (!progressed) {
                    throw new IllegalArgumentException("The workflow has a cycle or a missing source block");
                }
            }
        } catch (Exception e) {
            // Mark remaining nodes as skipped
            for (ProcessDefinition.Node node : definition.nodes) {
                if (!completed.contains(node.id) && !node.id.equals(failedId)) {
                    if (context.eventListener() != null) {
                        context.eventListener().accept(new NodeExecutionEvent(
                            node.id, ++stepCount, node.label, node.type, NodeExecutionState.SKIPPED, Duration.ZERO,
                            null, 0, null, 0, "Skipped due to previous error"
                        ));
                    }
                }
            }
            throw e;
        }

        return values;
    }

    public static Map<String, FlowValue> execute(ProcessDefinition definition) throws Exception {
        return execute(definition, new ExecutionContext(FileWritePolicy.FAIL_IF_EXISTS, null));
    }

    /** Convenience method that formats outputs as Strings for UI binding. */
    public static Map<String, String> executeAndRender(ProcessDefinition definition, ExecutionContext context) throws Exception {
        Map<String, FlowValue> raw = execute(definition, context);
        Map<String, String> rendered = new LinkedHashMap<>();
        for (Map.Entry<String, FlowValue> entry : raw.entrySet()) {
            rendered.put(entry.getKey(), entry.getValue().render());
        }
        return rendered;
    }

    public static Map<String, String> executeAndRender(ProcessDefinition definition) throws Exception {
        return executeAndRender(definition, new ExecutionContext(FileWritePolicy.FAIL_IF_EXISTS, null));
    }

    public static ProcessNodeHandler getHandlerFor(String type) {
        if (type != null) {
            String targetType = type.trim();
            for (ProcessNodeHandler handler : HANDLERS) {
                if (handler.supportedTypes().stream().anyMatch(t -> t.equalsIgnoreCase(targetType))) {
                    return handler;
                }
            }
        }
        throw new IllegalArgumentException("Node type is not executable: " + type);
    }

    private static Map<String, FlowValue> inputFor(ProcessDefinition.Node node, ProcessDefinition definition, Map<String, FlowValue> values) {
        Map<String, FlowValue> inputs = new HashMap<>();
        for (ProcessDefinition.Connection connection : definition.connections) {
            if (node.id.equals(connection.to)) {
                inputs.put(connection.targetPort, values.getOrDefault(connection.from, FlowValue.binary(new byte[0])));
            }
        }
        return inputs;
    }

    private static Set<Representation> accepted(ProcessDefinition.Node node, String port) {
        return getHandlerFor(node.type).inputPorts(node).stream().filter(definition -> definition.name().equals(port))
                .findFirst().map(ProcessNodeHandler.PortDefinition::acceptedRepresentations).orElse(Set.of());
    }

    private static boolean inputsReady(ProcessDefinition.Node node, ProcessDefinition definition, Set<String> completed) {
        for (ProcessDefinition.Connection connection : definition.connections) {
            if (node.id.equals(connection.to) && !completed.contains(connection.from)) {
                return false;
            }
        }
        return true;
    }
}
