package com.cryptocarver.ui;

import com.cryptocarver.model.process.FlowRepresentations;
import com.cryptocarver.model.process.ProcessDefinition;
import com.cryptocarver.model.process.ProcessEngine;
import com.cryptocarver.model.process.ProcessNodeHandler;

import java.util.List;

/**
 * How much room a block takes on the canvas and where its ports are. A block with several inputs lists them
 * between its name and what comes out of it, one per line, so it grows with them.
 */
final class ProcessBlockGeometry {
    static final double WIDTH = 150;
    static final double PORT_ROW = 16;
    private static final double BASE_HEIGHT = 70;
    private static final double NAME = 46;
    private static final double OUTPUT = 26;
    private static final double GAP = 10;

    private ProcessBlockGeometry() { }

    static List<ProcessNodeHandler.PortDefinition> ports(ProcessDefinition.Node node) {
        try {
            return ProcessEngine.getHandlerFor(node.type).inputPorts(node);
        } catch (RuntimeException notConfigured) {
            return List.of();
        }
    }

    static double height(ProcessDefinition.Node node) { return height(ports(node).size()); }

    private static double height(int ports) {
        return ports < 2 ? BASE_HEIGHT : NAME + ports * PORT_ROW + OUTPUT;
    }

    /** From the top of the block to the middle of the port of that place in the list. */
    static double portY(int index, int ports) {
        return ports < 2 ? BASE_HEIGHT / 2 : NAME + (index + 0.5) * PORT_ROW;
    }

    /** Where a connection reaches the block; one saved without a port goes to the data. */
    static double inputY(ProcessDefinition.Node node, String port) {
        List<ProcessNodeHandler.PortDefinition> ports = ports(node);
        ProcessNodeHandler.PortDefinition reached = FlowRepresentations.portOf(node, port);
        for (int index = 0; index < ports.size(); index++) {
            if (reached != null && ports.get(index).name().equals(reached.name())) return node.y + portY(index, ports.size());
        }
        return node.y + height(ports.size()) / 2;
    }

    static double outputX(ProcessDefinition.Node node) { return node.x + WIDTH; }

    static double outputY(ProcessDefinition.Node node) { return node.y + height(node) / 2; }

    static boolean contains(ProcessDefinition.Node node, double x, double y) {
        return x >= node.x && x <= node.x + WIDTH && y >= node.y && y <= node.y + height(node);
    }

    /** Whether one block covers the other or leaves no air between them. */
    static boolean collide(ProcessDefinition.Node one, ProcessDefinition.Node other) {
        return Math.abs(one.x - other.x) < WIDTH + GAP
                && one.y < other.y + height(other) + GAP && other.y < one.y + height(one) + GAP;
    }
}
