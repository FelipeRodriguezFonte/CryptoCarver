package com.cryptocarver.ui;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * For as long as the notice is on screen, what a page lost can be had back: from the notice, from the
 * Edit menu or with its shortcut. Going on with something else ends it, and the data is not kept any longer.
 */
final class PageUndoOffer {
    private static final KeyCombination SHORTCUT = new KeyCodeCombination(KeyCode.Z, KeyCombination.SHORTCUT_DOWN);

    private final Node place;
    private final Runnable afterwards;
    private PageUndo lost;
    private ToastService.ToastHandle notice;

    /** {@code afterwards} runs once the data is back in {@code place}. */
    PageUndoOffer(Node place, Runnable afterwards) {
        this.place = place;
        this.afterwards = afterwards;
        place.addEventFilter(ActionEvent.ACTION, event -> { if (event.getTarget() instanceof Button) close(); });
    }

    PageUndo now() { return PageUndo.of(place); }

    void make(PageUndo before, String message) {
        close();
        if (!before.lostData()) return;
        lost = before;
        notice = ToastService.show(place, message, this::take, () -> { if (lost == before) lost = null; });
    }

    /** The button that clears a page is its own or that of the shell, and both are pressed in {@code dock}. */
    void followClearing(Node dock, Predicate<Node> clears, Supplier<String> message) {
        dock.addEventFilter(ActionEvent.ACTION, event -> {
            if (!(event.getTarget() instanceof Button button) || !clears.test(button)) return;
            PageUndo before = now();
            Platform.runLater(() -> make(before, message.get()));
        });
    }

    /** In a field where something was written since then, the shortcut goes on being that of the field. */
    void followShortcut(Node window) {
        window.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (lost == null || !SHORTCUT.match(event) || event.getTarget() instanceof TextInputControl field
                    && field.isEditable() && field.isUndoable()) return;
            event.consume();
            take();
        });
    }

    boolean isOpen() { return lost != null; }

    void take() {
        PageUndo before = lost;
        close();
        if (before == null) return;
        before.putBack();
        afterwards.run();
    }

    void close() {
        lost = null;
        if (notice != null) notice.dismiss();
        notice = null;
    }
}
