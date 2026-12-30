package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.util.EpochTimestampConverter;
import com.cryptocarver.util.JsonTextFormatter;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/** Creates the standalone utility windows exposed by the main shell. */
public final class UtilityToolsCoordinator {
    private final Supplier<Scene> ownerSceneSupplier;
    private final BiConsumer<String, Map<String, String>> historyRecorder;
    private final BiConsumer<String, String> errorPresenter;
    private final com.cryptocarver.model.help.HelpContextState helpState;
    private final Consumer<com.cryptocarver.model.help.HelpContext> helpOpener;
    private final java.util.List<ContextualHelpButtonBinder> helpBinders = new java.util.ArrayList<>();

    public UtilityToolsCoordinator(Supplier<Scene> ownerSceneSupplier,
            BiConsumer<String, Map<String, String>> historyRecorder,
            BiConsumer<String, String> errorPresenter) {
        this(ownerSceneSupplier, historyRecorder, errorPresenter, null, null);
    }

    public UtilityToolsCoordinator(Supplier<Scene> ownerSceneSupplier,
            BiConsumer<String, Map<String, String>> historyRecorder,
            BiConsumer<String, String> errorPresenter,
            com.cryptocarver.model.help.HelpContextState helpState,
            Consumer<com.cryptocarver.model.help.HelpContext> helpOpener) {
        this.ownerSceneSupplier = ownerSceneSupplier;
        this.historyRecorder = historyRecorder;
        this.errorPresenter = errorPresenter;
        this.helpState = helpState;
        this.helpOpener = helpOpener == null ? ignored -> { } : helpOpener;
    }

    public void handleEpochConverter() {
        try {
            Stage stage = new Stage();
            stage.setTitle(UiText.localize("Epoch Converter"));
            VBox root = new VBox(10);
            root.getStyleClass().add("secondary-window");
            root.setPadding(new Insets(16));
            TextField timestampField = new TextField();
            TextField dateField = new TextField();
            Label problem = InlineValidationSupport.problem();
            // Each field writes the other one as it is typed; what is not valid yet leaves the other empty.
            converts(timestampField, dateField, problem, "Not a whole number of seconds.",
                    EpochTimestampConverter::toUtc);
            converts(dateField, timestampField, problem, "Not a date: use 2026-12-30T10:15:00Z or 2026-12-30 10:15.",
                    text -> String.valueOf(EpochTimestampConverter.toEpoch(text)));
            Button now = new Button(UiText.localize("Now"));
            now.getStyleClass().add("secondary-button");
            now.setOnAction(event -> timestampField.setText(String.valueOf(Instant.now().getEpochSecond())));
            root.getChildren().addAll(new Label(UiText.localize("Unix Timestamp (seconds):")),
                    withCopy(timestampField, "Copy the timestamp", now),
                    new Label(UiText.localize("Human Date (UTC):")), withCopy(dateField, "Copy the date"), problem);
            now.fire();
            bindDialogHelp(stage, root, "aux_epoch", "convert", "epoch_value", timestampField);
            bindDialogHelp(stage, root, "aux_epoch", "convert", "result", dateField);
            Scene scene = new Scene(root, 460, 210);
            copyStylesheets(scene);
            stage.setScene(scene);
            stage.show();
        } catch (Exception exception) {
            errorPresenter.accept("Tool Error", exception.getMessage());
        }
    }

