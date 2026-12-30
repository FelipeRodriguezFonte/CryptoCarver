package com.cryptocarver.ui;

import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Dims the entries that would do nothing, worked out each time their menu opens. With the menu closed
 * they are all enabled: a dimmed entry also disables its shortcut, and a shortcut always answers, if
 * only to say what is missing.
 */
final class MenuAvailability {
    private final Map<MenuItem, BooleanSupplier> conditions = new LinkedHashMap<>();

    MenuAvailability when(MenuItem item, BooleanSupplier possible) {
        if (item != null) conditions.put(item, possible);
        return this;
    }

    void follow(Menu... menus) {
        for (Menu menu : menus) {
            if (menu == null) continue;
            // A submenu tells its parent when it opens and closes, and that is not the parent opening.
            menu.addEventHandler(Menu.ON_SHOWING, event -> { if (event.getTarget() == menu) refresh(menu, false); });
            menu.addEventHandler(Menu.ON_HIDDEN, event -> { if (event.getTarget() == menu) refresh(menu, true); });
        }
    }

    private void refresh(Menu menu, boolean closed) {
        for (MenuItem item : menu.getItems()) {
            BooleanSupplier possible = conditions.get(item);
            if (possible != null) item.setDisable(!closed && !possible.getAsBoolean());
        }
    }
}
