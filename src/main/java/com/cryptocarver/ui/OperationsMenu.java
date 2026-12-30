package com.cryptocarver.ui;

import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationMenu;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.I18nService;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Every operation in the menu bar, by section and with the names of the side menu, which can be hidden. */
final class OperationsMenu {
    private static final String LISTED = "operationsMenu.listed";

    private OperationsMenu() { }

    /** Adds the sections after what {@code menu} already has; called again, it puts them in the current language. */
    static void fill(Menu menu, Consumer<String> open) {
        if (menu == null) return;
        menu.getItems().removeIf(item -> item.getProperties().containsKey(LISTED));
        List<MenuItem> added = new ArrayList<>();
        added.add(new SeparatorMenuItem());
        for (NavigationRail.Section section : NavigationRail.Section.values()) {
            List<OperationMenu.Group> groups = OperationMenu.of(section.textKey());
            if (!groups.isEmpty()) added.add(section(section, groups, open));
        }
        added.forEach(item -> item.getProperties().put(LISTED, Boolean.TRUE));
        menu.getItems().addAll(added);
    }

    private static MenuItem section(NavigationRail.Section section, List<OperationMenu.Group> groups, Consumer<String> open) {
        // A section that is a single page is that page.
        if (groups.size() == 1 && groups.get(0).operations().size() == 1) return operation(groups.get(0).operations().get(0), open);
        Menu menu = named(new Menu(), I18nService.getInstance().text(section.textKey()));
        for (OperationMenu.Group group : groups) {
            Menu place = menu;
            if (group.key() != null) {
                place = named(new Menu(), I18nService.getInstance().text(group.key()));
                menu.getItems().add(place);
            }
            for (OperationDescriptor operation : group.operations()) place.getItems().add(operation(operation, open));
        }
        return menu;
    }

    private static MenuItem operation(OperationDescriptor operation, Consumer<String> open) {
        MenuItem item = named(new MenuItem(), OperationTexts.title(operation));
        item.setOnAction(event -> open.accept(operation.getNavigationPath()));
        return item;
    }

    /** An underscore in a name is not a mnemonic. */
    private static <T extends MenuItem> T named(T item, String name) {
        item.setMnemonicParsing(false);
        item.setText(name);
        return item;
    }
}
