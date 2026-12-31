package com.cryptocarver.model.process;

/** What is wrong with one block of a process, and which block it is. */
public final class ProcessNodeException extends IllegalArgumentException {
    private final String nodeId;

    public ProcessNodeException(String nodeId, String message) {
        this(nodeId, message, null);
    }

    public ProcessNodeException(String nodeId, String message, Throwable cause) {
        super(message, cause);
        this.nodeId = nodeId;
    }

    public String nodeId() { return nodeId; }
}
