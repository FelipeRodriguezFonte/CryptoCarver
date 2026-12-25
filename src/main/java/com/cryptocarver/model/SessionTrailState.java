package com.cryptocarver.model;

import java.util.List;
import java.util.Objects;

/** Owns the mutable navigation state associated with an operation session trail. */
public final class SessionTrailState {
    private OperationSessionLog log = new OperationSessionLog();
    private int selectedIndex = -1;
    private boolean unsavedResult;
    private boolean trailRedacted;

    public synchronized OperationSessionLog log() { return log; }
    public synchronized int selectedIndex() { return selectedIndex; }
    public synchronized boolean hasUnsavedResult() { return unsavedResult; }
    public synchronized boolean isTrailRedacted() { return trailRedacted; }
    public synchronized int size() { return log.size(); }
    public synchronized List<SessionOperationStep> steps() { return log.getSteps(); }

    public synchronized SessionOperationStep add(OperationResult result, String title, List<String> tags,
                                                  java.util.Map<String, ?> parameters) {
        return add(result, title, tags, parameters, List.of());
    }

    public synchronized SessionOperationStep add(OperationResult result, String title, List<String> tags,
                                                  java.util.Map<String, ?> parameters, List<OperationFact> facts) {
        SessionOperationStep step = log.add(result, title, tags, parameters, facts);
        unsavedResult = false;
        selectedIndex = log.size() - 1;
        return step;
    }

    public synchronized boolean rename(String stepId, String title, List<String> tags) { return log.rename(stepId, title, tags); }

    /** Takes a step out and goes back to the result on the page, if there is one: it can be the one that was taken out. */
    public synchronized boolean remove(String stepId, boolean resultOnPage) {
        if (!log.remove(stepId)) return false;
        selectedIndex = -1;
        unsavedResult = resultOnPage;
        if (log.isEmpty()) trailRedacted = false;
        return true;
    }

    public synchronized void resultPublished() { selectedIndex = -1; unsavedResult = true; }
    public synchronized void clearPublishedResult() { selectedIndex = -1; unsavedResult = false; }

    /** Previous navigation from the unsaved result selects the latest saved step. */
    public synchronized int previous() {
        if (log.isEmpty()) return -1;
        if (selectedIndex < 0) selectedIndex = log.size() - 1;
        else if (selectedIndex > 0) selectedIndex--;
        return selectedIndex;
    }

    /** Next navigation returns -1 for the unsaved/current-result position or no step. */
    public synchronized int next() {
        if (selectedIndex < 0) return -1;
        if (selectedIndex < log.size() - 1) selectedIndex++;
        else if (unsavedResult) selectedIndex = -1;
        return selectedIndex;
    }

    public synchronized boolean select(int index) {
        if (index < 0 || index >= log.size()) return false;
        selectedIndex = index;
        return true;
    }

    public synchronized void showCurrentResult() { selectedIndex = -1; }

    public synchronized void clear() {
        log.clear();
        trailRedacted = false;
        selectedIndex = -1;
    }

    public synchronized void replace(OperationSessionLog replacement) {
        replace(replacement, false);
    }

    public synchronized void replace(OperationSessionLog replacement, boolean redacted) {
        log = Objects.requireNonNullElseGet(replacement, OperationSessionLog::new);
        trailRedacted = redacted && !log.isEmpty();
        selectedIndex = -1;
    }
}
