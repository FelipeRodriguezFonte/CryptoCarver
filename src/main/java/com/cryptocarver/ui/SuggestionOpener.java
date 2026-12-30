package com.cryptocarver.ui;

import com.cryptocarver.service.InputRecognizer;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Accordion;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TitledPane;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Puts a recognised value in the field of the operation chosen for it, opening whatever tab or
 * section holds the field. It never runs the operation.
 */
final class SuggestionOpener {
    private SuggestionOpener() { }

    /** False when the open screen has no such field. The operation must already be on screen. */
    static boolean fill(Node root, InputRecognizer.Suggestion suggestion) {
        Map<String, List<Node>> nodes = ModuleHelpInstaller.nodesById(root);
        TextInputControl field = fieldOnScreen(nodes.getOrDefault(suggestion.field(), List.of()));
        if (field == null) return false;
        // The selectors go first: changing one may clear or reread the field.
        suggestion.choices().forEach((id, value) -> {
            for (Node node : nodes.getOrDefault(id, List.of())) choose(node, value);
        });
        reveal(root, field, Collections.newSetFromMap(new IdentityHashMap<>()));
        field.setText(suggestion.value());
        field.requestFocus();
        field.positionCaret(0);
        return true;
    }

    /** Opens the tab and the section that hold {@code field} of the operation on screen. */
    static void open(Node root, String field) {
        TextInputControl target = fieldOnScreen(ModuleHelpInstaller.nodesById(root).getOrDefault(field, List.of()));
        if (target != null) reveal(root, target, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /** Two screens may use the same identifier; the one that navigation has just opened counts. */
    private static TextInputControl fieldOnScreen(List<Node> candidates) {
        TextInputControl first = null;
        for (Node candidate : candidates) {
            if (!(candidate instanceof TextInputControl field)) continue;
            if (isOnScreen(field)) return field;
            if (first == null) first = field;
        }
        return first;
    }

    static boolean isOnScreen(Node node) {
        for (Node up = node; up != null; up = up.getParent()) {
            if (!up.isVisible() || up instanceof TitledPane pane && !pane.isExpanded()) return false;
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void choose(Node node, String value) {
        if (node instanceof ComboBox<?> combo && ((ComboBox<Object>) combo).getItems().contains(value)) {
            ((ComboBox<Object>) combo).setValue(value);
        }
    }

    /** Opens the tabs and sections on the way to {@code target}, attached to the scene or not. */
    private static boolean reveal(Node node, Node target, Set<Node> visited) {
        if (node == null || !visited.add(node)) return false;
        if (node == target) return true;
        if (node instanceof TabPane pane) {
            for (Tab tab : pane.getTabs()) {
                if (reveal(tab.getContent(), target, visited)) {
                    pane.getSelectionModel().select(tab);
                    return true;
                }
            }
        }
        if (node instanceof Accordion accordion) {
            for (TitledPane pane : accordion.getPanes()) {
                if (reveal(pane, target, visited)) {
                    accordion.setExpandedPane(pane);
                    return true;
                }
            }
        }
        if (node instanceof TitledPane pane && reveal(pane.getContent(), target, visited)) {
            pane.setExpanded(true);
            return true;
        }
        if (node instanceof ScrollPane scroll && reveal(scroll.getContent(), target, visited)) return true;
        if (node instanceof SplitPane split) {
            for (Node item : split.getItems()) if (reveal(item, target, visited)) return true;
        }
        if (node instanceof Parent parent) {
            for (Node child : List.copyOf(parent.getChildrenUnmodifiable())) if (reveal(child, target, visited)) return true;
        }
        return false;
    }
}
