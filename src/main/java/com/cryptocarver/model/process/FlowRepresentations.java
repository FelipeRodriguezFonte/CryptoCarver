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
                    .ifPresent(source -> inputs.put(port, arriving(output(source), node, port)));
        }
        return inputs;
    }

    /** What the connection hands over, once converted to what its port reads; null when it cannot be told or does not fit. */
    public Representation arriving(ProcessDefinition.Connection connection) {
        ProcessDefinition.Node to = nodeOf(connection.to);
        ProcessDefinition.Node from = nodeOf(connection.from);
        if (to == null || from == null) return null;
        Representation leaving = output(from);
        ProcessNodeHandler.PortDefinition port = portOf(to, connection.targetPort);
        return leaving == null || port == null ? null : FlowConversion.arriving(leaving, port.acceptedRepresentations());
    }

    /** What does not fit is shown as it leaves, which is what has to be looked at. */
    private static Representation arriving(Representation leaving, ProcessDefinition.Node node, String name) {
        ProcessNodeHandler.PortDefinition port = leaving == null ? null : portOf(node, name);
        Representation converted = port == null ? null : FlowConversion.arriving(leaving, port.acceptedRepresentations());
        return converted == null ? leaving : converted;
    }

    private ProcessDefinition.Node nodeOf(String id) {
        return definition.nodes.stream().filter(node -> node.id.equals(id)).findFirst().orElse(null);
    }

    /** The port a connection names, as the engine reads it: old files name none, or call the data of any block payload. */
    public static ProcessNodeHandler.PortDefinition portOf(ProcessDefinition.Node node, String name) {
        if (name == null || name.isEmpty()) return mainInput(node);
        List<ProcessNodeHandler.PortDefinition> ports = ports(node);
        return ports.stream().filter(port -> port.name().equals(name)).findFirst().orElse(
                "payload".equals(name) && ports.size() == 1 && "input".equals(ports.get(0).name()) ? ports.get(0) : null);
    }

    private static List<ProcessNodeHandler.PortDefinition> ports(ProcessDefinition.Node node) {
        try {
            return ProcessEngine.getHandlerFor(node.type).inputPorts(node);
        } catch (RuntimeException notConfigured) {
            return List.of();
        }
    }

    /** The port that takes the data, not the key or the IV; null for a block without inputs. */
    public static ProcessNodeHandler.PortDefinition mainInput(ProcessDefinition.Node node) {
        List<ProcessNodeHandler.PortDefinition> ports = ports(node);
        for (String data : List.of("payload", "input")) {
            for (ProcessNodeHandler.PortDefinition port : ports) if (data.equals(port.name())) return port;
        }
        return ports.stream().filter(ProcessNodeHandler.PortDefinition::required).findFirst()
                .orElse(ports.size() == 1 ? ports.get(0) : null);
    }

    /** The one input the block cannot do without, or null when there is none or more than one. */
    static ProcessNodeHandler.PortDefinition onlyRequired(List<ProcessNodeHandler.PortDefinition> ports) {
        List<ProcessNodeHandler.PortDefinition> required = ports.stream().filter(ProcessNodeHandler.PortDefinition::required).toList();
        return required.size() == 1 ? required.get(0) : null;
    }

    private static String mainInputName(ProcessDefinition.Node node) {
        ProcessNodeHandler.PortDefinition port = mainInput(node);
        return port == null ? "input" : port.name();
    }
}
