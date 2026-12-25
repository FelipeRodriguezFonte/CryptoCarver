package com.cryptocarver.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ordered, hash-linked operation trail that belongs to one saved workspace session.
 * The trail intentionally contains clear-text laboratory values, including secrets.
 */
public final class OperationSessionLog implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private String id;
    private String createdAt;
    private List<SessionOperationStep> steps;

    public OperationSessionLog() {
        id = UUID.randomUUID().toString();
        createdAt = LocalDateTime.now().format(TIMESTAMP_FORMAT);
        steps = new ArrayList<>();
    }

    private OperationSessionLog(OperationSessionLog source) {
        id = source != null && source.id != null ? source.id : UUID.randomUUID().toString();
        createdAt = source != null && source.createdAt != null
                ? source.createdAt : LocalDateTime.now().format(TIMESTAMP_FORMAT);
        steps = new ArrayList<>();
        if (source != null && source.steps != null) {
            for (SessionOperationStep step : source.steps) {
                if (step != null) steps.add(SessionOperationStep.copyOf(step));
            }
        }
    }

    static OperationSessionLog publicSnapshot(OperationSessionLog source) {
        OperationSessionLog safe = new OperationSessionLog();
        safe.id = source.id;
        safe.createdAt = source.createdAt;
        String previous = SessionOperationStep.GENESIS_HASH;
        for (SessionOperationStep step : source.getSteps()) {
            SessionOperationStep redacted = SessionOperationStep.publicSnapshot(step, previous);
            safe.steps.add(redacted);
            previous = redacted.getEntryHash();
        }
        return safe;
    }

    public synchronized SessionOperationStep add(OperationResult result, String title, List<String> tags) {
        return add(result, title, tags, Map.of());
    }

    public synchronized SessionOperationStep add(OperationResult result, String title, List<String> tags,
                                                 Map<String, ?> parameters) {
        return add(result, title, tags, parameters, List.of());
    }

    public synchronized SessionOperationStep add(OperationResult result, String title, List<String> tags,
                                                 Map<String, ?> parameters, List<OperationFact> facts) {
        ensureSteps();
        String previousHash = steps.isEmpty()
                ? SessionOperationStep.GENESIS_HASH
                : steps.get(steps.size() - 1).getEntryHash();
        SessionOperationStep step = SessionOperationStep.capture(result, title, tags, parameters, facts, previousHash);
        steps.add(step);
        return SessionOperationStep.copyOf(step);
    }

    /** Adds an already captured snapshot to an independent chain, preserving its identity and timestamp. */
    public synchronized void append(SessionOperationStep captured) {
        if (captured == null) throw new IllegalArgumentException("Captured step is required");
        ensureSteps();
        String previous = steps.isEmpty() ? SessionOperationStep.GENESIS_HASH
                : steps.get(steps.size() - 1).getEntryHash();
        steps.add(captured.relink(previous));
    }

    /** Gives a step another name. The name is part of what the hashes prove, so the ones after it are made again. */
    public synchronized boolean rename(String stepId, String title, List<String> tags) {
        ensureSteps();
        for (int index = 0; index < steps.size(); index++) {
            if (steps.get(index) == null || !steps.get(index).getId().equals(stepId)) continue;
            steps.set(index, steps.get(index).renamed(title, tags));
            relink();
            return true;
        }
        return false;
    }

    public synchronized boolean remove(String stepId) {
        ensureSteps();
        if (stepId == null) return false;
        boolean removed = steps.removeIf(step -> step != null && stepId.equals(step.getId()));
        if (removed) relink();
        return removed;
    }

    public synchronized void clear() {
        ensureSteps();
        steps.clear();
    }

    public synchronized int size() {
        ensureSteps();
        return steps.size();
    }

    public synchronized boolean isEmpty() {
        return size() == 0;
    }

    public synchronized boolean verifyChain() {
        ensureSteps();
        String previous = SessionOperationStep.GENESIS_HASH;
        for (SessionOperationStep step : steps) {
            if (step == null || !step.hasValidHash(previous)) return false;
            previous = step.getEntryHash();
        }
        return true;
    }

    public synchronized List<SessionOperationStep> getSteps() {
        ensureSteps();
        List<SessionOperationStep> copy = new ArrayList<>();
        for (SessionOperationStep step : steps) {
            if (step != null) copy.add(SessionOperationStep.copyOf(step));
        }
        return Collections.unmodifiableList(copy);
    }

    public synchronized OperationSessionLog copy() {
        return new OperationSessionLog(this);
    }

    public String getId() { return id; }
    public String getCreatedAt() { return createdAt; }

    private void ensureSteps() {
        if (steps == null) steps = new ArrayList<>();
        if (id == null || id.isBlank()) id = UUID.randomUUID().toString();
        if (createdAt == null || createdAt.isBlank()) {
            createdAt = LocalDateTime.now().format(TIMESTAMP_FORMAT);
        }
    }

    private void relink() {
        List<SessionOperationStep> linked = new ArrayList<>(steps.size());
        String previous = SessionOperationStep.GENESIS_HASH;
        for (SessionOperationStep step : steps) {
            if (step == null) continue;
            SessionOperationStep relinked = step.relink(previous);
            linked.add(relinked);
            previous = relinked.getEntryHash();
        }
        steps = linked;
    }
}
