package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TabPane;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Region;

import java.util.Optional;
import java.util.function.Consumer;

/** The blue button of the page on screen: every page shows one at most. */
final class MainAction {
    private MainAction() {
    }

    static Optional<Button> find(Node... places) {
        for (Node place : places) {
            Button found = search(place);
            if (found != null) return Optional.of(found);
        }
        return Optional.empty();
    }

    /** The name of the main button is never cut, however narrow the page: the text beside it folds instead. */
    static void keepReadable(Node module) {
        visit(module, node -> {
            if (node instanceof Button button && button.getStyleClass().contains("primary-button")
                    && button.getMinWidth() == Region.USE_COMPUTED_SIZE) {
                button.setMinWidth(Region.USE_PREF_SIZE);
            }
        });
    }

    /** Goes through a page that may not have been drawn yet. */
    static void visit(Node node, Consumer<Node> visitor) {
        if (node == null) return;
        visitor.accept(node);
        // The controls below have no children until they are drawn.
        if (node instanceof TitledPane pane) visit(pane.getContent(), visitor);
        else if (node instanceof ScrollPane pane) visit(pane.getContent(), visitor);
        else if (node instanceof Accordion accordion) accordion.getPanes().forEach(pane -> visit(pane, visitor));
        else if (node instanceof SplitPane split) split.getItems().forEach(item -> visit(item, visitor));
        else if (node instanceof TabPane tabs) tabs.getTabs().forEach(tab -> visit(tab.getContent(), visitor));
        else if (node instanceof Parent parent) parent.getChildrenUnmodifiable().forEach(child -> visit(child, visitor));
    }

    private static Button search(Node node) {
        if (node == null || !node.isVisible()) return null;
        if (node instanceof Button button) return button.getStyleClass().contains("primary-button") ? button : null;
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Button found = search(child);
                if (found != null) return found;
            }
        }
        return null;
    }
}
