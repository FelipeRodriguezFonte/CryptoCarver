package com.cryptocarver.ui;

import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;

import java.util.function.Supplier;

/**
 * A page keeps its result when the next operation gives an error, and the two side by side read as one. This follows
 * the buttons of the page, to know which came first, and has the card say that its value is from before the error.
 */
final class ErrorOverResult {
    private final Supplier<ResultCard> onScreen;
    private ResultCard marked;

    /** @param page where the buttons that run something are; those of the card only do things with the result */
    ErrorOverResult(Node page, Node banner, Supplier<ResultCard> onScreen) {
        this.onScreen = onScreen;
        page.addEventFilter(ActionEvent.ACTION, event -> {
            ResultCard card = onScreen.get();
            if (card != null && event.getTarget() instanceof Button button && !isInCard(button)) card.asked();
        });
        banner.visibleProperty().addListener((observable, before, error) -> {
            if (error || marked == null) return;
            marked.errorLeft();
            marked = null;
        });
    }

    void failed() {
        marked = onScreen.get();
        if (marked != null) marked.failed();
    }

    private static boolean isInCard(Node node) {
        for (Node up = node; up != null; up = up.getParent()) if (up instanceof ResultCard) return true;
        return false;
    }
}
