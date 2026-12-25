package com.cryptocarver.ui;

import com.cryptocarver.model.ClipboardEntry.Format;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.model.OperationFacts;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.service.FactNames;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the page on screen as data with names: what it was given, what was chosen and what it shows of the result.
 *
 * <p>Only what is on screen counts. A module keeps the fields of all its operations, and the ones of the others had
 * nothing to do with this result.</p>
 */
final class ScreenFacts {
    /** Fields whose label only makes sense beside them, with the id and the name they get. */
    private static final Map<String, String[]> OWN_NAMES = Map.ofEntries(
            own("symmetricKeyField", "key", "Key"), own("authMacKeyField", "key", "Key"), own("jwtKeyArea", "key", "Key"),
            own("cipherInputArea", "input", "Input"), own("authInputArea", "input", "Input"), own("hashInputArea", "input", "Input"),
            own("manualInputArea", "input", "Input"), own("batchInputArea", "input", "Input"),
            own("certInputArea", "certificate", "Certificate"), own("keyMaterialInputArea", "material", "Material"),
            own("envelopePrivateKeyArea", "envelopePrivateKey", "Private Key"), own("cmsInputArea", "cms", "CMS"),
            own("chainInputArea", "certificateChain", "Certificate Chain"), own("emvDolValuesArea", "emvDolValues", "Values"),
            own("ibm3624PanField", "validationData", "Validation data"), own("genOffsetPanField", "validationData", "Validation data"));
    /** A report with more names than this is a dump: it is read whole, and not datum by datum. */
    private static final int REPORT_ROWS = 40;

    private ScreenFacts() { }

    private static Map.Entry<String, String[]> own(String field, String id, String name) { return Map.entry(field, new String[] {id, name}); }

    static List<OperationFact> typed(Node page) { return typed(page, null); }

    /** @param pressed the button that ran the operation, to leave out what belongs to the others of the page */
    static List<OperationFact> typed(Node page, Node pressed) {
        List<OperationFact> facts = new ArrayList<>();
        for (Node node : answersOf(page, pressed)) {
            Node field = node instanceof ResultCard card ? card.isEditableOutput() ? card.getOutput() : null : node;
            OperationFact fact = field == null || field.isDisabled() ? null : read(field);
            if (fact != null) facts.add(fact);
        }
        return facts;
    }

    /**
     * The fields of the operation that {@code pressed} runs. A line parts the operations of a page: the ones below have
     * their own button, and the ones above share their fields unless this one asks for the same again.
     */
    private static List<Node> answersOf(Node page, Node pressed) {
        List<List<Node>> parts = new ArrayList<>(List.of(new ArrayList<>()));
        List<Node> own = null;
        for (Node node : ShownNodes.matching(page, node -> node instanceof ResultCard || node instanceof Separator || node instanceof Button || isAnswer(node))) {
            if (node instanceof Separator) parts.add(new ArrayList<>());
            else parts.get(parts.size() - 1).add(node);
            if (node == pressed) own = parts.get(parts.size() - 1);
        }
        List<Node> answers = new ArrayList<>();
        Set<String> asked = own == null ? Set.of() : namesIn(own);
        boolean below = false;
        for (List<Node> part : parts) {
            if (part == own) below = true;
            else if (!asked.isEmpty() && runsItself(part) && (below || namesIn(part).stream().anyMatch(asked::contains))) {
                part.stream().filter(ResultCard.class::isInstance).forEach(answers::add);
                continue;
            }
            withoutWhatFollowsTheResult(part, pressed).stream().filter(node -> !(node instanceof Button)).forEach(answers::add);
        }
        return answers;
    }

    /** Under the result there can be other operations over the same input, each with its own fields and buttons. */
    private static List<Node> withoutWhatFollowsTheResult(List<Node> part, Node pressed) {
        int card = -1;
        for (int index = 0; index < part.size(); index++) if (part.get(index) instanceof ResultCard) card = index;
        List<Node> after = part.subList(card + 1, part.size());
        return card > 0 && !after.contains(pressed) && after.stream().anyMatch(Button.class::isInstance) ? part.subList(0, card + 1) : part;
    }

