package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ThemePreference;
import javafx.collections.ListChangeListener;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;
import org.kordamp.ikonli.javafx.FontIcon;

import java.net.URL;
import java.util.List;

/**
 * What every dialog looks like: the theme of the application, a plain header and the icons of the rest.
 * Installed once, it also reaches the dialogs that the modules open on their own.
 */
final class DialogLook {
    private static final String STYLE_CLASS = "cc-dialog-pane";
    private static boolean installed;

    private DialogLook() { }

    static void install() {
        if (installed) return;
        installed = true;
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window window : List.copyOf(change.getAddedSubList())) {
                    if (window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane) dress(pane);
                }
            }
        });
    }

    static void dress(DialogPane pane) {
        if (pane.getStyleClass().contains(STYLE_CLASS)) return;
        pane.getStyleClass().add(STYLE_CLASS);
        boolean dark = SystemAppearance.resolve(AppSettings.getInstance().getThemePreference()) == ThemePreference.DARK;
        add(pane, "/css/styles.css");
        Monospace.install(pane.getStylesheets());
        add(pane, dark ? "/css/theme-dark.css" : "/css/theme-light.css");
        if (pane.getGraphic() == null) pane.setGraphic(icon(pane.getStyleClass()));
    }

    private static void add(DialogPane pane, String stylesheet) {
        URL url = DialogLook.class.getResource(stylesheet);
        if (url != null) pane.getStylesheets().add(url.toExternalForm());
    }

    /** The icon of an alert; a dialog that asks for something needs none. */
    private static FontIcon icon(List<String> kinds) {
        String name = kinds.contains("error") ? "error" : kinds.contains("warning") ? "warning"
                : kinds.contains("confirmation") ? "question" : kinds.contains("information") ? "info" : null;
        if (name == null) return null;
        FontIcon icon = IconRegistry.icon(name);
        icon.setIconSize(26);
        icon.getStyleClass().addAll("dialog-icon", "dialog-icon-" + name);
        return icon;
    }
}
