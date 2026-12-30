package com.cryptocarver.ui;

import java.util.regex.Pattern;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;

/** A path that does not fit shows its end, which is where the name of the file is, and all of it in the tooltip. */
final class PathFields {

    private static final Pattern PATH = Pattern.compile("(/|[A-Za-z]:[\\\\/]|\\\\\\\\).*[\\\\/].+");

    private PathFields() { }

    static void install(Parent module) {
        ModuleHelpInstaller.nodesById(module).values().forEach(nodes -> {
            for (Node node : nodes) {
                if (node instanceof TextField field && !(field instanceof PasswordField)) follow(field);
            }
        });
    }

    static boolean isPath(String text) {
        return text != null && text.length() < 4096 && PATH.matcher(text).matches();
    }

    private static void follow(TextField field) {
        Tooltip whole = new Tooltip();
        whole.textProperty().bind(field.textProperty());
        Tooltip usual = field.getTooltip();
        Runnable show = () -> {
            boolean path = isPath(field.getText());
            if (path) field.setTooltip(whole);
            else if (field.getTooltip() == whole) field.setTooltip(usual);
            if (path && !field.isFocused()) field.end();
        };
        // The field goes back to the start when it is written or first drawn, after telling its listeners.
        field.textProperty().addListener(observable -> Platform.runLater(show));
        field.widthProperty().addListener(observable -> Platform.runLater(show));
        field.focusedProperty().addListener((observable, before, focused) -> {
            if (!focused) show.run();
        });
        show.run();
    }
}
