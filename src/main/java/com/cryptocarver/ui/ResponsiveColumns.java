package com.cryptocarver.ui;

import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;

/**
 * What goes in at the left and what comes out at the right; in a narrow page, one under the other.
 * A page that hides one of the two gives all the width to the other.
 */
public final class ResponsiveColumns extends GridPane {
    private static final double FIRST_COLUMN = 52;

    private double minimumWidth = 740;
    private Boolean wide;
    private final javafx.beans.InvalidationListener shown = managed -> arrange();

    public ResponsiveColumns() {
        setHgap(16);
        setVgap(14);
        widthProperty().addListener((observable, before, width) -> arrange());
        getChildren().addListener((javafx.collections.ListChangeListener<Node>) change -> {
            while (change.next()) {
                change.getRemoved().forEach(part -> part.managedProperty().removeListener(shown));
                change.getAddedSubList().forEach(part -> part.managedProperty().addListener(shown));
            }
            wide = null;
            arrange();
        });
        arrange();
    }

    public double getMinimumWidth() { return minimumWidth; }

    /** The width from which the two columns fit side by side, for a form that needs more than most. */
    public void setMinimumWidth(double width) {
        minimumWidth = width;
        arrange();
    }

    private void arrange() {
        boolean fits = getWidth() >= minimumWidth && getChildren().stream().filter(Node::isManaged).count() > 1;
        if (wide != null && wide == fits) return;
        wide = fits;
        getColumnConstraints().setAll(fits
                ? new ColumnConstraints[] {column(FIRST_COLUMN), column(100 - FIRST_COLUMN)}
                : new ColumnConstraints[] {column(100)});
        for (int i = 0; i < getChildren().size(); i++) {
            Node part = getChildren().get(i);
            setConstraints(part, fits ? i : 0, fits ? 0 : i);
            setValignment(part, VPos.TOP);
            setFillHeight(part, false);
        }
    }

    private static ColumnConstraints column(double percent) {
        ColumnConstraints column = new ColumnConstraints();
        column.setPercentWidth(percent);
        column.setMinWidth(0);
        return column;
    }
}
