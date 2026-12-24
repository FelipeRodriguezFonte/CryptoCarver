package com.cryptocarver.ui;

import com.cryptocarver.model.HistoryCommand;
import java.util.Map;

/**
 * Minimal shell contract required by independently loaded operation modules.
 *
 * <p>The history view restores a saved form state and then asks the shell to
 * navigate to its operation. It must not know the concrete layout or the
 * controller that owns that layout.</p>
 */
public interface OperationNavigator {
    void restoreOperationState(Map<String, Object> state, String operation);

    void navigateTo(String operation);

    void updateStatus(String message);

    /** Reopens a recorded execution while preserving its history context. */
    default void reopenHistoryOperation(HistoryCommand item) {
        if (item != null) {
            restoreOperationState(item.getParameters(), item.getNavigationOperation());
        }
    }

    /** Asks for a format and takes these runs out of the history, given as it has them, the last one first. */
    default void exportHistory(java.util.List<HistoryCommand> runs, com.cryptocarver.model.SecretVisibilityProfile visibility) { }

    /** Refreshes navigation elements that mirror the operation history. */
    default void refreshHistoryNavigation() {
        // Optional for shells that do not expose a navigation history list.
    }
}
