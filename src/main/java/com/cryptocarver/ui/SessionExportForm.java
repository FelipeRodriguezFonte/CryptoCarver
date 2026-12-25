package com.cryptocarver.ui;

import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.SessionExport;
import com.cryptocarver.service.SessionExport.Format;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What is asked before taking a session out: what for, one thing or several, and whether its keys go too. */
final class SessionExportForm extends VBox {
    private final Map<Format, CheckBox> formats = new EnumMap<>(Format.class);
    private final CheckBox keys = new CheckBox(t("keys"));

    private final SecretVisibilityProfile visibility;

    SessionExportForm(Collection<Format> chosen, SecretVisibilityProfile visibility) {
        super(10);
        this.visibility = visibility;
        setId("sessionExportForm");
        for (Format format : Format.values()) {
            String name = format.name().toLowerCase(Locale.ROOT);
            CheckBox option = new CheckBox(t("format." + name));
            option.setId("sessionExport_" + name);
            option.setSelected(chosen.contains(format));
            Label help = under(t("format." + name + ".help"));
            option.setAccessibleHelp(help.getText());
            formats.put(format, option);
            getChildren().add(new VBox(2, option, help));
        }
        // Whoever hides the values on the screen does not want them in a file.
        boolean free = visibility == SecretVisibilityProfile.FULL_LAB;
        keys.setId("sessionExportKeys");
        keys.setSelected(free);
        keys.setDisable(!free);
        VBox secrets = new VBox(2, keys, under(t(free ? "keys.help" : "keys.locked")));
        secrets.setPadding(new javafx.geometry.Insets(8, 0, 0, 0));
        // Always there, so that the dialog does not jump when a box is ticked.
        Label where = help("");
        where.setId("sessionExportWhere");
        where.textProperty().bind(Bindings.createStringBinding(() -> t(switch (formats().size()) {
            case 0 -> "where.none";
            case 1 -> "where.file";
            default -> "where.folder";
        }), ticks()));
        getChildren().addAll(secrets, where);
        setPrefWidth(480);
    }

    /** What has been ticked, in the order in which it is offered. */
    List<Format> formats() { return formats.entrySet().stream().filter(entry -> entry.getValue().isSelected()).map(Map.Entry::getKey).toList(); }

    BooleanBinding isEmpty() { return Bindings.createBooleanBinding(() -> formats().isEmpty(), ticks()); }

    SessionExport.Scope scope() { return SessionExport.Scope.of(visibility, keys.isSelected()); }

    private javafx.beans.Observable[] ticks() {
        return formats.values().stream().map(CheckBox::selectedProperty).toArray(javafx.beans.Observable[]::new);
    }

    /** What explains a box starts where the text of the box does. */
    private static Label under(String text) {
        Label help = help(text);
        help.setPadding(new javafx.geometry.Insets(0, 0, 0, 24));
        return help;
    }

    private static Label help(String text) {
        Label help = new Label(text);
        help.setWrapText(true);
        help.setMinHeight(Region.USE_PREF_SIZE);
        help.getStyleClass().add("helper-text");
        return help;
    }

    private static String t(String key) { return I18nService.getInstance().text("sessionExport." + key); }
}
