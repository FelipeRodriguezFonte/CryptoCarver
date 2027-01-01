package com.cryptocarver.ui;

import javafx.beans.InvalidationListener;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.text.Text;

import java.util.Set;

/**
 * Lets a field of one line show a value that does not fit in it, such as an AES-256 key, in as many lines
 * as it needs. It goes on being a {@link TextField}: the value has no line breaks and nothing else changes.
 */
final class WrappedValue {
    /** A longer one goes back to a single line, and to its end with the keyboard: it would push out the form. */
    static final int MOST_LINES = 6;
    private static final String INSTALLED = "cryptocarver.wrappedValue";
    /** Keys whose field has an information line of its own, and so is not in the catalogue of {@link ByteFields}. */
    private static final Set<String> OTHERS = Set.of("symmetricKeyField", "authMacKeyField", "kdfInputField", "kdfSaltField",
            "kdfInfoField", "ivField", "aadField", "gcmTagField", "keyLabDetailValueField", "thalesCryptogramField");

    private final TextField field;
    private Text text;
    private int lines = 1;
    /** Bound, as the style sheets would put theirs again. */
    private final DoubleProperty height = new SimpleDoubleProperty();
    private double usualMinHeight;
    private boolean measuring;

    private WrappedValue(TextField field) { this.field = field; }

    static void install(Parent module) {
        MainAction.visit(module, node -> {
            if (node instanceof TextInputControl field && field.getId() != null && OTHERS.contains(field.getId())) install(field);
        });
    }

    static void install(TextInputControl input) {
        if (!(input instanceof TextField field) || field instanceof PasswordField || field.getProperties().containsKey(INSTALLED)) return;
        WrappedValue wrapped = new WrappedValue(field);
        field.getProperties().put(INSTALLED, wrapped);
        InvalidationListener changed = observable -> wrapped.measure();
        field.skinProperty().addListener(observable -> { wrapped.text = null; wrapped.measure(); });
        field.widthProperty().addListener(changed);
        field.insetsProperty().addListener(changed);
        field.fontProperty().addListener(changed);
        field.textProperty().addListener(changed);
        wrapped.measure();
    }

    /** The lines that the value takes on screen. */
    static int linesOf(TextField field) {
        return field.getProperties().get(INSTALLED) instanceof WrappedValue wrapped ? wrapped.lines : 1;
    }

    private void measure() {
        if (measuring || field.getSkin() == null) return;
        if (text == null) for (Node each : field.lookupAll(".text")) if (each instanceof Text last) text = last; // After that of the prompt.
        double room = field.getWidth() - field.getInsets().getLeft() - field.getInsets().getRight() - 2;
        if (text == null || room <= 0) return;
        measuring = true;
        try {
            Text one = new Text("0");
            one.setFont(field.getFont());
            double line = one.getLayoutBounds().getHeight();
            Text whole = new Text(field.getText());
            whole.setFont(field.getFont());
            whole.setWrappingWidth(room);
            int needed = Math.max(1, (int) Math.round(whole.getLayoutBounds().getHeight() / line));
            boolean fits = needed <= MOST_LINES;
            text.setWrappingWidth(fits ? room : 0);
            if (fits && text.getLayoutX() < 0) showFromTheStart();
            int now = fits ? needed : 1;
            height.set(Math.ceil(now * line + field.getInsets().getTop() + field.getInsets().getBottom()));
            if (now == lines) return;
            if (lines == 1) {
                usualMinHeight = field.getMinHeight();
                field.minHeightProperty().bind(height);
            } else if (now == 1) {
                field.minHeightProperty().unbind();
                field.setMinHeight(usualMinHeight);
            }
            lines = now;
            grown();
        } finally {
            measuring = false;
        }
    }

    /** In a single line it was scrolled to follow the cursor. */
    private void showFromTheStart() {
        int anchor = field.getAnchor(), caret = field.getCaretPosition();
        field.selectRange(0, 0);
        field.selectRange(anchor, caret);
    }

    private void grown() {
        field.requestLayout();
        // What is in a tab does not tell its pane that it has grown.
        for (Node up = field.getParent(); up != null; up = up.getParent()) if (up instanceof TabPane pane) pane.requestLayout();
    }
}
