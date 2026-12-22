package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.crypto.ByteStatistics;
import com.cryptocarver.crypto.CharsetInspector;
import com.cryptocarver.crypto.HexInspector;
import com.cryptocarver.crypto.EBCDICConverter;
import com.cryptocarver.util.DataConverter;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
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
        output.setStyle("-fx-font-family: monospace;");
        ComboBox<String> format = new ComboBox<>();
        format.getItems().addAll("Hexadecimal", "Base64", "Base64URL", "Text (UTF-8)", "Binary", "Decimal");
        format.setValue("Hexadecimal");
        ComboBox<String> codePage = new ComboBox<>();
        codePage.getItems().addAll(EBCDICConverter.supportedCodePages().keySet());
        codePage.setValue("IBM037 — US/Canada");

        TextField viewOffset = new TextField("0");
        viewOffset.setPrefWidth(70);
        TextField viewLength = new TextField();
        viewLength.setPromptText(UiText.localize("View length"));
        viewLength.setPrefWidth(90);
        TextField selectionOffset = new TextField();
        selectionOffset.setPromptText(UiText.localize("Select offset"));
        selectionOffset.setPrefWidth(90);
        TextField selectionLength = new TextField();
        selectionLength.setPromptText(UiText.localize("Select length"));
        selectionLength.setPrefWidth(90);

        Button hex = new Button(UiText.localize("Hex view"));
        hex.setOnAction(event -> {
            try {
                byte[] bytes = GenericController.parseInput(input.getText(), format.getValue());
                int offset = parse(viewOffset, 0), length = parse(viewLength, bytes.length);
                int selectedOffset = selectionOffset.getText().isBlank() ? -1 : parse(selectionOffset, -1);
                int selectedLength = parse(selectionLength, 0);
                output.setText(HexInspector.render(bytes, offset, length, selectedOffset, selectedLength));
            } catch (Exception e) { output.setText(UiText.localize("Error: " + e.getMessage())); }
        });
        Button charsets = action(UiText.localize("Charsets"), input, format, output,
                bytes -> CharsetInspector.compare(bytes, codePage.getValue()));
        Button stats = action(UiText.localize("Statistics"), input, format, output, ByteStatistics::analyze);
        Button controls = action(UiText.localize("Controls"), input, format, output, DataConverter::visualizeBytes);
        Button xor = new Button("XOR");
        xor.setOnAction(event -> {
            try {
                byte[] left = GenericController.parseInput(input.getText(), format.getValue());
                byte[] right = GenericController.parseInput(secondInput.getText(), format.getValue());
                output.setText(HexInspector.render(DataConverter.xor(left, right), 0, left.length));
            } catch (Exception e) { output.setText(UiText.localize("Error: " + e.getMessage())); }
        });
        Button compare = new Button(UiText.localize("Compare"));
        compare.setOnAction(event -> {
            try {
                byte[] left = GenericController.parseInput(input.getText(), format.getValue());
                byte[] right = GenericController.parseInput(secondInput.getText(), format.getValue());
                int limit = Math.min(left.length, right.length), first = -1;
                for (int i = 0; i < limit; i++) if (left[i] != right[i]) { first = i; break; }
                output.setText(UiText.localize(first >= 0 ? "First difference: offset " + first + " (0x" + Integer.toHexString(first).toUpperCase() + ")"
                        : left.length == right.length ? "Buffers are identical." : "Buffers match for " + limit + " bytes; lengths differ."));
            } catch (Exception e) { output.setText(UiText.localize("Error: " + e.getMessage())); }
        });
        Button copy = new Button(UiText.localize("Copy result"));
        copy.setOnAction(event -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(output.getText());
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
        HBox actions = new HBox(8, hex, charsets, stats, controls, xor, compare, copy);
        HBox range = new HBox(6, new Label(UiText.localize("View:")), viewOffset, viewLength, new Label(UiText.localize("Selection:")), selectionOffset, selectionLength);
        HBox settings = new HBox(8, new Label(UiText.localize("Input format:")), format, new Label("EBCDIC:"), codePage);
        VBox root = new VBox(8, settings, new Label(UiText.localize("Input:")), input, range,
                new Label(UiText.localize("Second buffer (optional):")), secondInput, actions, new Label(UiText.localize("Inspection result:")), output);
        root.setPadding(new Insets(12));
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle(UiText.localize("CryptoCarver — Byte Inspector"));
        stage.setScene(new Scene(root, 780, 650));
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

    private static int parse(TextField field, int fallback) {
        return field.getText().isBlank() ? fallback : Integer.parseInt(field.getText().trim());
    }

    private static Button action(String label, TextArea input, ComboBox<String> format, TextArea output,
                                 java.util.function.Function<byte[], String> operation) {
        Button button = new Button(label);
        button.setOnAction(event -> {
            try { output.setText(operation.apply(GenericController.parseInput(input.getText(), format.getValue()))); }
            catch (Exception e) { output.setText(UiText.localize("Error: " + e.getMessage())); }
        });
        return button;
    }
}
