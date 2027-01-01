package com.cryptocarver.ui;

import javafx.application.Platform;
import javafx.scene.Node;

import java.util.Objects;

/**
 * Shared contract for specialized-module state actions.
 *
 * <p>The policy deliberately receives only the module scene graph and local
 * callbacks. It has no access to history, Clipboard Shelf, profiles, key
 * stores or shared secrets; those artifacts therefore cannot be erased by a
 * module reset.</p>
 */
public final class ModuleResetPolicy {
    public enum Action { CLEAR, RESET_DEFAULTS }

    public record Result(Action action, Node focusOwner, boolean sharedStatePreserved) { }

    private ModuleResetPolicy() { }

    public static Result apply(Node moduleRoot, Action action, Runnable clearLocalData,
                               Runnable restoreSafeDefaults) {
        Objects.requireNonNull(action, "action");
        Node focused = focusOwner(moduleRoot);
        if (action == Action.CLEAR && clearLocalData != null) clearLocalData.run();
        if (action == Action.RESET_DEFAULTS && restoreSafeDefaults != null) restoreSafeDefaults.run();
        restoreFocus(focused);
        return new Result(action, focused, true);
    }

    public static Node focusOwner(Node moduleRoot) {
        if (moduleRoot == null || moduleRoot.getScene() == null) return null;
        Node focused = moduleRoot.getScene().getFocusOwner();
        if (focused == null) return null;
        for (Node current = focused; current != null; current = current.getParent()) {
            if (current == moduleRoot) return focused;
        }
        return null;
    }

    public static void restoreFocus(Node focused) {
        if (focused == null || !focused.isFocusTraversable()) return;
        Runnable request = () -> {
            if (focused.getScene() != null && focused.isVisible() && focused.isManaged() && !focused.isDisabled()) {
                focused.requestFocus();
            }
        };
        request.run();
        if (Platform.isFxApplicationThread()) Platform.runLater(request);
    }

    /**
     * Leaves the fields of the page that is open as they were at first. The other pages of the module
     * keep what they have: nobody would notice that it was gone until going back to them.
     */
    public static void clearTextInputs(Node moduleRoot) {
        PageTools.clear(moduleRoot);
    }
}
