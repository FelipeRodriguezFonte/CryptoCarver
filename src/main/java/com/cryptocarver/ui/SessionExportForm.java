package com.cryptocarver.ui;

import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.SessionExport;
import com.cryptocarver.service.SessionExport.Format;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.Locale;

/** What is asked before taking a session out: what for, and whether its keys go too. */
final class SessionExportForm extends VBox {
    private final ToggleGroup formats = new ToggleGroup();
    private final CheckBox keys = new CheckBox(t("keys"));

    private final SecretVisibilityProfile visibility;

    SessionExportForm(Format chosen, SecretVisibilityProfile visibility) {
        super(10);
        this.visibility = visibility;
        setId("sessionExportForm");
        for (Format format : Format.values()) {
            String name = format.name().toLowerCase(Locale.ROOT);
            RadioButton option = new RadioButton(t("format." + name));
            option.setId("sessionExport_" + name);
            option.setUserData(format);
            option.setToggleGroup(formats);
            option.setSelected(format == chosen);
            Label help = help(t("format." + name + ".help"));
            help.setPadding(new javafx.geometry.Insets(0, 0, 0, 24));
            option.setAccessibleHelp(help.getText());
            getChildren().add(new VBox(2, option, help));
        }
        // Whoever hides the values on the screen does not want them in a file.
        boolean free = visibility == SecretVisibilityProfile.FULL_LAB;
        keys.setId("sessionExportKeys");
        keys.setSelected(free);
        keys.setDisable(!free);
        VBox secrets = new VBox(2, keys, help(t(free ? "keys.help" : "keys.locked")));
        secrets.setPadding(new javafx.geometry.Insets(8, 0, 0, 0));
        getChildren().add(secrets);
        setPrefWidth(480);
    }

    Format format() { return (Format) formats.getSelectedToggle().getUserData(); }

    SessionExport.Scope scope() { return SessionExport.Scope.of(visibility, keys.isSelected()); }

    private static Label help(String text) {
        Label help = new Label(text);
        help.setWrapText(true);
        help.setMinHeight(Region.USE_PREF_SIZE);
        help.getStyleClass().add("helper-text");
        return help;
    }

    private static String t(String key) { return I18nService.getInstance().text("sessionExport." + key); }
}
