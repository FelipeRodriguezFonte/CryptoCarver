package com.cryptocarver.ui;

import javafx.beans.InvalidationListener;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;

import java.util.ArrayList;
import java.util.List;

/**
 * The main button of a page and those beside it, repeated at the foot while the form is longer than the window
 * and hides them. It goes away when the page is scrolled down to the real ones. What comes out under a long form
 * is brought into view too.
 */
final class PageActionBar {
    /** What is left above the result when the page goes down to it. */
    private static final double MARGIN = 12;

    private final ScrollPane scroll;
    private final Node page;
    private final Pane bar;
    private List<Button> repeated = List.of();
    private boolean asked;
    private boolean awaited;

    PageActionBar(ScrollPane scroll, Pane page, Pane bar) {
        this.scroll = scroll;
        this.page = page;
        this.bar = bar;
        InvalidationListener changed = change -> ask();
        page.needsLayoutProperty().addListener(changed);
        scroll.vvalueProperty().addListener(changed);
        scroll.viewportBoundsProperty().addListener(changed);
        show(List.of());
        scroll.sceneProperty().addListener((observable, before, scene) -> {
            if (scene != null) scene.focusOwnerProperty().addListener((focus, from, to) -> uncover(to));
        });
    }

    /** Once for all that changes in one go, and when it already has its place. */
    private void ask() {
        if (asked) return;
        asked = true;
        Platform.runLater(() -> {
            asked = false;
            List<Button> hidden = hidden();
            if (!hidden.equals(repeated)) show(hidden);
        });
    }

    private List<Button> hidden() {
        Button main = MainAction.find(page).orElse(null);
        if (main == null || main.getScene() == null || bottom(main) <= foot()) return List.of();
        List<Button> row = new ArrayList<>(List.of(main));
        if (main.getParent() instanceof HBox || main.getParent() instanceof FlowPane) {
            for (Node beside : main.getParent().getChildrenUnmodifiable()) {
                if (beside instanceof Button button && button != main && button.isVisible() && button.isManaged()) row.add(button);
            }
        }
        return row;
    }

    private void show(List<Button> row) {
        repeated = row;
        for (Node old : bar.getChildren()) {
            if (old instanceof Button copy) {
                copy.textProperty().unbind();
                copy.disableProperty().unbind();
            }
        }
        bar.getChildren().setAll(row.stream().map(PageActionBar::copy).toList());
        bar.setVisible(!row.isEmpty());
        bar.setManaged(!row.isEmpty());
    }

    private static Button copy(Button original) {
        Button copy = new Button();
        copy.textProperty().bind(original.textProperty());
        copy.disableProperty().bind(original.disabledProperty());
        copy.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        copy.setAccessibleHelp(original.getAccessibleHelp());
        copy.getStyleClass().setAll(original.getStyleClass());
        copy.setOnAction(event -> original.fire());
        return copy;
    }

    /** The field the cursor goes to with the keyboard is not left under the bar. */
    private void uncover(Node field) {
        if (field == null || !bar.isVisible() || !inside(field)) return;
        double under = bottom(field) - (foot() - bar.getHeight());
        double room = page.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        if (under > 0 && under <= bar.getHeight() + field.getLayoutBounds().getHeight() && room > 0) {
            scroll.setVvalue(Math.min(scroll.getVmax(), scroll.getVvalue() + (under + MARGIN) / room));
        }
    }

    private boolean inside(Node field) {
        for (Node up = field; up != null; up = up.getParent()) if (up == page) return true;
        return false;
    }

    // ---- The result --------------------------------------------------------------------------

    /** Somebody has pressed a button: what comes out is to be seen, unlike what is calculated while typing. */
    void pressed() { awaited = true; }

    void published(Node result) {
        if (!awaited || result == null) return;
        awaited = false;
        Platform.runLater(() -> {
            if (result.getScene() == null) return;
            result.getScene().getRoot().applyCss();
            result.getScene().getRoot().layout();
            Bounds shown = result.localToScene(result.getBoundsInLocal());
            double top = scroll.localToScene(0, 0).getY();
            double seen = foot() - Math.max(top, shown.getMinY());
            double room = page.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
            boolean enough = shown.getMinY() >= top && seen >= Math.min(shown.getHeight(), scroll.getViewportBounds().getHeight() / 2);
            if (enough || room <= 0) return;
            double place = shown.getMinY() - page.localToScene(page.getBoundsInLocal()).getMinY();
            scroll.setVvalue(Math.max(0, Math.min(1, (place - MARGIN) / room)));
        });
    }

    private double foot() { return scroll.localToScene(0, 0).getY() + scroll.getViewportBounds().getHeight() + 1; }

    private static double bottom(Node node) { return node.localToScene(node.getBoundsInLocal()).getMaxY(); }
}
