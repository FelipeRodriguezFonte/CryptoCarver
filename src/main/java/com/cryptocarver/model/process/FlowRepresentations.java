package com.cryptocarver.model.process;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What goes in and out of each block of a process that is still being drawn. {@link ProcessEngine#validate}
 * answers only when the whole process is right; this answers for the part that is connected.
 */
public final class FlowRepresentations {
    private final ProcessDefinition definition;
    private final Map<String, Representation> known = new HashMap<>();
    private final Set<String> visiting = new HashSet<>();

    public FlowRepresentations(ProcessDefinition definition) { this.definition = definition; }

    /** What comes out of the block, or null when it cannot be told. */
    public Representation output(ProcessDefinition.Node node) {
        if (known.containsKey(node.id)) return known.get(node.id);
        if (!visiting.add(node.id)) return null;
        Representation found = null;
        try {
            Map<String, Representation> inputs = inputs(node);
            inputs.values().removeIf(java.util.Objects::isNull);
            found = ProcessEngine.getHandlerFor(node.type).outputRepresentation(node, inputs);
        } catch (RuntimeException notConfigured) {
            // A block half filled in has no answer yet.
        }
        visiting.remove(node.id);
        known.put(node.id, found);
        return found;
    }

    /** What reaches each connected port. */
    public Map<String, Representation> inputs(ProcessDefinition.Node node) {
        Map<String, Representation> inputs = new HashMap<>();
        for (ProcessDefinition.Connection connection : definition.connections) {
            if (!node.id.equals(connection.to)) continue;
            String port = connection.targetPort == null || connection.targetPort.isEmpty()
                    ? mainInputName(node) : connection.targetPort;
            definition.nodes.stream().filter(source -> source.id.equals(connection.from)).findFirst()
                    .ifPresent(source -> inputs.put(port, output(source)));
        }
        return inputs;
    }

    /** The port that takes the data, not the key or the IV; null for a block without inputs. */
    public static ProcessNodeHandler.PortDefinition mainInput(ProcessDefinition.Node node) {
        List<ProcessNodeHandler.PortDefinition> ports;
        try {
            ports = ProcessEngine.getHandlerFor(node.type).inputPorts(node);
        } catch (RuntimeException unknownType) {
            return null;
        }
        for (String data : List.of("payload", "input")) {
            for (ProcessNodeHandler.PortDefinition port : ports) if (data.equals(port.name())) return port;
        }
        return ports.stream().filter(ProcessNodeHandler.PortDefinition::required).findFirst()
                .orElse(ports.size() == 1 ? ports.get(0) : null);
    }

    private static String mainInputName(ProcessDefinition.Node node) {
        ProcessNodeHandler.PortDefinition port = mainInput(node);
        return port == null ? "input" : port.name();
    }
}
