package com.cryptocarver.ui;

import javafx.beans.binding.BooleanExpression;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.control.Button;

/** Keeps the parts of the Inspector that have nothing to say yet out of the way. */
final class InspectorChrome {
    private InspectorChrome() { }

    /** The session log appears with the first result that can be added to it. */
    static void showSessionLogWhenUsable(Node title, Button add, Button export, Button clear) {
        if (title == null || add == null || export == null || clear == null) return;
        BooleanExpression usable = add.disableProperty().not()
                .or(export.disableProperty().not()).or(clear.disableProperty().not());
        follow(title.getParent(), usable);
        follow(add.getParent(), usable);
    }

    /** A heading is only useful above a tip. */
    static void showTipsHeadingWithTip(Node title, Node tip) {
        if (title != null && tip != null) follow(title.getParent(), tip.managedProperty());
    }

    private static void follow(Node node, ObservableValue<Boolean> shown) {
        if (node == null) return;
        node.managedProperty().bind(shown);
        node.visibleProperty().bind(shown);
    }
}