    public void handleJsonFormatter() {
        try {
            Stage stage = new Stage();
            stage.setTitle(UiText.localize("JSON Formatter"));
            VBox root = new VBox(10);
            root.getStyleClass().add("secondary-window");
            root.setPadding(new Insets(12));
            VBox.setVgrow(root, Priority.ALWAYS);
            TextArea input = new TextArea();
            input.setPromptText(UiText.localize("Paste JSON here..."));
            TextArea output = new TextArea();
            output.setEditable(false);
            VBox.setVgrow(output, Priority.ALWAYS);
            Button formatButton = new Button(UiText.localize("Format JSON"));
            formatButton.getStyleClass().add("primary-button");
            Button copyButton = copyButton(output, "Copy");
            copyButton.disableProperty().bind(output.textProperty().isEmpty());
            Label problem = InlineValidationSupport.problem();
            formatButton.setOnAction(event -> InlineValidationSupport.attempt(output, problem, () -> {
                String formatted;
                try {
                    formatted = JsonTextFormatter.format(input.getText());
                } catch (Exception exception) {
                    throw new IllegalArgumentException("Invalid JSON: " + exception.getMessage(), exception);
                }
                historyRecorder.accept("JSON Formatter", new HashMap<>());
                return formatted;
            }));
            root.getChildren().addAll(new Label(UiText.localize("Input:")), input, new HBox(8, formatButton, copyButton), problem, new Label(UiText.localize("Output:")), output);
            bindDialogHelp(stage, root, "aux_json", "format", "input", input);
            bindDialogHelp(stage, root, "aux_json", "format", "output", output);
            Scene scene = new Scene(root, 680, 520);
            copyStylesheets(scene);
            stage.setScene(scene);
            stage.show();
        } catch (Exception exception) {
            errorPresenter.accept("Tool Error", exception.getMessage());
        }
    }

    private interface Conversion { String apply(String text); }

    private static void converts(TextField from, TextField to, Label problem, String invalid, Conversion conversion) {
        from.textProperty().addListener((observable, before, text) -> {
            // The one being written by the other has nobody typing in it.
            if (to.getProperties().containsKey("converting")) return;
            from.getProperties().put("converting", true);
            try {
                String converted = "";
                boolean valid = true;
                try {
                    if (!text.isBlank()) converted = conversion.apply(text);
                } catch (NumberFormatException | java.time.DateTimeException exception) {
                    valid = false;
                }
                to.setText(converted);
                problem.setText(valid ? "" : "✗ " + UiText.localize(invalid));
                problem.setVisible(!valid);
            } finally {
                from.getProperties().remove("converting");
            }
        });
    }

    private static HBox withCopy(TextField field, String accessible, Button... more) {
        HBox.setHgrow(field, Priority.ALWAYS);
        Button copy = copyButton(field, accessible);
        copy.disableProperty().bind(field.textProperty().isEmpty());
        HBox row = new HBox(8, field, copy);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        row.getChildren().addAll(1, java.util.List.of(more));
        return row;
    }

    private static Button copyButton(TextInputControl source, String accessible) {
        Button copy = new Button(UiText.localize("Copy"));
        copy.setAccessibleText(UiText.localize(accessible));
        copy.getStyleClass().add("secondary-button");
        copy.setMinWidth(Region.USE_PREF_SIZE);
        copy.setOnAction(event -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(source.getText());
            Clipboard.getSystemClipboard().setContent(content);
        });
        return copy;
    }

    public void setContextualHelpEnabled(boolean enabled) {
        for (ContextualHelpButtonBinder binder : helpBinders) binder.setEnabled(enabled);
    }

    private void bindDialogHelp(Stage stage, VBox root, String operation, String action, String field,
            javafx.scene.Node target) {
        if (helpState == null || target == null) return;
        ContextualHelpButtonBinder binder = (ContextualHelpButtonBinder) stage.getProperties().get("contextualHelpBinder");
        if (binder == null) {
            binder = new ContextualHelpButtonBinder(helpState, context -> {
                helpState.setOperation(context.operationId());
                helpState.setAction(context.actionId());
                helpState.setField(context.fieldId());
                helpOpener.accept(context);
            });
            stage.getProperties().put("contextualHelpBinder", binder);
            helpBinders.add(binder);
            ContextualHelpButtonBinder closingBinder = binder;
            stage.setOnHidden(event -> { closingBinder.close(); helpBinders.remove(closingBinder); });
        }
        binder.bind(operation, operation, action, field, target);
        binder.setActiveRoute(operation);
        binder.setEnabled(com.cryptocarver.model.AppSettings.getInstance().isContextualHelpEnabled());
    }

    private void copyStylesheets(Scene scene) {
        Scene ownerScene = ownerSceneSupplier.get();
        if (ownerScene != null) {
            scene.getStylesheets().addAll(ownerScene.getStylesheets());
        }
    }
}
