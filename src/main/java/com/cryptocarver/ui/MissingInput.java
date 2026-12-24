package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Tells a datum the reader has still to give from an operation that failed, and finds the field it goes in.
 *
 * <p>Most screens only say what is missing. Pressing the button with a field empty is not a failure, so the banner
 * says just that, and takes the reader to the empty field whose name the message uses. When no name matches, it
 * points at a field only if there is a single one to fill in.</p>
 */
final class MissingInput {
    private static final Pattern ASKS = Pattern.compile("(?iu)^(?:"
            // Spanish
            + "(?:indica|introduce|pega|faltan?|selecciona|elige|escribe|pon|añade|carga|genera|abre|rellena|hacen? falta|se necesitan?|primero|antes)\\b.*"
            + "|(?:todos los campos|no se ha (?:proporcionado|indicado)|no hay (?:ning|nada)|no se encontraron filas).*"
            + "|.*\\b(?:es obligatori[oa]|son obligatori[oa]s|está vací[oa]|están vací[oa]s|no pued[ea]n? estar vací[oa]s?)\\.?"
            // English
            + "|(?:please |first )?(?:enter|provide|paste|select|choose|type|specify|fill in|add|load|generate|open)\\b.*"
            + "|(?:missing|all fields|both|no rows|no [\\p{L}#\\d -]+ (?:provided|selected|entered|loaded))\\b.*"
            + "|.*\\b(?:is|are) (?:required|empty|missing)\\.?"
            + "|.*\\b(?:must|cannot|can not) (?:not )?be empty\\.?"
            + ")$", Pattern.DOTALL);
    private static final Pattern OPTIONAL = Pattern.compile("(?iu)opcional|optional|no hace falta|if any|si procede");
    /** What says nothing about which field it is. */
    private static final Set<String> COMMON = Set.of("indica", "introd", "pega", "falta", "faltan", "selecc", "elige",
            "escrib", "hace", "hacen", "necesi", "antes", "primer", "para", "como", "este", "esta", "todos", "campo", "campos",
            "enter", "provid", "please", "paste", "missin", "select", "choose", "specif", "requir", "empty", "must", "with",
            "from", "that", "this", "before", "first", "operac", "operat", "ejecut", "execut", "formato", "format",
            "hexade", "hex", "texto", "text", "base64", "area", "entrad", "input", "datos", "data", "filas", "rows");
    /** How a message calls what the operation works on, and how its field is called when it has no other name. */
    private static final Pattern THE_INPUT = Pattern.compile("(?iu)\\b(?:datos|entrada|filas|texto|data|input|rows|text|payload)\\b");
    /** Something to do in another place, which no field on this page asks for. */
    private static final Pattern ELSEWHERE = Pattern.compile("(?iu)^(?:genera|carga|generate|load)\\b.*", Pattern.DOTALL);

    private MissingInput() { }

    /** The part of the message that asks for something, or null when it tells a failure. */
    static String request(UserFacingError error) {
        String detail = error == null || error.detail() == null ? "" : error.detail().strip();
        if (detail.isEmpty() || detail.length() > 240 || detail.contains("\n")) return null;
        if (ASKS.matcher(detail).matches() && !detail.contains(": ")) return detail;
        // "No se puede procesar el archivo: Indica la clave": what comes last is what to do.
        int frame = detail.lastIndexOf(": ");
        String last = frame < 0 ? detail : detail.substring(frame + 2).strip();
        return !last.isEmpty() && ASKS.matcher(last).matches() ? InlineValidationSupport.sentence(last)
                : ASKS.matcher(detail).matches() ? detail : null;
    }

    /** The empty field the message talks about, among those on screen; null when it is not clear. */
    static Node field(Node page, String message) {
        List<Node> empty = ShownNodes.matching(page, MissingInput::isEmptyField);
        if (ELSEWHERE.matcher(message).matches()) return null;
        Set<String> said = words(message);
        Node best = null;
        double bestMatch = 0;
        List<Node> toFill = new ArrayList<>();
        for (Node field : empty) {
            String name = name(field);
            if (OPTIONAL.matcher(name).find()) continue;
            toFill.add(field);
            double match = match(words(name), said);
            if (match > bestMatch) {
                best = field;
                bestMatch = match;
            }
        }
        if (best != null) return best;
        if (toFill.size() == 1) return toFill.get(0);
        if (!THE_INPUT.matcher(message).find()) return null;
        return toFill.stream().filter(field -> THE_INPUT.matcher(name(field)).find()).findFirst().orElse(null);
    }

