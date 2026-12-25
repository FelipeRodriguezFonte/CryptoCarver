package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.ThemePreference;
import com.cryptocarver.service.I18nService;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ThemesUITest {
    @TempDir Path folder;
    private AppSettings before;
    private Path file;

    @BeforeAll static void startFx() {
        try { javafx.application.Platform.startup(() -> javafx.application.Platform.setImplicitExit(false)); }
        catch (IllegalStateException alreadyStarted) { javafx.application.Platform.setImplicitExit(false); }
    }

    @BeforeEach void ownSettings() {
        before = AppSettings.getInstance();
        file = folder.resolve("settings.json");
        AppSettings.setInstanceForTesting(new AppSettings(file));
    }

    @AfterEach void restore() { AppSettings.setInstanceForTesting(before); }

    /** The menu shows two colours of each theme without reading its style sheet: they have to be the same. */
    @Test void theSamplesOfTheMenuAreTheColoursOfTheTheme() throws Exception {
        for (ThemePreference theme : ThemePreference.values()) {
            if (theme == ThemePreference.SYSTEM) continue;
            String own = css(theme.stylesheets().get(theme.stylesheets().size() - 1));
            assertEquals(theme.background(), token(own, "-cc-bg-app"), theme.name());
            assertEquals(theme.accent(), token(own, "-cc-accent"), theme.name());
            for (String line : own.lines().map(String::strip).filter(text -> text.startsWith("-")).toList()) {
                assertTrue(line.startsWith("-cc-") || line.startsWith("-fx-base") || line.startsWith("-fx-control-inner-background")
                        || line.startsWith("-fx-selection-bar-non-focused"), theme + " does more than give colours: " + line);
            }
        }
    }

    @Test void theMenuOffersEveryThemeByNameAndRemembersTheChosenOne() throws Exception {
        for (LanguagePreference language : List.of(LanguagePreference.EN, LanguagePreference.ES)) {
            LanguagePreference previous = I18nService.getInstance().getPreference();
            fx(() -> {
                I18nService.getInstance().setPreference(language);
                try {
                    Menu menu = new Menu();
                    Themes.fill(menu);
                    List<MenuItem> themes = menu.getItems().stream().filter(item -> !(item instanceof SeparatorMenuItem)).toList();
                    assertEquals(ThemePreference.values().length, themes.size());
                    assertEquals(themes.size(), themes.stream().map(MenuItem::getText).distinct().count());
                    assertTrue(themes.stream().noneMatch(item -> item.getText().contains("app.theme")));
                    // The menu bar of macOS draws no other kind of node.
                    assertTrue(themes.stream().skip(1).allMatch(item -> item.getGraphic() instanceof ImageView));
                    return null;
                } finally { I18nService.getInstance().setPreference(previous); }
            });
        }
        fx(() -> {
            Menu menu = new Menu();
            Themes.fill(menu);
            menu.getItems().stream().filter(item -> "theme_midnight".equals(item.getId())).findFirst().orElseThrow().fire();
            assertEquals(ThemePreference.MIDNIGHT, new AppSettings(file).getThemePreference());
            Menu again = new Menu();
            Themes.fill(again);
            assertEquals(List.of("theme_midnight"), again.getItems().stream()
                    .filter(item -> item instanceof RadioMenuItem radio && radio.isSelected()).map(MenuItem::getId).toList());
            return null;
        });
    }

    @Test void aThemeTakesThePlaceOfTheOneBefore() throws Exception {
        fx(() -> {
            ObservableList<String> sheets = FXCollections.observableArrayList("app.css");
            Themes.replace(sheets, List.of("/css/theme-dark.css"));
            assertEquals(List.of("app.css"), sheets, "A window without a theme is not given one");
            sheets.setAll("app.css", "/css/theme-dark.css", "/css/theme-violet.css", "presentation.css");
            Themes.replace(sheets, List.of("/css/theme-light.css", "/css/theme-paper.css"));
            assertEquals(List.of("app.css", "/css/theme-light.css", "/css/theme-paper.css", "presentation.css"), sheets);
            Themes.replace(sheets, List.of("/css/theme-light.css"));
            assertEquals(List.of("app.css", "/css/theme-light.css", "presentation.css"), sheets);
            return null;
        });
    }

    @Test void everyOpenWindowChanges() throws Exception {
        fx(() -> {
            Stage[] windows = {new Stage(), new Stage()};
            try {
                for (Stage window : windows) {
                    Scene scene = new Scene(new StackPane(new Label("text")), 100, 60);
                    scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
                    scene.getStylesheets().addAll(Themes.current());
                    window.setScene(scene);
                    window.show();
                }
                Themes.choose(ThemePreference.TERMINAL);
                for (Stage window : windows) {
                    assertEquals(Themes.current(), window.getScene().getStylesheets().subList(1, 3));
                    assertEquals(3, window.getScene().getStylesheets().size());
                }
            } finally { for (Stage window : windows) window.close(); }
            return null;
        });
    }

    private static String css(String sheet) throws Exception {
        try (InputStream source = ThemesUITest.class.getResourceAsStream(sheet)) {
            assertNotNull(source, sheet);
            return new String(source.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String token(String css, String name) {
        Matcher found = Pattern.compile(Pattern.quote(name) + ": (#[0-9a-f]{6});").matcher(css);
        assertTrue(found.find(), name);
        return found.group(1);
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        javafx.application.Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }
}
