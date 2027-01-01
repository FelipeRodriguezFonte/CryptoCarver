package com.cryptocarver.ui;

import javafx.beans.InvalidationListener;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

/**
 * The size of what is written in the fields. An area with a PEM in it takes up to two points less, when that is
 * what its lines of 64 characters need to stay whole: broken in two, they are hard to compare with another copy.
 */
final class DataFont {
    private static final String SIZE = "cryptocarver.dataFontSize";
    private static final int PEM_LINE = 64;
    private static final int LEAST = 2;
    /** The border and the margin of the text inside an area, and the bar to scroll it. */
    private static final double AROUND = 2 + 16 + 14;

    private DataFont() { }

    static void set(TextInputControl field, double size) {
        boolean followed = field.getProperties().put(SIZE, size) != null;
        if (!followed && field instanceof TextArea area) {
            InvalidationListener changed = observable -> write(area);
            area.widthProperty().addListener(changed);
            area.textProperty().addListener(changed);
        }
        write(field);
    }

    private static void write(TextInputControl field) {
        double size = (double) field.getProperties().get(SIZE);
        double fitting = field instanceof TextArea area && holdsPem(area.getText()) ? fitting(area, size) : size;
        String style = "-fx-font-size: " + (fitting == Math.rint(fitting) ? String.valueOf((int) fitting) : String.valueOf(fitting)) + "px;";
        if (!style.equals(field.getStyle())) field.setStyle(style);
    }

    private static boolean holdsPem(String text) { return text != null && text.contains("-----BEGIN "); }

    /** The size as it was chosen when not even the smallest would do. */
    private static double fitting(TextArea area, double size) {
        double room = area.getWidth() - AROUND;
        if (room <= 0) return size;
        Text line = new Text("0".repeat(PEM_LINE));
        line.setFont(Font.font(area.getFont().getFamily(), 100));
        double most = Math.floor(room / line.getLayoutBounds().getWidth() * 200) / 2;
        return most >= size || most < size - LEAST ? size : most;
    }
}
