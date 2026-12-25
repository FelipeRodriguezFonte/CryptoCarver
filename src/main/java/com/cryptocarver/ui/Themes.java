package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ThemePreference;
import com.cryptocarver.service.I18nService;
import javafx.collections.ObservableList;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Puts the chosen theme on the windows and offers the others. */
public final class Themes {
    private static final String SHEET = "/css/theme-";
    private static final int SAMPLE = 16;

    private Themes() { }

    /** The style sheets of the chosen theme, as they are added to a scene. */
    public static List<String> current() {
        return SystemAppearance.resolve(AppSettings.getInstance().getThemePreference()).stylesheets().stream()
                .map(sheet -> Themes.class.getResource(sheet).toExternalForm()).toList();
    }

    /** Changes the theme of all that is open. */
    static void choose(ThemePreference theme) {
        AppSettings.getInstance().setThemePreference(theme);
        List<String> chosen = current();
        for (Window window : List.copyOf(Window.getWindows())) {
            Scene scene = window.getScene();
            if (scene == null) continue;
            replace(scene.getStylesheets(), chosen);
            if (scene.getRoot() instanceof DialogPane pane) replace(pane.getStylesheets(), chosen);
        }
    }

    /** In the place of the one before: what comes after a theme, such as the size of a presentation, still wins. */
    static void replace(ObservableList<String> sheets, List<String> chosen) {
        int first = 0;
        while (first < sheets.size() && !isTheme(sheets.get(first))) first++;
        if (first == sheets.size() || sheets.containsAll(chosen) && sheets.stream().filter(Themes::isTheme).count() == chosen.size()) return;
        List<String> next = new ArrayList<>(sheets);
        next.removeIf(Themes::isTheme);
        next.addAll(first, chosen);
        sheets.setAll(next);
    }

    private static boolean isTheme(String sheet) { return sheet.contains(SHEET); }

    /** The one of the system, the light ones and the dark ones, each with its colours. */
    static void fill(Menu menu) {
        I18nService i18n = I18nService.getInstance();
        ThemePreference chosen = AppSettings.getInstance().getThemePreference();
        ToggleGroup group = new ToggleGroup();
        List<MenuItem> items = new ArrayList<>();
        ThemePreference before = null;
        for (ThemePreference theme : ThemePreference.values()) {
            if (before != null && (before == ThemePreference.SYSTEM || before.isDark() != theme.isDark())) items.add(new SeparatorMenuItem());
            String name = theme.name().toLowerCase(Locale.ROOT);
            RadioMenuItem item = new RadioMenuItem(i18n.text("app.theme." + name));
            item.setId("theme_" + name);
            item.setToggleGroup(group);
            item.setSelected(theme == chosen);
            item.setGraphic(sample(theme));
            item.setOnAction(event -> choose(theme));
            items.add(item);
            before = theme;
        }
        menu.getItems().setAll(items);
    }

    /** The accent on the page, as an image: the menu bar of macOS shows no other thing. */
    private static ImageView sample(ThemePreference theme) {
        if (theme == ThemePreference.SYSTEM) return null;
        Color page = Color.web(theme.background());
        Color accent = Color.web(theme.accent());
        WritableImage image = new WritableImage(SAMPLE, SAMPLE);
        double centre = (SAMPLE - 1) / 2.0;
        for (int y = 0; y < SAMPLE; y++) {
            for (int x = 0; x < SAMPLE; x++) {
                double distance = Math.hypot(x - centre, y - centre);
                Color inside = Color.GRAY.interpolate(page, within(6.5, distance)).interpolate(accent, within(3.5, distance));
                image.getPixelWriter().setColor(x, y, Color.color(inside.getRed(), inside.getGreen(), inside.getBlue(), within(7.5, distance)));
            }
        }
        return new ImageView(image);
    }

    private static double within(double radius, double distance) { return Math.max(0, Math.min(1, radius - distance + 0.5)); }
}
