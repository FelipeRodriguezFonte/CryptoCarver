package com.cryptocarver.ui;

import com.cryptocarver.model.ClipboardEntry.Format;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextInputControl;

import java.util.List;
import java.util.Set;

/** Which selector says how the content of a field is written, and what it says. */
final class FieldFormats {
    /** Those that are read in the format of the toolbar. */
    private static final Set<String> BY_TOOLBAR = Set.of("cipherInputArea", "authInputArea", "hashInputArea");

    private FieldFormats() { }

    /** The selector of the field, or null when it is always read the same way. */
    @SuppressWarnings("unchecked")
    static ComboBox<String> selectorOf(TextInputControl field) {
        String id = field.getId();
        if (id == null || field.getScene() == null) return null;
        // The page for public keys shares the input of the symmetric one and has its own selector.
        List<String> selectors = BY_TOOLBAR.contains(id) ? List.of("asymmetricInputFormatCombo", "inputFormatCombo")
                : List.of(id.replaceFirst("(?:Area|Field)$", "") + "FormatCombo");
        for (String selector : selectors) {
            Node found = ShownNodes.first(field.getScene().getRoot(), node -> selector.equals(node.getId()));
            if (found instanceof ComboBox<?> combo && isOfFormats(combo)) return (ComboBox<String>) combo;
        }
        return null;
    }

    /** Whether it chooses how something is written, and not a kind of block or of certificate. */
    static boolean isOfFormats(ComboBox<?> combo) {
        return combo.getItems().stream().anyMatch(item -> item instanceof String name && of(name) == Format.HEX);
    }

    static Format of(String name) {
        if (name == null) return null;
        return switch (GenericController.normalizeFormatName(name)) {
            case "Hexadecimal", "Hex" -> Format.HEX;
            case "Base64" -> Format.BASE64;
            case "Base64URL" -> Format.BASE64URL;
            case "Base64 (PEM)" -> Format.PEM;
            case "Text (UTF-8)", "UTF-8", "Text" -> Format.TEXT;
            default -> null;
        };
    }

    /** Leaves the selector as the value needs it; false when it has no such format. */
    static boolean choose(ComboBox<String> selector, Format format) {
        if (selector == null || of(selector.getValue()) == format) return true;
        for (String item : selector.getItems()) {
            if (of(item) != format) continue;
            selector.setValue(item);
            return true;
        }
        return false;
    }
}
