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
            Label timestampLabel = new Label(UiText.localize("Unix Timestamp (seconds):"));
            TextField timestampField = new TextField(String.valueOf(Instant.now().getEpochSecond()));
            Label dateLabel = new Label(UiText.localize("Human Date (UTC):"));
            TextField dateField = new TextField();
            dateField.setEditable(false);
            Button convertButton = new Button(UiText.localize("Convert"));
            convertButton.getStyleClass().add("primary-button");
            convertButton.setDefaultButton(true);
            convertButton.setOnAction(event -> {
                try {
                    String result = EpochTimestampConverter.toUtc(timestampField.getText());
                    dateField.setText(result);
                    Map<String, String> details = new HashMap<>();
                    details.put("Timestamp", timestampField.getText());
                    details.put("Result", result);
                    historyRecorder.accept("Epoch Converter", details);
                } catch (Exception exception) {
                    dateField.setText(UiText.localize("Invalid input"));
                }
            });
            root.getChildren().addAll(timestampLabel, timestampField, convertButton, dateLabel, dateField);
            convertButton.fire();
            bindDialogHelp(stage, root, "aux_epoch", "convert", "epoch_value", timestampField);
            bindDialogHelp(stage, root, "aux_epoch", "convert", "result", dateField);
            Scene scene = new Scene(root, 340, 220);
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
            VBox.setVgrow(root, javafx.scene.layout.Priority.ALWAYS);
            TextArea input = new TextArea();
            input.setPromptText(UiText.localize("Paste JSON here..."));
            TextArea output = new TextArea();
            output.setEditable(false);
            VBox.setVgrow(output, javafx.scene.layout.Priority.ALWAYS);
            Button formatButton = new Button(UiText.localize("Format JSON"));
            formatButton.getStyleClass().add("primary-button");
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
            root.getChildren().addAll(new Label(UiText.localize("Input:")), input, formatButton, problem, new Label(UiText.localize("Output:")), output);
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
