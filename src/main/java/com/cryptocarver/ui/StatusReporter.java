package com.cryptocarver.ui;

import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Interface for controllers that can report status and show errors.
 * Shared reporting contract for UI modules and the modern application shell.
 */
public interface StatusReporter {
    void updateStatus(String message);

    void updateInspector(String operation, byte[] input, byte[] output, List<OperationDetail> details);

    default void updateInspector(String operation, byte[] input, byte[] output, Map<String, String> details) {
        List<OperationDetail> normalized = new ArrayList<>();
        if (details != null) {
            details.forEach((key, value) -> normalized.add(OperationDetail.publicDetail(key, value)));
        }
        updateInspector(operation, input, output, normalized);
    }

    void showError(String title, String message);

    /** The same, pointing at the field to correct. */
    default void showError(String title, String message, String fieldKey) { showError(title, message); }

    default void showError(UserFacingError error) {
        if (error != null) {
            showError(error.title(), error.remedy() != null && !error.remedy().isBlank() ? error.remedy() : error.detail());
        }
    }

    default void showError(Throwable cause, String contextTitle, String fieldKey) {
        showError(UserFacingErrorMapper.map(cause, contextTitle, fieldKey));
    }

    /** What has to be done first; it is not a failure, and nobody has to close it. */
    default void showMissing(String message) { updateStatus(message); }

    /** Something to read before going on. What only says that it went well goes to {@link #updateStatus}. */
    default void showInfo(String title, String message) {
        // Optional for non-JavaFX hosts and controller tests.
    }

    default OperationExecutor getOperationExecutor() {
        return null;
    }

    default void refreshHsmKeyCombos() {
        // Optional for non-JavaFX hosts and controller tests.
    }

    default void addToHistory(String operation, List<OperationDetail> details) {
        // Default implementation does nothing for reporters without history.
    }

    default boolean checkPreflightReadiness(String operation, boolean isEncrypt) {
        return true;
    }

    /** Publishes one coherent result to inspector, history and status. */
    default void publish(OperationResult result) {
        if (result == null) return;
        updateInspector(result.getOperation(), result.getInput(), result.getOutput(), result.getDetails());
        addToHistory(result.getOperation(), result.getDetails());
        if (result.getStatusMessage() != null && !result.getStatusMessage().isBlank()) {
            updateStatus(result.getStatusMessage());
        }
    }

    default void setInputFormat(String format) {
    }

    default void setOutputFormat(String format) {
    }

    default void navigateTo(String operation) {
    }

    /**
     * Actions a module's result surface offers on the result the shell is currently showing.
     *
     * <p>The shell already resolves which result that is, applies the visibility policy and
     * reports the outcome in the status bar, so a module delegates rather than reimplementing
     * any of it. They default to doing nothing for the reporters used in isolation, such as
     * tests and standalone panes.
     */
    default void copyCurrentResult() {
    }

    default void addCurrentResultToShelf() {
    }

    default void expandCurrentResult() {
    }

    default void saveCurrentResultAsSessionStep() {
    }
}