    /** The field whose whole name is in the reason why its value is not good: "KEK must be 16, 24 or 32 bytes". */
    static Node named(Node page, String message) {
        Set<String> said = words(message);
        Node best = null;
        int longest = 0;
        for (Node field : ShownNodes.matching(page, node -> node instanceof TextInputControl text && text.isEditable() && !text.isDisabled())) {
            String label = label(field);
            Set<String> name = words(label == null ? field.getAccessibleText() : label);
            if (name.size() > longest && said.containsAll(name)) {
                best = field;
                longest = name.size();
            }
        }
        return best;
    }

    static boolean isEmptyField(Node node) {
        if (node.isDisabled()) return false;
        if (node instanceof TextInputControl text) {
            return text.isEditable() && text.isFocusTraversable() && (text.getText() == null || text.getText().isBlank());
        }
        return node instanceof ComboBox<?> combo && combo.isFocusTraversable()
                && combo.getValue() == null && !combo.getItems().isEmpty();
    }

    /** How much of the name of the field the message says. */
    private static double match(Set<String> name, Set<String> said) {
        if (name.isEmpty()) return 0;
        long shared = name.stream().filter(said::contains).count();
        return shared == 0 ? 0 : shared + (double) shared / name.size();
    }

    /** What the reader sees next to the field: its label, what it says while empty and what a screen reader says. */
    static String name(Node field) {
        StringBuilder name = new StringBuilder();
        String label = label(field);
        if (label != null) name.append(label).append(' ');
        if (field.getAccessibleText() != null) name.append(field.getAccessibleText()).append(' ');
        if (name.isEmpty() || name.toString().isBlank()) {
            String prompt = field instanceof TextInputControl text ? text.getPromptText()
                    : field instanceof ComboBoxBase<?> combo ? combo.getPromptText() : null;
            if (prompt != null) name.append(prompt);
        }
        return name.toString();
    }

    private static String label(Node field) {
        Label label = labelOf(field);
        return label == null ? null : label.getText();
    }

    /** The label written before or above the field, or before the row or the group the field opens. */
    static Label labelOf(Node field) {
        Node shown = field;
        for (Parent place = field.getParent(); place != null; shown = place, place = place.getParent()) {
            Integer row = place instanceof GridPane ? row(shown) : null;
            Label before = null;
            for (Node node : place.getChildrenUnmodifiable()) {
                if (node == shown) break;
                if (row != null && !row.equals(row(node))) continue;
                Label label = heading(node, field.isVisible());
                if (label != null) before = label;
                else if (!(node instanceof Labeled) && node.getClass() != Region.class) before = null;
            }
            if (before == null && row != null) before = above(place, shown, field.isVisible());
            if (before != null) return before;
            if (place.getChildrenUnmodifiable().size() > 1 && place.getChildrenUnmodifiable().get(0) != shown) return null;
        }
        return null;
    }

    /** A label, alone or at the start of a line that has no other field to write in. */
    private static Label heading(Node node, boolean shown) {
        if (node instanceof Label text) {
            return (text.isVisible() || !shown) && text.getText() != null && !text.getText().isBlank() ? text : null;
        }
        if (!(node instanceof Pane line) || line.getChildren().isEmpty()) return null;
        if (!(line instanceof HBox) && !(line instanceof FlowPane) && line.getChildren().size() > 1) return null;
        if (line.getChildren().stream().anyMatch(TextInputControl.class::isInstance)) return null;
        return line.getChildren().get(0) instanceof Label text ? heading(text, shown) : null;
    }

    private static Label above(Parent grid, Node cell, boolean shown) {
        return grid.getChildrenUnmodifiable().stream()
                .filter(node -> row(node) == row(cell) - 1 && column(node) == column(cell)).map(node -> heading(node, shown))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static int row(Node node) { return GridPane.getRowIndex(node) == null ? 0 : GridPane.getRowIndex(node); }

    private static int column(Node node) { return GridPane.getColumnIndex(node) == null ? 0 : GridPane.getColumnIndex(node); }

    /** The beginnings of the words, without accents, so that "certificados" and "certificado" are the same. */
    private static Set<String> words(String text) {
        Set<String> words = new LinkedHashSet<>();
        if (text == null) return words;
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        for (String written : plain.split("[^\\p{L}\\d]+")) {
            String word = written.toLowerCase(Locale.ROOT);
            String start = word.length() > 6 ? word.substring(0, 6) : word;
            // Two letters are a name only in capitals: CN, IV.
            if ((word.length() >= 3 || word.length() == 2 && written.equals(written.toUpperCase(Locale.ROOT))) && !COMMON.contains(start) && !COMMON.contains(word)) words.add(start);
        }
        return words;
    }
}
