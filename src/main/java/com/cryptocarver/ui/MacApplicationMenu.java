package com.cryptocarver.ui;

import com.cryptocarver.service.I18nService;
import com.sun.glass.ui.Application;
import com.sun.glass.ui.Menu;
import com.sun.glass.ui.MenuItem;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.scene.control.MenuBar;
import javafx.stage.Stage;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The menu macOS gives to the application, beside the apple. JavaFX fills it in English, whatever the
 * language of the interface, and leaves out «About»; it offers no public way to change it. If the menu
 * is not the one known here nothing is touched, and the entries stay in the menus of the application.
 */
final class MacApplicationMenu {
    private static final int HIDE = 0, HIDE_OTHERS = 1, SHOW_ALL = 2, SEPARATOR = 3, QUIT = 4;
    private static final List<String> KNOWN = List.of("Hide ", "Hide Others", "Show All", "", "Quit ");

    private final MenuBar menuBar;
    private final List<MenuItem> items;
    private final MenuItem about;
    /** The service holds its listeners weakly; the entry of the menu keeps this object, and with it the listener. */
    private final Consumer<Locale> languageListener = locale -> localize();

    private MacApplicationMenu(MenuBar menuBar, Menu menu) {
        this.menuBar = menuBar;
        this.items = List.of(at(menu, HIDE), at(menu, HIDE_OTHERS), at(menu, SHOW_ALL), at(menu, QUIT));
        this.about = Application.GetApplication().createMenuItem("", new MenuItem.Callback() {
            @Override public void action() { entry("aboutMenuItem", javafx.scene.control.MenuItem::fire); }
            @Override public void validate() { }
        });
        menu.insert(about, 0);
        menu.insert(MenuItem.Separator, 1);
    }

    /** Waits for the menu, which exists only once the window that has the menu bar has been shown. */
    static void install(Stage stage, MenuBar menuBar) {
        InvalidationListener[] shown = new InvalidationListener[1];
        shown[0] = observable -> Platform.runLater(() -> {
            Menu menu = stage.isShowing() ? find() : null;
            if (menu == null || !isKnown(menu)) return;
            stage.showingProperty().removeListener(shown[0]);
            stage.focusedProperty().removeListener(shown[0]);
            MacApplicationMenu installed = new MacApplicationMenu(menuBar, menu);
            installed.localize();
            I18nService.getInstance().addLocaleChangeListener(installed.languageListener);
            // They are now where every application of macOS has them.
            for (String id : List.of("exitSeparator", "exitMenuItem", "aboutSeparator", "aboutMenuItem")) {
                installed.entry(id, item -> item.setVisible(false));
            }
        });
        stage.showingProperty().addListener(shown[0]);
        stage.focusedProperty().addListener(shown[0]);
    }

    private void localize() {
        I18nService i18n = I18nService.getInstance();
        about.setTitle(i18n.text("menu.about"));
        items.get(0).setTitle(i18n.text("menu.mac.hide"));
        items.get(1).setTitle(i18n.text("menu.mac.hideOthers"));
        items.get(2).setTitle(i18n.text("menu.mac.showAll"));
        items.get(3).setTitle(i18n.text("menu.mac.quit"));
    }

    private void entry(String id, Consumer<javafx.scene.control.MenuItem> action) {
        menuBar.getMenus().stream().flatMap(menu -> menu.getItems().stream())
                .filter(item -> id.equals(item.getId())).findFirst().ifPresent(action);
    }

    private static MenuItem at(Menu menu, int place) { return (MenuItem) menu.getItems().get(place); }

    private static Menu find() {
        try {
            Object application = Application.GetApplication();
            Method menu = application.getClass().getMethod("getAppleMenu");
            menu.setAccessible(true);
            return (Menu) menu.invoke(application);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    static boolean isKnown(Menu menu) {
        List<Object> found = menu.getItems();
        if (found.size() != KNOWN.size()) return false;
        for (int place = 0; place < KNOWN.size(); place++) {
            boolean separator = found.get(place) == MenuItem.Separator;
            if (separator != (place == SEPARATOR)) return false;
            if (!separator && !(found.get(place) instanceof MenuItem item && item.getTitle().startsWith(KNOWN.get(place)))) return false;
        }
        return true;
    }
}
