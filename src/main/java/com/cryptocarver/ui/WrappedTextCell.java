package com.cryptocarver.ui;

import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.text.Text;

/** A cell that shows its whole text in as many lines as its column needs. */
final class WrappedTextCell<S> extends TableCell<S, String> {
    private static final double SIDES = 20;
    private final Text text = new Text();

    WrappedTextCell(TableColumn<S, String> column) {
        text.getStyleClass().add("cell-text");
        text.wrappingWidthProperty().bind(column.widthProperty().subtract(SIDES));
    }

    @Override
    protected void updateItem(String value, boolean empty) {
        super.updateItem(value, empty);
        text.setText(empty ? "" : value);
        setGraphic(empty || value == null ? null : text);
    }
}
