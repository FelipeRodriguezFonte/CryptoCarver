package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.control.Accordion;
import javafx.scene.layout.Pane;

/**
 * Opens a pane when a screen is shown. An {@link Accordion} ignores {@code expanded="true"} on its
 * panes: until something calls {@code setExpandedPane} every one of them is drawn folded.
 */
final class AccordionDefaults {
    private AccordionDefaults() { }

    /** Opens the first pane unless one is already open, so returning to a screen keeps the user's choice. */
    static void openFirst(Node root) {
        Accordion accordion = find(root);
        if (accordion != null && accordion.getExpandedPane() == null) open(accordion, 0);
    }

    /** Opens the pane at {@code index} even when another one is open: the caller names a specific task. */
    static void open(Node root, int index) {
        Accordion accordion = find(root);
        if (accordion != null && index >= 0 && index < accordion.getPanes().size()) {
            accordion.setExpandedPane(accordion.getPanes().get(index));
        }
    }

    private static Accordion find(Node node) {
        if (node instanceof Accordion accordion) return accordion;
        if (node instanceof Pane pane) {
            for (Node child : pane.getChildren()) {
                Accordion found = find(child);
                if (found != null) return found;
            }
        }
        return null;
    }
}
