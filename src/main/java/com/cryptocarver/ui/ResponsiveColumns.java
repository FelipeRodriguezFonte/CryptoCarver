package com.cryptocarver.ui;

import javafx.beans.InvalidationListener;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;

/**
 * What goes in at the left and what comes out at the right; in a narrow page, one under the other.
 * A page that hides one of the two gives all the width to the other. Next to a longer form, the result
 * stays in sight while the page is scrolled; one that asks for it takes the height of the form too.
 */
public final class ResponsiveColumns extends GridPane {
    /** What is left above the result when the page is scrolled. */
    private static final double MARGIN = 12;

    private double firstShare = 52;
    private double minimumWidth = 740;
    private Boolean wide;
    private final InvalidationListener shown = managed -> arrange();

    public ResponsiveColumns() {
        setHgap(16);
        setVgap(14);
        widthProperty().addListener((observable, before, width) -> {
            arrange();
            askAgain();
        });
        getChildren().addListener((javafx.collections.ListChangeListener<Node>) change -> {
            while (change.next()) {
                change.getRemoved().forEach(part -> part.managedProperty().removeListener(shown));
                change.getAddedSubList().forEach(part -> part.managedProperty().addListener(shown));
            }
            wide = null;
            arrange();
        });
        arrange();
        sceneProperty().addListener((observable, before, scene) -> watch(scene == null ? null : scrollAround()));
        heightProperty().addListener(moved);
        heightProperty().addListener((observable, before, height) -> askAgain());
    }

    /** Those above keep the height they were told before this one was known, and while they lay out they do not hear of it. */
    private void askAgain() { javafx.application.Platform.runLater(this::requestLayout); }

    // ---- The result, in sight ----------------------------------------------------------------

    private final InvalidationListener moved = change -> follow();
    private ScrollPane scroll;

    private ScrollPane scrollAround() {
        for (Parent up = getParent(); up != null; up = up.getParent()) if (up instanceof ScrollPane found) return found;
        return null;
    }

    private void watch(ScrollPane around) {
        if (scroll == around) return;
        if (scroll != null) {
            scroll.vvalueProperty().removeListener(moved);
            scroll.viewportBoundsProperty().removeListener(moved);
        }
        scroll = around;
        if (scroll != null) {
            scroll.vvalueProperty().addListener(moved);
            scroll.viewportBoundsProperty().addListener(moved);
        }
        follow();
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        follow();
    }

    /** Moves the second column down as much as the page has gone up, within the height of the first one. */
    private void follow() {
        if (getChildren().size() < 2) return;
        Node result = getChildren().get(1);
        double down = 0;
        if (result instanceof ResultCard card && scroll != null) {
            // Beside the form it follows the page down; on top it starts where the columns do, under the tabs or a note.
            Node page = scroll.getContent();
            double above = page == null || !Boolean.TRUE.equals(wide) ? 0 : page.sceneToLocal(localToScene(0, 0)).getY();
            double window = scroll.getViewportBounds().getHeight();
            card.allowHeight(Math.floor(window - 2 * MARGIN - Math.max(0, Math.min(above - MARGIN, window / 3))));
        }
        if (Boolean.TRUE.equals(wide) && scroll != null && scroll.getContent() != null) {
            Node page = scroll.getContent();
            double window = scroll.getViewportBounds().getHeight();
            double hidden = Math.max(0, page.getLayoutBounds().getHeight() - window)
                    * (scroll.getVvalue() - scroll.getVmin()) / (scroll.getVmax() - scroll.getVmin());
            double top = page.sceneToLocal(localToScene(0, 0)).getY();
            double height = result.getLayoutBounds().getHeight();
            // One taller than the window could never be read to its end.
            if (height + 2 * MARGIN <= window) down = Math.max(0, Math.min(hidden + MARGIN - top, getHeight() - height));
        }
        result.setTranslateY(Math.rint(down));
    }

    public double getMinimumWidth() { return minimumWidth; }

    /** The width from which the two columns fit side by side, for a form that needs more than most. */
    public void setMinimumWidth(double width) {
        minimumWidth = width;
        arrange();
    }

    public double getFirstShare() { return firstShare; }

    /** How much of the width, out of 100, the first column takes when the two are side by side. */
    public void setFirstShare(double share) {
        firstShare = share;
        wide = null;
        arrange();
    }

    private boolean fits(double width) {
        return width >= minimumWidth && getChildren().stream().filter(Node::isManaged).count() > 1;
    }

    /** The height at the width asked for, also before the columns have it: a tab nobody has opened yet has none. */
    @Override
    protected double computePrefHeight(double asked) {
        // Who asks without a width, as a tab pane does, gets the height of the one it has: a text in lines is taller than in one.
        double width = asked < 0 && getWidth() > 0 ? getWidth() : asked;
        boolean fits = fits(width);
        if (width < 0 || Boolean.valueOf(fits).equals(wide)) return super.computePrefHeight(width);
        double room = width - snappedLeftInset() - snappedRightInset();
        double height = 0;
        int counted = 0;
        for (int i = 0; i < getChildren().size(); i++) {
            Node part = getChildren().get(i);
            if (!part.isManaged()) continue;
            double share = i == 0 ? firstShare : 100 - firstShare;
            double tall = part.prefHeight(fits ? (room - getHgap()) * share / 100 : room);
            height = fits ? Math.max(height, tall) : height + tall + (counted > 0 ? getVgap() : 0);
            counted++;
        }
        return snappedTopInset() + height + snappedBottomInset();
    }

    private void arrange() {
        boolean fits = fits(getWidth());
        if (wide != null && wide == fits) return;
        wide = fits;
        getColumnConstraints().setAll(fits
                ? new ColumnConstraints[] {column(firstShare), column(100 - firstShare)}
                : new ColumnConstraints[] {column(100)});
        for (int i = 0; i < getChildren().size(); i++) {
            Node part = getChildren().get(i);
            setConstraints(part, fits ? i : 0, fits ? 0 : i);
            setValignment(part, VPos.TOP);
            setFillHeight(part, part instanceof ResultCard card && card.isFilling());
        }
    }

    private static ColumnConstraints column(double percent) {
        ColumnConstraints column = new ColumnConstraints();
        column.setPercentWidth(percent);
        column.setMinWidth(0);
        return column;
    }
}
