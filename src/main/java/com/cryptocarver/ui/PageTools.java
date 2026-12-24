package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Pane;

import java.util.List;

/**
 * The buttons that act on a whole page, such as clearing it. A page declares them in a row with the
 * style class {@code page-tools} wherever it reads best; the shell shows that row in its header, so
 * they are always in the same place and take no room from the form. A page without a button of its
 * own to clear it gets the one of the shell.
 */
final class PageTools {
    static final String STYLE_CLASS = "page-tools";
    static final String CLEARS_STYLE_CLASS = "page-clear";
    /** The button of a page that has examples of its own. */
    static final String EXAMPLE_STYLE_CLASS = "page-example";
    private static final String INITIAL_TEXT = "cryptocarver.initialText";

    private final Pane dock;
    private final Node ownClear;
    private final Node ownExample;
    private List<LentNode> lent = List.of();

    /** {@code ownExample} and {@code ownClear} are the buttons of the shell, already inside {@code dock}. */
    PageTools(Pane dock, Node ownExample, Node ownClear) {
        this.dock = dock;
        this.ownExample = ownExample;
        this.ownClear = ownClear;
    }

    /** Shows the tools of what is on screen in {@code place}; a page that returns a result can always be cleared. */
    void follow(Node place, boolean returnsResult, boolean hasExample) {
        lent.forEach(LentNode::back);
        lent = ShownNodes.matching(place, node -> node.getStyleClass().contains(STYLE_CLASS)).stream()
                .map(LentNode::new).toList();
        for (int at = 0; at < lent.size(); at++) lent.get(at).to(dock, at + 2);
        boolean example = hasExample && !lentHas(EXAMPLE_STYLE_CLASS);
        show(ownExample, example);
        show(ownClear, returnsResult && !lentHas(CLEARS_STYLE_CLASS));
        show(dock, returnsResult || example || !lent.isEmpty());
    }

    private boolean lentHas(String styleClass) {
        return lent.stream().anyMatch(row -> ShownNodes.first(row.node(),
                node -> node.getStyleClass().contains(styleClass)) != null);
    }

    /** Keeps what each field of a module says before anybody writes in it. */
    static void rememberInitialTexts(Node module) {
        MainAction.visit(module, node -> {
            if (node instanceof TextInputControl field) {
                field.getProperties().put(INITIAL_TEXT, field.getText() == null ? "" : field.getText());
            }
        });
    }

    /** Leaves the page on screen as it was when it was opened for the first time. */
    static void clear(Node place) {
        ShownNodes.visit(place, node -> {
            if (node instanceof TextInputControl field && !field.textProperty().isBound()) {
                Object initial = field.getProperties().get(INITIAL_TEXT);
                String text = initial == null ? "" : initial.toString();
                if (!text.equals(field.getText())) field.setText(text);
            }
        });
    }

    private static void show(Node node, boolean visible) {
        if (node == null) return;
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
