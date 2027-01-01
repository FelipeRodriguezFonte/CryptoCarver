package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Pane;

import java.util.List;
import java.util.Optional;

/**
 * The buttons that act on a whole page, such as clearing it. A page declares them in a row with the
 * style class {@code page-tools} wherever it reads best; the shell shows that row in its header, so
 * they are always in the same place and take no room from the form. A page without a button of its
 * own to clear it gets the one of the shell.
 */
final class PageTools {
    static final String STYLE_CLASS = "page-tools";
    static final String CLEARS_STYLE_CLASS = "page-clear";
    /** Also the choices go back to what they were: beside the button that clears, one was taken for the other. */
    static final String RESETS_STYLE_CLASS = "page-reset";
    private static final String INITIAL_TEXT = "cryptocarver.initialText";

    private final Pane dock;
    private final Node ownClear;
    private final Node ownExample;
    private List<LentNode> lent = List.of();
    private Node reset;

    /** {@code ownExample} and {@code ownClear} are the buttons of the shell, already inside {@code dock}. */
    PageTools(Pane dock, Node ownExample, Node ownClear) {
        this.dock = dock;
        this.ownExample = ownExample;
        this.ownClear = ownClear;
    }

    /** Shows the tools of what is on screen in {@code place}; a page that returns a result can always be cleared. */
    void follow(Node place, boolean returnsResult, boolean hasExample) {
        show(reset, true); // Hidden it would not be found the next time.
        lent.forEach(LentNode::back);
        lent = ShownNodes.matching(place, node -> node.getStyleClass().contains(STYLE_CLASS)).stream()
                .map(LentNode::new).toList();
        for (int at = 0; at < lent.size(); at++) lent.get(at).to(dock, at + 2);
        reset = lentWith(RESETS_STYLE_CLASS);
        show(reset, false);
        boolean example = hasExample;
        show(ownExample, example);
        show(ownClear, returnsResult && !lentHas(CLEARS_STYLE_CLASS));
        show(dock, returnsResult || example || !lent.isEmpty());
    }

    private boolean lentHas(String styleClass) { return lentWith(styleClass) != null; }

    private Node lentWith(String styleClass) {
        return lent.stream().map(row -> ShownNodes.first(row.node(), node -> node.getStyleClass().contains(styleClass)))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    /** The button that clears the page on screen, its own or the one of the shell. */
    Optional<Button> clearButton() {
        if (lentWith(CLEARS_STYLE_CLASS) instanceof Button own) return Optional.of(own);
        return ownClear instanceof Button shell && shell.isVisible() ? Optional.of(shell) : Optional.empty();
    }

    /** The one that gives the page on screen its default choices, which is used from the menu. */
    Optional<Button> resetButton() {
        return reset instanceof Button own ? Optional.of(own) : Optional.empty();
    }

    /** Keeps what each field of a module says before anybody writes in it. */
    static void rememberInitialTexts(Node module) {
        MainAction.visit(module, node -> {
            if (node instanceof TextInputControl field) {
                field.getProperties().put(INITIAL_TEXT, field.getText() == null ? "" : field.getText());
            }
        });
    }

    /** Leaves the page that is open as it was when it was opened for the first time, also in what its options hide. */
    static void clear(Node place) {
        ShownNodes.visitPage(place, node -> {
            if (node instanceof TextInputControl field) startAgain(field);
        });
    }

    /** What the field said before anybody wrote in it. */
    static String initialText(TextInputControl field) {
        Object initial = field.getProperties().get(INITIAL_TEXT);
        return initial == null ? "" : initial.toString();
    }

    static void startAgain(TextInputControl field) {
        if (!field.textProperty().isBound() && !initialText(field).equals(field.getText())) field.setText(initialText(field));
    }

    private static void show(Node node, boolean visible) {
        if (node == null) return;
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
