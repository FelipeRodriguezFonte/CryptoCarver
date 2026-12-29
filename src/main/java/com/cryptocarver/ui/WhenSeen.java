package com.cryptocarver.ui;

import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;

/**
 * Draws something again now if its page is on screen and, if not, the next time it is.
 *
 * <p>Pages outlive the moment they are looked at: without this, a change of language would draw again, row
 * by row, every result left in a page that nobody is looking at.</p>
 */
final class WhenSeen {
    /** Held here: the binding only looks at the page while somebody holds it. */
    private final ObservableValue<Boolean> seen;
    private final Runnable draw;
    private boolean owed;

    WhenSeen(Node page, Runnable draw) {
        this.draw = draw;
        seen = page.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        seen.addListener((observable, before, now) -> {
            if (now && owed) run();
        });
    }

    void run() {
        owed = !seen.getValue();
        if (!owed) draw.run();
    }
}
