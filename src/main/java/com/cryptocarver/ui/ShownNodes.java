package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Accordion;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TitledPane;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Looks through what is on screen, also in a page that has not been drawn yet. */
final class ShownNodes {
    private ShownNodes() { }

    /** The outermost nodes that match, in the order they are read. */
    static List<Node> matching(Node place, Predicate<Node> wanted) {
        List<Node> found = new ArrayList<>();
        look(place, wanted, found, false);
        return found;
    }

    static Node first(Node place, Predicate<Node> wanted) {
        List<Node> found = new ArrayList<>();
        look(place, wanted, found, true);
        return found.isEmpty() ? null : found.get(0);
    }

    static void visit(Node place, Consumer<Node> visitor) {
        matching(place, node -> {
            visitor.accept(node);
            return false;
        });
    }

    /**
     * Everything of the page that is open in {@code module}, also what its options keep hidden at the moment.
     * The other pages of the module, and the tabs that are not open, are left out. A list or a counter is
     * one thing: what it has inside to write in belongs to it.
     */
    static void visitPage(Node module, Consumer<Node> visitor) {
        visitPage(module, false, visitor);
    }

    private static void visitPage(Node node, boolean inPage, Consumer<Node> visitor) {
        if (node == null) return;
        visitor.accept(node);
        if (node instanceof TextInputControl || node instanceof ComboBoxBase<?> || node instanceof Spinner<?>) return;
        boolean opened = node instanceof TitledPane;
        List<? extends Node> inside = !opened ? inside(node)
                : ((TitledPane) node).getContent() == null ? List.of() : List.of(((TitledPane) node).getContent());
        for (Node next : inside) {
            // Outside a page, what is hidden is another one.
            if (inPage || opened || node instanceof Accordion || next.isVisible()) visitPage(next, inPage || opened, visitor);
        }
    }

    private static void look(Node place, Predicate<Node> wanted, List<Node> found, boolean onlyFirst) {
        if (place != null && place.isVisible()) lookInside(place, wanted, found, onlyFirst);
    }

    private static void lookInside(Node place, Predicate<Node> wanted, List<Node> found, boolean onlyFirst) {
        if (wanted.test(place)) {
            found.add(place);
            return;
        }
        // The content of a page that is just being opened becomes visible a moment later.
        if (place instanceof TitledPane page) {
            if (page.getContent() != null) lookInside(page.getContent(), wanted, found, onlyFirst);
            return;
        }
        for (Node node : inside(place)) {
            look(node, wanted, found, onlyFirst);
            if (onlyFirst && !found.isEmpty()) return;
        }
    }

    private static List<? extends Node> inside(Node place) {
        if (place instanceof Accordion pages) return pages.getExpandedPane() == null ? List.of() : List.of(pages.getExpandedPane());
        if (place instanceof ScrollPane scroll) return scroll.getContent() == null ? List.of() : List.of(scroll.getContent());
        if (place instanceof SplitPane split) return split.getItems();
        if (place instanceof TabPane tabs) {
            Tab open = tabs.getSelectionModel().getSelectedItem();
            return open == null || open.getContent() == null ? List.of() : List.of(open.getContent());
        }
        return place instanceof Parent parent ? parent.getChildrenUnmodifiable() : List.of();
    }
}