    /** Whether it asks for something and ends with a button: the ones between fields only help to fill them in. */
    private static boolean runsItself(List<Node> part) {
        Node last = null;
        for (Node node : part) if (!(node instanceof ResultCard)) last = node;
        return last instanceof Button button && part.stream().anyMatch(ScreenFacts::isAnswer)
                && (button.getStyleClass().contains("primary-button") || button.getStyleClass().contains("secondary-button"));
    }

    private static Set<String> namesIn(List<Node> part) {
        Set<String> names = new HashSet<>();
        for (Node node : part) if (isAnswer(node)) names.add(nameOf(node));
        return names;
    }

    /** The value, its parts and the rows of the report of the last operation, as the card of the page has them. */
    static List<OperationFact> shown(ResultCard card, OperationResult result) {
        List<OperationFact> facts = new ArrayList<>();
        if (card == null || result == null || card.getOutput() == null || !card.showsLatest()) return facts;
        String text = card.getOutput().getText();
        if (text == null || text.isBlank()) return facts;
        Classification classification = result.getOutput() == null || result.getOutput().length == 0
                ? result.getEnrichedOutputClassification() : result.getOutputClassification();
        String operation = result.getOperation();
        // A token, a certificate or an XML document is the result, although it takes many lines.
        if (!card.showsReport() || text.strip().startsWith("<") || OperationFact.formatOf("", text) != Format.TEXT) {
            classification = OperationFacts.classificationOfResult(operation, classification);
            facts.add(new OperationFact(OperationFacts.OUTPUT_ID, OperationFacts.resultName(operation), text.strip(),
                    Kind.OUTPUT, classification, null));
            for (ResultCard.Part part : card.parts()) {
                facts.add(OperationFact.of(FactNames.ofKey(part.nameKey()), part.value(), Kind.OUTPUT, classification));
            }
            return facts;
        }
        List<OperationFact> rows = rowsOf(text, classification);
        if (rows.stream().anyMatch(row -> row.classification() == Classification.SECRET)) classification = Classification.SECRET;
        facts.add(new OperationFact(OperationFacts.REPORT_ID, "Report", text.strip(), Kind.OUTPUT, classification, Format.TEXT));
        facts.addAll(rows);
        return facts;
    }

    /** What a report says under a name; nothing when it is a table or a dump. */
    private static List<OperationFact> rowsOf(String text, Classification classification) {
        List<OperationFact> rows = new ArrayList<>();
        Set<String> names = new HashSet<>();
        String section = "";
        for (ReportText.Block block : ReportText.parse(text)) {
            if (block instanceof ReportText.Heading heading) section = heading.text();
            if (!(block instanceof ReportText.Row row) || row.value().isBlank()) continue;
            String name = FactNames.english(row.name());
            if (OperationFacts.isOwnSize(name, row.value().strip())) continue;
            if (!names.add(name)) {
                name = FactNames.english(section) + FactNames.WITHIN + name;
                // A table says the same names over and over: it is read as a whole.
                if (section.isBlank() || !names.add(name)) return List.of();
            }
            if (rows.size() == REPORT_ROWS) return List.of();
            Classification own = OperationFacts.classificationOf(name, row.value());
            rows.add(OperationFact.of(name, row.value().strip(), Kind.OUTPUT, own == Classification.SECRET ? own : classification));
        }
        return rows;
    }

    private static boolean isAnswer(Node node) {
        return node instanceof TextInputControl || node instanceof ComboBoxBase || node instanceof Spinner
                || node instanceof CheckBox || node instanceof RadioButton;
    }

