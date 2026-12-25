package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import javafx.scene.control.Label;

/** The line under a data field: how many bytes it holds, or why they cannot be read yet. */
final class LiveInputInfo {
    private static final String ERROR_CLASS = "input-info-error";

    private LiveInputInfo() { }

    static void clear(Label info) {
        show(info, "", false);
    }

    static void bytes(Label info, int count) {
        show(info, count == 1 ? "1 byte" : count + " bytes", false);
    }

    static void invalid(Label info, String format) {
        show(info, UiText.localize("Not valid as " + format + " yet"), true);
    }

    /** The data is right, but not every value can be written in every format: BCD only has digits. */
    static void notWritable(Label info, int count, String format) {
        show(info, (count == 1 ? "1 byte" : count + " bytes") + " · " + UiText.localize("Cannot be written as " + format), true);
    }

    static void tooLong(Label info) {
        show(info, UiText.localize("Too long for a live result: press the button to calculate it"), false);
    }

    private static void show(Label info, String text, boolean error) {
        if (info == null) return;
        info.setText(text);
        info.getStyleClass().remove(ERROR_CLASS);
        if (error) info.getStyleClass().add(ERROR_CLASS);
    }
}
