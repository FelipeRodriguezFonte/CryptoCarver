package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;

/** Shows the options of a list in the user's language while its values stay in English for the code. */
final class LocalizedChoices {
    private LocalizedChoices() { }

    static void install(ComboBox<String> combo) {
        if (combo == null) return;
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String value) {
                return UiText.localize(value);
            }

            @Override
            public String fromString(String text) {
                return text;
            }
        });
    }
}
