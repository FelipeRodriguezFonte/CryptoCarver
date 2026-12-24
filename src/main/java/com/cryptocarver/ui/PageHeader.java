package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * The line with the name of the page and its buttons. In a narrow window those with the style {@code gives-way}
 * leave, in the order they are written, before the name has to be split inside a word. All of them are also in the menus.
 */
public final class PageHeader extends HBox {
    private static final String GIVES_WAY = "gives-way";
    /** Two lines never split evenly. */
    private static final double TWO_LINES = 0.62;
    private final Text word = new Text();

    public PageHeader() {
        // Otherwise it is never narrower than all its buttons, and the last one is left outside the window.
        setMinWidth(0);
    }

    @Override
    protected void layoutChildren() {
        fit();
        super.layoutChildren();
    }

    private void fit() {
        double needed = snappedLeftInset() + snappedRightInset() - getSpacing();
        List<Node> optional = new ArrayList<>();
        for (Node node : getChildren()) {
            boolean givesWay = node.getStyleClass().contains(GIVES_WAY);
            if (!givesWay && !node.isManaged()) continue;
            if (givesWay) optional.add(node);
            needed += getSpacing() + (node instanceof HBox path && path.getStyleClass().contains("breadcrumb-container") ? path(path) : node.prefWidth(-1));
        }
        for (Node node : optional) {
            boolean leaves = needed > getWidth();
            if (leaves) needed -= getSpacing() + node.prefWidth(-1);
            if (node.isManaged() == leaves) {
                node.setManaged(!leaves);
                node.setVisible(!leaves);
            }
        }
    }

    /** What the path cannot do without: the name of the page, in two lines at most, and its status. */
    private double path(HBox path) {
        double width = path.snappedLeftInset() + path.snappedRightInset();
        for (Node node : path.getChildren()) {
            if ("breadcrumbOperationLabel".equals(node.getId())) {
                if (node.isManaged()) width += name((Label) node);
            } else if (node.isManaged() && "pageStatusLabel".equals(node.getId())) {
                width += path.getSpacing() + ((Region) node).prefWidth(-1);
            }
        }
        return Math.max(width, path.getMinWidth());
    }

    private double name(Label name) {
        double line = name.prefWidth(-1);
        double longest = 0;
        word.setFont(name.getFont());
        for (String part : name.getText() == null ? new String[0] : name.getText().split("\\s+")) {
            word.setText(part);
            longest = Math.max(longest, word.getLayoutBounds().getWidth());
        }
        return Math.min(line, Math.max(Math.ceil(longest) + 2, line * TWO_LINES));
    }
}
