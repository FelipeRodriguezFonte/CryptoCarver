package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

/**
 * Hexadecimal drawn in blocks of four bytes. The blanks are only drawn: what is selected is always the
 * value itself, which {@link #valueArea} goes on holding, and so is what is copied unless the user
 * asked to copy it as it is shown.
 */
final class GroupedHexArea extends TextArea {
    private static final int BLOCK = 8;
    private static final int SMALLEST = 2 * BLOCK;

    private final TextArea valueArea;

    GroupedHexArea(TextArea valueArea) {
        this.valueArea = valueArea;
        setEditable(false);
        setWrapText(true);
        prefHeightProperty().bind(valueArea.prefHeightProperty());
        prefRowCountProperty().bind(valueArea.prefRowCountProperty());
        contextMenuProperty().bind(valueArea.contextMenuProperty());
        // Followed and not bound: the translation of a page also writes this text.
        setAccessibleText(valueArea.getAccessibleText());
        valueArea.accessibleTextProperty().addListener((observable, before, text) -> setAccessibleText(text));
        // What the menus and shortcuts of the application do with a selection, they do with that of the value.
        selectionProperty().addListener((observable, before, selection) ->
                valueArea.selectRange(positionInValue(selection.getStart()), positionInValue(selection.getEnd())));
    }

    static boolean canGroup(String value) {
        return value != null && value.length() > SMALLEST && value.length() % 2 == 0 && value.matches("[0-9A-Fa-f]+");
    }

    static String group(String value) { return ResultPanel.groupHex(value, BLOCK); }

    void refresh() {
        setText(canGroup(valueArea.getText()) ? group(valueArea.getText()) : "");
    }

    private int positionInValue(int position) {
        return (int) getText().substring(0, Math.min(position, getLength())).chars()
                .filter(character -> !Character.isWhitespace(character)).count();
    }

    String selectedValue() {
        return getSelectedText() == null ? "" : getSelectedText().replaceAll("\\s+", "");
    }

    @Override
    public void copy() {
        if (selectedValue().isEmpty()) return;
        ClipboardContent content = new ClipboardContent();
        content.putString(AppSettings.getInstance().isCopyResultAsShown() ? getSelectedText().strip() : selectedValue());
        Clipboard.getSystemClipboard().setContent(content);
    }
}
