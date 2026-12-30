package com.cryptocarver.ui;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.control.Accordion;
import javafx.scene.control.TabPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Pane;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Shows one operation of a module at a time, as a page. The navigation tree already lists the
 * operations and the breadcrumb already names the open one, so the folded headers of the others
 * only pushed the form down. The module keeps its {@link Accordion}: navigation, saved
 * configurations and translations still find every pane in it.
 */
final class OperationPages {
    /** Another page, or another tab of it, is on screen. */
    static final EventType<Event> SHOWN = new EventType<>(Event.ANY, "CC_PAGE_SHOWN");
    static final String STYLE_CLASS = "operation-pages";
    static final String TABS_STYLE_CLASS = "operation-tabs";

    private OperationPages() { }

    /** Pages for a module whose first pane is what opening it without a task shows. */
    static void install(Node moduleRoot) {
        Accordion module = AccordionDefaults.find(moduleRoot);
        if (module != null && !module.getPanes().isEmpty()) install(module, module.getPanes().get(0));
    }

    /** Turns the module into pages and opens {@code first} until navigation chooses another one. */
    static void install(Accordion module, TitledPane first) {
        if (module == null || isInstalled(module)) return;
        module.getStyleClass().add(STYLE_CLASS);
        for (TitledPane page : module.getPanes()) {
            page.setAnimated(false);
            page.setFocusTraversable(false);
            MainAction.visit(page.getContent(), node -> {
                if (node instanceof TabPane tabs) tabs.getSelectionModel().selectedItemProperty()
                        .addListener(tab -> module.fireEvent(new Event(SHOWN)));
            });
        }
        module.expandedPaneProperty().addListener((observable, previous, open) -> {
            show(module, open == null ? previous : open);
            if (open == null) Platform.runLater(() -> {
                if (module.getExpandedPane() == null) module.setExpandedPane(previous);
            });
        });
        if (module.getExpandedPane() == null && first != null) module.setExpandedPane(first);
        show(module, module.getExpandedPane());
    }

    /** A module without pages can have tabs too: changing them also changes what is on screen. */
    static void announceTabs(Node module) {
        Accordion pages = AccordionDefaults.find(module);
        if (pages != null && isInstalled(pages)) return;
        MainAction.visit(module, node -> {
            if (node instanceof TabPane tabs) tabs.getSelectionModel().selectedItemProperty()
                    .addListener(tab -> tabs.fireEvent(new Event(SHOWN)));
        });
    }

    /** Pages for a screen that one entry of the tree opens as a whole: every task gets a tab. */
    static void installWithTabs(Node screen) {
        Accordion module = AccordionDefaults.find(screen);
        if (module == null || isInstalled(module)) return;
        // Which task opens first stays with the screen: help and navigation listen for it.
        install(module, null);
        addTabs(module, module.getPanes());
    }

    /**
     * Shows tabs above the module while one of {@code tasks} is open. Meant for the tasks the tree
     * does not list one by one: without the folded headers nothing else would lead to them.
     */
    static void addTabs(Accordion module, List<TitledPane> tasks) { addTabs(module, tasks, module::setExpandedPane); }

    /** @param press what a tab does; when the tree has an entry for its task, going there also changes the name on top */
    static void addTabs(Accordion module, List<TitledPane> tasks, Consumer<TitledPane> press) {
        if (tasks.size() < 2 || !(module.getParent() instanceof Pane parent)) return;
        FlowPane tabs = new FlowPane();
        tabs.getStyleClass().add(TABS_STYLE_CLASS);
        ToggleGroup group = new ToggleGroup();
        Map<TitledPane, ToggleButton> buttons = new LinkedHashMap<>();
        for (TitledPane task : tasks) {
            ToggleButton tab = new ToggleButton(plainTitle(task));
            tab.getStyleClass().add("operation-tab");
            tab.setMnemonicParsing(false);
            tab.setToggleGroup(group);
            tab.setOnAction(event -> {
                press.accept(task);
                // Pressing the open tab again must not leave the row without a selected one.
                tab.setSelected(true);
            });
            task.textProperty().addListener((observable, before, after) -> tab.setText(plainTitle(task)));
            buttons.put(task, tab);
            tabs.getChildren().add(tab);
        }
        parent.getChildren().add(parent.getChildren().indexOf(module), tabs);
        ChangeListener<TitledPane> follow = (observable, previous, open) -> {
            // Changing pages closes the old one first; the row must not blink in between.
            if (open == null && previous != null) return;
            ToggleButton tab = buttons.get(open);
            if (tab != null) tab.setSelected(true);
            tabs.setVisible(tab != null);
            tabs.setManaged(tab != null);
        };
        module.expandedPaneProperty().addListener(follow);
        follow.changed(module.expandedPaneProperty(), null, module.getExpandedPane());
    }

    /** The title without the pictogram that opens it. */
    private static String plainTitle(TitledPane task) {
        String title = task.getText() == null ? "" : task.getText();
        return title.replaceFirst("^[^\\p{L}\\p{N}]+", "").trim();
    }

    static boolean isPage(Node pane) {
        return pane instanceof TitledPane && pane.getParent() instanceof Accordion module && isInstalled(module);
    }

    private static boolean isInstalled(Accordion module) {
        return module.getStyleClass().contains(STYLE_CLASS);
    }

    private static void show(Accordion module, TitledPane open) {
        for (TitledPane page : module.getPanes()) page.setVisible(page == open);
        module.fireEvent(new Event(SHOWN));
    }
}
