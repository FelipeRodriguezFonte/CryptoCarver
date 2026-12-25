package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.crypto.ByteStatistics;
import com.cryptocarver.crypto.CharsetInspector;
import com.cryptocarver.crypto.HexInspector;
import com.cryptocarver.crypto.EBCDICConverter;
import com.cryptocarver.util.DataConverter;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import java.util.function.Consumer;

/** Dedicated byte-analysis tool, intentionally separate from transformations. */
public final class ByteInspectorWindow {
    private ByteInspectorWindow() { }

    public static void show(Stage owner) {
        show(owner, null, null);
    }

    public static void show(Stage owner, com.cryptocarver.model.help.HelpContextState helpState,
            Consumer<com.cryptocarver.model.help.HelpContext> helpOpener) {
        TextArea input = new TextArea();
        input.setPromptText(UiText.localize("Bytes to inspect"));
        input.setPrefRowCount(5);
        TextArea secondInput = new TextArea();
        secondInput.setPromptText(UiText.localize("Second buffer (only for XOR / Compare)"));
        secondInput.setPrefRowCount(3);
        TextArea output = new TextArea();
        output.setEditable(false);
        output.setWrapText(false);
        output.setPrefRowCount(16);
        output.getStyleClass().add("cipher-monospace");
        ComboBox<String> format = new ComboBox<>();
        format.getItems().addAll("Hexadecimal", "Base64", "Base64URL", "Text (UTF-8)", "Binary", "Decimal");
        LocalizedChoices.install(format);
        format.setValue("Hexadecimal");
        ComboBox<String> codePage = new ComboBox<>();
        codePage.getItems().addAll(EBCDICConverter.supportedCodePages().keySet());
        codePage.setValue("IBM037 — US/Canada");

        TextField viewOffset = new TextField("0");
        viewOffset.setPrefWidth(70);
        TextField viewLength = new TextField();
        viewLength.setPromptText(UiText.localize("All"));
        viewLength.setPrefWidth(80);
        TextField selectionOffset = new TextField();
        selectionOffset.setPromptText("—");
        selectionOffset.setPrefWidth(80);
        TextField selectionLength = new TextField();
        selectionLength.setPromptText("—");
        selectionLength.setPrefWidth(80);

        Label problem = InlineValidationSupport.problem();
        Button hex = new Button(UiText.localize("Hex view"));
        hex.setOnAction(event -> InlineValidationSupport.attempt(output, problem, () -> {
            byte[] bytes = GenericController.parseInput(input.getText(), format.getValue());
            int offset = parse(viewOffset, 0), length = parse(viewLength, bytes.length);
            int selectedOffset = selectionOffset.getText().isBlank() ? -1 : parse(selectionOffset, -1);
            int selectedLength = parse(selectionLength, 0);
            return hexView(HexInspector.render(bytes, offset, length, selectedOffset, selectedLength));
        }));
        Button charsets = action(UiText.localize("Charsets"), input, format, output, problem,
                bytes -> charsets(CharsetInspector.compare(bytes, codePage.getValue())));
        Button stats = action(UiText.localize("Statistics"), input, format, output, problem,
                bytes -> ReportText.localizeLines(ByteStatistics.analyze(bytes)));
        Button controls = action(UiText.localize("Controls"), input, format, output, problem, DataConverter::visualizeBytes);
        Button xor = new Button("XOR");
        xor.setOnAction(event -> InlineValidationSupport.attempt(output, problem, () -> {
            byte[] left = GenericController.parseInput(input.getText(), format.getValue());
            byte[] right = GenericController.parseInput(secondInput.getText(), format.getValue());
            return hexView(HexInspector.render(DataConverter.xor(left, right), 0, left.length));
        }));
        Button compare = new Button(UiText.localize("Compare"));
        compare.setOnAction(event -> InlineValidationSupport.attempt(output, problem, () -> {
            byte[] left = GenericController.parseInput(input.getText(), format.getValue());
            byte[] right = GenericController.parseInput(secondInput.getText(), format.getValue());
            int limit = Math.min(left.length, right.length), first = -1;
            for (int i = 0; i < limit; i++) if (left[i] != right[i]) { first = i; break; }
            return UiText.localize(first >= 0 ? "First difference: offset " + first + " (0x" + Integer.toHexString(first).toUpperCase() + ")"
                    : left.length == right.length ? "Buffers are identical." : "Buffers match for " + limit + " bytes; lengths differ.");
        }));
        Button copy = new Button(UiText.localize("Copy result"));
        copy.setOnAction(event -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(output.getText());
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
        hex.getStyleClass().add("primary-button");
        copy.getStyleClass().add("quiet-button");
        for (Button button : new Button[] {hex, charsets, stats, controls, xor, compare, copy}) {
            button.setMinWidth(Button.USE_PREF_SIZE);
        }
        FlowPane settings = flow(pair("Input format:", format), pair("EBCDIC:", codePage));
        FlowPane range = flow(pair("View from offset:", viewOffset), pair("Length:", viewLength),
                pair("Highlight from offset:", selectionOffset), pair("Length:", selectionLength));
        VBox root = new VBox(8, settings, label("Input:"), input, range, flow(hex, charsets, stats, controls),
                label("Second buffer (optional):"), secondInput, flow(xor, compare), problem,
                ExpandedTextViewer.row(label("Inspection result:"), ExpandedTextViewer.gap(), copy), output);
        VBox.setVgrow(output, javafx.scene.layout.Priority.ALWAYS);
        root.setPadding(new Insets(12));
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle(UiText.localize("CryptoCarver — Byte Inspector"));
        stage.setScene(OwnedScene.of(root, 820, 760, owner));
        if (helpState != null) {
            ContextualHelpButtonBinder help = new ContextualHelpButtonBinder(helpState, context -> {
                helpState.replace(context);
                if (helpOpener != null) helpOpener.accept(context);
            });
            help.bind("aux_byte_inspector", "aux_byte_inspector", "hex_view", "representation", hex);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "charsets", "charset", charsets);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "statistics", "source", stats);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "controls", "source", controls);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "xor", "selection", xor);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "compare", "selection", compare);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "copy", "selection", copy);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "select_representation", "representation", format);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "open", "source", input);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "compare", "selection", secondInput);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "hex_view", "offset", viewOffset);
            help.bind("aux_byte_inspector", "aux_byte_inspector", "hex_view", "length", viewLength);
            help.setActiveRoute("aux_byte_inspector");
            help.setEnabled(com.cryptocarver.model.AppSettings.getInstance().isContextualHelpEnabled());
            stage.setOnHidden(event -> help.close());
        }
        stage.show();
    }

    /** The lines of bytes are data, also when they happen to say something. */
    private static String hexView(String view) {
        return view.lines().map(line -> line.matches("[0-9A-F]{8} .*") ? line : com.cryptocarver.service.ReportWords.sentence(line))
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    /** What is said of the bytes; what each charset reads in them stays as it is. */
    private static String charsets(String report) {
        int read = report.indexOf("\nUTF-8: ");
        return read < 0 ? ReportText.localizeLines(report) : ReportText.localizeLines(report.substring(0, read)) + "\n" + report.substring(read);
    }

    private static Label label(String text) {
        return new Label(UiText.localize(text));
    }

    private static HBox pair(String text, javafx.scene.Node field) {
        Label label = label(text);
        label.setMinWidth(Label.USE_PREF_SIZE);
        label.setLabelFor(field);
        return ExpandedTextViewer.row(label, field);
    }

    /** Goes on in the next line when the window is narrow, so no button is cut. */
    private static FlowPane flow(javafx.scene.Node... nodes) {
        FlowPane flow = new FlowPane(12, 8, nodes);
        flow.setRowValignment(javafx.geometry.VPos.CENTER);
        return flow;
    }

    private static int parse(TextField field, int fallback) {
        return field.getText().isBlank() ? fallback : Integer.parseInt(field.getText().trim());
    }

    private static Button action(String label, TextArea input, ComboBox<String> format, TextArea output, Label problem,
                                 java.util.function.Function<byte[], String> operation) {
        Button button = new Button(label);
        button.setOnAction(event -> InlineValidationSupport.attempt(output, problem,
                () -> operation.apply(GenericController.parseInput(input.getText(), format.getValue()))));
        return button;
    }
}
