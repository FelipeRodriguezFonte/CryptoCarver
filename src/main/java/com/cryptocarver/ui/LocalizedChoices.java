package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;

import java.util.Set;
import java.util.function.Function;

/** Shows the options of a list in the user's language while its values stay in English for the code. */
final class LocalizedChoices {
    /**
     * The lists whose options are phrases. Lists of algorithms and formats read the same in every language, and
     * lists of keys or profiles hold names the user chose, which must be shown as they are.
     */
    static final Set<String> PHRASES = Set.of("fpeOperationCombo", "modOperationCombo", "cborViewCombo",
            "dukptSchemeCombo", "dukptTdesUsageCombo", "dukptAesUsageCombo", "dukptAesPinOperationCombo",
            "cvvTypeCombo", "asn1TypeCombo", "asn1EncodeTypeCombo", "authMacTruncationCombo",
            "ebcdicDirectionCombo", "batchOperationCombo", "endianWordSizeCombo");

    private LocalizedChoices() { }

    @SuppressWarnings("unchecked")
    static void installIn(Node module) {
        MainAction.visit(module, node -> {
            if (node instanceof ComboBox<?> combo && combo.getId() != null && PHRASES.contains(combo.getId())) {
                install((ComboBox<String>) combo);
            }
        });
    }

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

    /** For a list that is only chosen from and whose options are not plain text. */
    static <T> void install(ComboBox<T> combo, Function<T, String> words) {
        if (combo == null) return;
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(T value) { return value == null ? "" : words.apply(value); }

            @Override
            public T fromString(String text) { return combo.getValue(); }
        });
    }
}
