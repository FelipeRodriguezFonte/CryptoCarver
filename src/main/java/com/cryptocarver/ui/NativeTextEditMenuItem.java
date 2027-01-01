package com.cryptocarver.ui;

import com.cryptocarver.service.I18nService;
import javafx.event.ActionEvent;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * A menu item for the standard text-editing commands.
 *
 * <p>The command is deliberately implemented outside the main controller so
 * that Edit keeps the platform's native text semantics wherever the focused
 * control is a {@link TextInputControl}.  It has no accelerator: JavaFX and
 * the operating system already provide those shortcuts to text controls.</p>
 */
public final class NativeTextEditMenuItem extends MenuItem {
    public enum Operation { UNDO, REDO, CUT, COPY, PASTE, SELECT_ALL }

    private Operation operation;
    private BooleanSupplier otherwisePossible = () -> false;
    private Runnable otherwise = () -> { };

    public NativeTextEditMenuItem() {
        setOnAction(this::perform);
    }

    public Operation getOperation() {
        return operation;
    }

    public void setOperation(Operation operation) {
        this.operation = operation;
    }

    /** Its name in the current language. */
    void localize() {
        if (operation == null) return;
        setText(I18nService.getInstance().text("menu." + (operation == Operation.SELECT_ALL ? "selectAll"
                : operation.name().toLowerCase(java.util.Locale.ROOT))));
    }

    /** What it does when the field where the cursor is has nothing for it to do. */
    void otherwise(BooleanSupplier possible, Runnable action) {
        otherwisePossible = possible;
        otherwise = action;
    }

    private void perform(ActionEvent ignored) {
        if (!canPerformInField() && otherwisePossible.getAsBoolean()) {
            otherwise.run();
            return;
        }
        TextInputControl input = focusedTextInput();
        if (input == null || operation == null) return;
        switch (operation) {
            case UNDO -> input.undo();
            case REDO -> input.redo();
            case CUT -> input.cut();
            case COPY -> input.copy();
            case PASTE -> input.paste();
            case SELECT_ALL -> input.selectAll();
        }
    }

    boolean canPerform() { return canPerformInField() || otherwisePossible.getAsBoolean(); }

    /** Whether it would do something in the field where the cursor is. */
    private boolean canPerformInField() {
        TextInputControl input = focusedTextInput();
        if (input == null || operation == null) return false;
        boolean selection = input.getSelection().getLength() > 0 && !(input instanceof PasswordField);
        return switch (operation) {
            case UNDO -> input.isEditable() && input.isUndoable();
            case REDO -> input.isEditable() && input.isRedoable();
            case CUT -> input.isEditable() && selection;
            case COPY -> selection;
            case PASTE -> input.isEditable() && Clipboard.getSystemClipboard().hasString();
            case SELECT_ALL -> input.getLength() > 0;
        };
    }

    private TextInputControl focusedTextInput() {
        Window window = windowInUse();
        Scene scene = window == null ? null : window.getScene();
        return scene != null && scene.getFocusOwner() instanceof TextInputControl input ? input : null;
    }

    /** The menu bar of macOS is outside the window and opens no popup of JavaFX to ask for its owner. */
    private Window windowInUse() {
        if (getParentMenu() != null && getParentMenu().getParentPopup() != null
                && getParentMenu().getParentPopup().getOwnerWindow() != null) {
            return getParentMenu().getParentPopup().getOwnerWindow();
        }
        List<Window> windows = Window.getWindows().stream().filter(window -> window instanceof Stage && window.isShowing()).toList();
        return windows.stream().filter(Window::isFocused).findFirst().orElse(windows.size() == 1 ? windows.get(0) : null);
    }
}
