package com.cryptocarver.ui;

import javafx.animation.PauseTransition;
import javafx.beans.value.ObservableValue;
import javafx.util.Duration;

/** Runs a calculation shortly after its inputs stop changing, so the result follows the typing. */
final class LivePreview {
    /** Beyond this many characters a result per keystroke would make typing slow. */
    static final int MAX_CHARACTERS = 200_000;

    private static final Duration DELAY = Duration.millis(150);

    private final PauseTransition pause = new PauseTransition(DELAY);

    LivePreview(Runnable calculation) {
        pause.setOnFinished(event -> calculation.run());
    }

    void follow(ObservableValue<?>... inputs) {
        for (ObservableValue<?> input : inputs) {
            input.addListener((observable, previous, current) -> pause.playFromStart());
        }
    }

    void restart() {
        pause.playFromStart();
    }

    /** Drops a pending run: the user asked for the full operation, which must have the last word. */
    void cancel() {
        pause.stop();
    }
}
