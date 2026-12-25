package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.ResultExplainer.Explanation;
import com.cryptocarver.service.ResultExplainer.Row;
import com.cryptocarver.service.ResultExplainer.Step;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/** The steps of an explanation, one under another, each with the values it works on. */
final class ExplanationPanel {
    private final Label title = new Label();
    private final Button close = new Button();
    private final VBox steps = new VBox(14);
    private final Consumer<String> status;
    private Explanation explanation;

    ExplanationPanel(VBox container, Runnable onClose, Consumer<String> status) {
        this.status = status;
        container.getStyleClass().add("explanation");
        title.getStyleClass().add("explanation-title");
        close.setId("explanationCloseButton");
        close.getStyleClass().add("secondary-button");
        close.setOnAction(event -> onClose.run());
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(8, title, space, close);
        header.setAlignment(Pos.CENTER_LEFT);
        steps.setId("explanationSteps");
        container.getChildren().setAll(header, steps);
    }

    void show(Explanation shown) {
        explanation = shown;
        steps.getChildren().clear();
        int number = 0;
        for (Step step : shown.steps()) steps.getChildren().add(step(++number, step));
    }

    /** After choosing whether bytes are drawn in groups. */
    void redraw() { if (explanation != null) show(explanation); }

    /** Leaves nothing behind: the steps may show a key. */
    void clear() {
        explanation = null;
        steps.getChildren().clear();
    }

    void localize() {
        title.setText(text("explain.title"));
        close.setText(text("explain.close"));
        if (explanation != null) show(explanation);
    }

    private Node step(int number, Step step) {
        Label mark = new Label(String.valueOf(number));
        mark.getStyleClass().add("explanation-number");
        mark.setMinWidth(Region.USE_PREF_SIZE);
        Label name = new Label(text("explain." + step.id(), step));
        name.getStyleClass().add("explanation-step-title");
        name.setWrapText(true);
        Label meaning = new Label(text("explain." + step.id() + ".text", step));
        meaning.getStyleClass().add("explanation-text");
        meaning.setWrapText(true);
        meaning.setMinHeight(Region.USE_PREF_SIZE);
        VBox content = new VBox(6, name, meaning);
        if (!step.rows().isEmpty()) content.getChildren().add(rows(step));
        HBox.setHgrow(content, Priority.ALWAYS);
        HBox line = new HBox(12, mark, content);
        line.setAlignment(Pos.TOP_LEFT);
        return line;
    }

    private Node rows(Step step) {
        GridPane table = new GridPane();
        table.getStyleClass().add("explanation-values");
        table.setHgap(14);
        table.setVgap(5);
        ColumnConstraints names = new ColumnConstraints();
        names.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        table.getColumnConstraints().setAll(names, values);
        int index = 0;
        for (Row row : step.rows()) {
            Label name = new Label(StartPage.say(row.label()));
            name.getStyleClass().add(row.label().key() == null ? "explanation-value" : "explanation-label");
            GridPane.setValignment(name, VPos.TOP);
            table.add(name, 0, index);
            table.add(value(row.value()), 1, index++);
        }
        return table;
    }

    private Node value(String content) {
        Label value = new Label(AppSettings.getInstance().isGroupResultBytes() ? content : withoutGrouping(content));
        value.getStyleClass().addAll("explanation-value", "explanation-copyable");
        value.setWrapText(true);
        value.setMinHeight(Region.USE_PREF_SIZE);
        value.setTooltip(new javafx.scene.control.Tooltip(text("explain.copy")));
        value.setOnMouseClicked(event -> {
            ClipboardContent copied = new ClipboardContent();
            copied.putString(AppSettings.getInstance().isCopyResultAsShown() ? value.getText() : withoutGrouping(content));
            Clipboard.getSystemClipboard().setContent(copied);
            status.accept(text("explain.copied"));
        });
        return value;
    }

    /** Bytes are explained in groups; without them they are ready to be used. */
    static String withoutGrouping(String content) {
        String joined = content.replaceAll("\\s+", "");
        return joined.matches("[0-9A-Fa-f]+") ? joined : content;
    }

    private static String text(String key) {
        return I18nService.getInstance().text(key);
    }

    private static String text(String key, Step step) {
        return step.arguments().isEmpty() ? text(key) : I18nService.getInstance().text(key, step.arguments().toArray());
    }
}
