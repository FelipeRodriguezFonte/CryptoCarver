package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.layout.Pane;

/** A part of the shell that a page shows in a place of its own while it is open. */
record LentNode(Node node, Pane home, int position) {
    LentNode(Node node) {
        this(node, (Pane) node.getParent(), node.getParent().getChildrenUnmodifiable().indexOf(node));
    }

    void to(Pane place, int at) {
        if (node.getParent() == place) return;
        if (place == home) UiStateSnapshot.followsItsParent(node);
        else UiStateSnapshot.keepInScreen(node, home);
        // It leaves its previous parent by itself.
        place.getChildren().add(Math.min(at, place.getChildren().size()), node);
    }

    void back() { to(home, position); }
}