    private static OperationFact read(Node field) {
        if (field instanceof TextInputControl text) {
            if (!text.isEditable() || text.getText() == null || text.getText().isBlank()) return null;
            // How many bytes to make or for how many days: it says how it was done and is no datum to use again.
            if (OperationFacts.isQuantity(OperationFacts.idOfControl(id(field)), text.getText().strip())) {
                return fact(field, text.getText().strip(), Kind.SETTING, Classification.PUBLIC, Format.TEXT);
            }
            Classification classification = field instanceof PasswordField || PrivateKeyMaterialDetector.containsPrivateMaterial(text.getText(), 0)
                    ? Classification.SECRET : strictest(OperationFacts.classificationOf(id(field), text.getText()),
                            OperationFacts.classificationOf(nameOf(field), text.getText()));
            return fact(field, text.getText().strip(), Kind.INPUT, classification, formatOf(text));
        }
        String choice = null;
        if (field instanceof ComboBox<?> list && FieldFormats.isOfFormats(list)) return null;
        if (field instanceof ComboBox<?> list) choice = chosen(list);
        else if (field instanceof ComboBoxBase<?> date) choice = date.getValue() == null ? null : date.getValue().toString();
        else if (field instanceof Spinner<?> number) choice = String.valueOf(number.getValue());
        else if (field instanceof RadioButton option) choice = option.isSelected() ? FactNames.english(option.getText()) : null;
        else if (field instanceof CheckBox option && option.isSelected()) {
            return option.getText() == null || option.getText().isBlank() ? null
                    : new OperationFact(OperationFacts.idOfControl(id(field)), FactNames.english(option.getText()), "true", Kind.SETTING, Classification.PUBLIC, Format.TEXT);
        }
        return choice == null || choice.isBlank() ? null : fact(field, choice, Kind.SETTING, Classification.PUBLIC, Format.TEXT);
    }

    private static Classification strictest(Classification byId, Classification byName) {
        return byName == Classification.SECRET ? byName : byId;
    }

    private static <T> String chosen(ComboBox<T> list) {
        T value = list.getValue();
        if (value == null || value instanceof String) return (String) value;
        String shown = list.getConverter() == null ? null : list.getConverter().toString(value);
        return shown == null ? value.toString() : shown;
    }

    private static OperationFact fact(Node field, String value, Kind kind, Classification classification, Format format) {
        String[] own = OWN_NAMES.get(id(field));
        return own != null ? new OperationFact(own[0], own[1], value, kind, classification, format)
                : new OperationFact(OperationFacts.idOfControl(id(field)), nameOf(field), value, kind, classification, format);
    }

    /** The English name of a field, from what is written beside it. */
    static String nameOf(Node field) {
        String[] own = OWN_NAMES.get(id(field));
        if (own != null) return own[1];
        Label label = MissingInput.labelOf(field);
        for (String text : new String[] {label == null ? null : label.getText(), field.getAccessibleText()}) {
            String original = label != null && text == label.getText() ? ModuleI18n.englishOf(label) : null;
            String name = original != null ? FactNames.clean(original) : text == null ? "" : FactNames.english(text);
            name = name.replaceFirst("(?i)^(?:or )?paste (?:an? )?", "");
            if (!name.isBlank() && name.length() <= FactNames.LONGEST && name.indexOf('{') < 0 && !name.startsWith("---")) {
                return Character.toUpperCase(name.charAt(0)) + name.substring(1);
            }
        }
        return OperationFacts.nameOfControl(id(field));
    }

    private static Format formatOf(TextInputControl field) {
        ComboBox<String> selector = FieldFormats.selectorOf(field);
        Format chosen = selector == null ? null : FieldFormats.of(selector.getValue());
        if (chosen != null) return chosen;
        Format plain = Format.inferFormat(field.getText());
        return ByteFields.infoOf(field) != null && plain == Format.HEX ? plain : OperationFact.formatOf(nameOf(field), field.getText());
    }

    private static String id(Node field) { return field.getId() == null ? "field" : field.getId(); }
}
