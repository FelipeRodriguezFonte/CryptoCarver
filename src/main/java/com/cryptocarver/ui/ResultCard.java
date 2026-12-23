package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.beans.DefaultProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Where a page shows what it returns: the value, its size, what can be done with it, a warning when
 * there is one, and how it came out.
 *
 * <p>The page owns the text area with the value, which is always written without blanks. Grouping it
 * draws another one on top; nothing reads that one. A page with several operations gives an area for
 * each: the card shows the last one written, and lets the reader go back to the others.</p>
 */
@DefaultProperty("output")
public final class ResultCard extends VBox {
    /** Another value of the same result, such as the tag of an authenticated encryption. */
    record Part(String nameKey, String value) { }

    private final Label title = new Label();
    private final HBox format = new HBox();
    private final CheckBox group = new CheckBox();
    private final StackPane value = new StackPane();
    private final FlowPane outputTabs = new FlowPane(4, 4);
    private final FlowPane extraActions = new FlowPane(6, 6);
    private final VBox parts = new VBox(8);
    private final Label verdict = new Label();
    private final Label facts = new Label();
    private final FlowPane actions = new FlowPane(6, 6);
    private final Label advice = new Label();
    private final VBox explanation = new VBox();
    private Runnable onGrouping;
    /** Every area of the page with the one that shows it grouped, the main one first. */
    private final Map<TextArea, GroupedHexArea> areas = new LinkedHashMap<>();
    private final Map<TextArea, ToggleButton> tabs = new LinkedHashMap<>();
    private final ObservableList<TextArea> others = FXCollections.observableArrayList();
    private TextArea main;
    /** The area on screen, and the one the last operation wrote. */
    private TextArea output;
    private TextArea latest;
    private boolean published = true;
    private boolean editableOutput;
    private String ownPrompt;
    private List<Part> shownParts = List.of();
    private int[] sizes;
    private String factKey;
    private boolean ownTitle;
    private Boolean valid;
    private final List<Runnable> ownTexts = new java.util.ArrayList<>();
    private SecurityAdvice shownAdvice;
    /** Held here because the service only keeps a weak reference. */
    private final Consumer<Locale> localeListener = locale -> {
        if (Platform.isFxApplicationThread()) localize();
        else Platform.runLater(this::localize);
    };

    public ResultCard() {
        getStyleClass().add("result-card");
        setMinWidth(0);
        title.getStyleClass().add("form-group-title");
        title.setMinWidth(Region.USE_PREF_SIZE);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        group.setMinWidth(Region.USE_PREF_SIZE);
        followGrouping(() -> { });
        group.setOnAction(event -> {
            AppSettings.getInstance().setGroupResultBytes(group.isSelected());
            onGrouping.run();
        });
        group.selectedProperty().addListener((observable, before, after) -> drawValue());
        HBox header = new HBox(10, title, gap, group, format);
        header.setAlignment(Pos.CENTER_LEFT);
        facts.getStyleClass().add("input-info");
        actions.getStyleClass().add("result-actions");
        extraActions.getStyleClass().add("result-actions");
        extraActions.getChildren().addListener((ListChangeListener<Node>) change ->
                show(extraActions, !extraActions.getChildren().isEmpty()));
        show(extraActions, false);
        show(outputTabs, false);
        others.addListener((ListChangeListener<TextArea>) change -> {
            while (change.next()) change.getAddedSubList().forEach(this::add);
        });
        advice.getStyleClass().add("result-advice");
        for (Label text : List.of(facts, advice)) {
            text.setWrapText(true);
            text.setMinHeight(Region.USE_PREF_SIZE);
        }
        verdict.setMinHeight(Region.USE_PREF_SIZE);
        verdict.setWrapText(true);
        getChildren().addAll(header, outputTabs, verdict, value, facts, parts, actions, extraActions, advice, explanation);
        I18nService.getInstance().addLocaleChangeListener(localeListener);
        localize();
        cleared();
    }

    /** The card of the page on screen, also when nothing has been drawn yet; null when it has none. */
    static ResultCard findShown(Node place) {
        return place == null || !place.isVisible() ? null : findInside(place);
    }

    private static ResultCard findInside(Node place) {
        if (place instanceof ResultCard card) return card;
        // The content of a page that is just being opened becomes visible a moment later.
        if (place instanceof TitledPane page) return page.getContent() == null ? null : findInside(page.getContent());
        List<? extends Node> inside = place instanceof Accordion pages
                ? pages.getExpandedPane() == null ? List.of() : List.of(pages.getExpandedPane())
                : place instanceof ScrollPane scroll ? scroll.getContent() == null ? List.of() : List.of(scroll.getContent())
                : place instanceof SplitPane split ? split.getItems()
                : place instanceof TabPane tabs ? selected(tabs)
                : place instanceof Parent parent ? parent.getChildrenUnmodifiable() : List.of();
        for (Node node : inside) {
            ResultCard found = findShown(node);
            if (found != null) return found;
        }
        return null;
    }

    private static List<Node> selected(TabPane tabs) {
        Tab open = tabs.getSelectionModel().getSelectedItem();
        return open == null || open.getContent() == null ? List.of() : List.of(open.getContent());
    }

    // ---- What the page puts in ---------------------------------------------------------------

    public String getTitle() { return title.getText(); }

    /** For a page that gives the result a name of its own. */
    public void setTitle(String text) {
        ownTitle = true;
        title.setText(text);
    }

    /** The area on screen: the main one until an operation writes another. */
    public TextArea getOutput() { return output; }

    public void setOutput(TextArea area) {
        main = area;
        output = area;
        latest = area;
        ownPrompt = area.getPromptText();
        add(area);
    }

    /** The results of the other operations of the page. With an accessible text, that is the name to go back to them. */
    public ObservableList<TextArea> getOthers() { return others; }

    private void add(TextArea area) {
        area.getStyleClass().add("result-value");
        area.setWrapText(true);
        area.setEditable(false);
        GroupedHexArea grouped = new GroupedHexArea(area);
        grouped.getStyleClass().add("result-value");
        areas.put(area, grouped);
        value.getChildren().addAll(area, grouped);
        if (area.getAccessibleText() != null) addTab(area);
        area.textProperty().addListener((observable, before, after) -> {
            // What was said of the previous value is not true of this one.
            cleared();
            showParts(List.of());
            if (!after.isBlank()) latest = area;
            else if (area == latest) latest = main;
            open(latest);
        });
        localize();
        drawValue();
    }

    private void addTab(TextArea area) {
        ToggleButton tab = new ToggleButton();
        tab.getStyleClass().add("result-tab");
        tab.setMinWidth(Region.USE_PREF_SIZE);
        Runnable name = () -> tab.setText(area.getAccessibleText().replaceAll(":\\s*$", ""));
        area.accessibleTextProperty().addListener((observable, before, after) -> name.run());
        name.run();
        tab.setOnAction(event -> open(area));
        tabs.put(area, tab);
        outputTabs.getChildren().add(tab);
    }

    private void open(TextArea area) {
        output = area;
        describe();
        drawValue();
    }

    /** Whether what is on screen is the result of the last operation, and not an earlier one the reader went back to. */
    boolean showsLatest() { return output == latest; }

    /** Buttons that only this page has, such as saving the value in a file. */
    public ObservableList<Node> getExtraActions() { return extraActions.getChildren(); }

    public boolean isPublished() { return published; }

    /** False in a page that only writes on screen: its result cannot be a step of the session. */
    public void setPublished(boolean reachesTheSession) { published = reachesTheSession; }

    public boolean isEditableOutput() { return editableOutput; }

    /** For a page that also reads the value from here, such as a token to create or to check. */
    public void setEditableOutput(boolean editable) {
        editableOutput = editable;
        if (main == null) return;
        main.setEditable(editable);
        if (editable) main.setPromptText(ownPrompt);
    }

    /** What chooses how the value is written, for a page with a format of its own. */
    public ObservableList<Node> getFormat() { return format.getChildren(); }

    public ObservableList<Node> getActions() { return actions.getChildren(); }

    /** The usual actions, for a page that has none of its own. Without {@code useAsInput} that one is missing. */
    void connectTo(Supplier<StatusReporter> shell, Runnable useAsInput) {
        if (!actions.getChildren().isEmpty()) return;
        addAction("copy", "secondary-button", () -> shell.get().copyCurrentResult());
        addAction("shelf", "quiet-button", () -> shell.get().addCurrentResultToShelf());
        addAction("expand", "quiet-button", () -> shell.get().expandCurrentResult());
        if (published) addAction("saveStep", "quiet-button", () -> shell.get().saveCurrentResultAsSessionStep());
        if (useAsInput != null) addAction("chain", "quiet-button", useAsInput);
    }

    private void addAction(String name, String style, Runnable task) {
        Button button = new Button();
        button.setId(name + "ResultAction");
        button.getStyleClass().add(style);
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setOnAction(event -> task.run());
        Runnable texts = () -> {
            button.setText(text("resultPanel.action." + name));
            button.setAccessibleText(text("resultPanel.action." + name + ".accessibleText"));
        };
        ownTexts.add(texts);
        texts.run();
        actions.getChildren().add(button);
    }

    // ---- What the shell lends to the page on screen ------------------------------------------

    FlowPane actionRow() { return actions; }

    HBox formatSlot() { return format; }

    VBox explanationSlot() { return explanation; }

    /** The choice is one for every page; what else shows bytes is told when it changes here. */
    void followGrouping(Runnable changed) {
        onGrouping = changed;
        group.setSelected(AppSettings.getInstance().isGroupResultBytes());
    }

    // ---- The result --------------------------------------------------------------------------

    void showParts(List<Part> values) {
        shownParts = values;
        parts.getChildren().setAll(values.stream().map(this::row).toList());
        show(parts, !values.isEmpty());
    }

    void published(int inputBytes, int outputBytes, SecurityAdvice found) {
        sizes = new int[] {inputBytes, outputBytes};
        shownAdvice = found;
        describe();
    }

    /** A check returns yes or no: the value of an earlier operation goes, the report of a page that writes one stays. */
    void checked(int inputBytes, boolean passed) {
        if (!showsReport()) output.clear();
        sizes = new int[] {inputBytes, 0};
        valid = passed;
        describe();
        drawValue();
    }

    /** One more thing to know about the value, until the next one. */
    void addFact(String key) {
        factKey = key;
        describe();
    }

    void cleared() {
        sizes = null;
        valid = null;
        factKey = null;
        shownAdvice = null;
        describe();
    }

    /** Whether the page writes a report here, with the value somewhere inside, instead of the value alone. */
    boolean showsReport() { return output != null && output.getStyleClass().contains("result-report"); }

    boolean hasResult() { return sizes != null; }

    /** Whether the text on screen comes from an operation that also returned its value by itself. */
    boolean returnedValue() { return hasResult() && valid == null && sizes[1] > 0 && showsLatest(); }

    private void describe() {
        // A page that only explains what it was given returns no bytes to count.
        String size = sizes == null || !showsLatest() || valid == null && sizes[1] == 0 ? ""
                : valid == null ? sizes[0] == 0 ? text("resultCard.outputSize", sizes[1]) : text("resultCard.size", sizes[0], sizes[1])
                : text("resultCard.checkedSize", sizes[0]);
        verdict.setText(valid == null ? "" : text(valid ? "resultCard.valid" : "resultCard.invalid"));
        verdict.getStyleClass().setAll("label", "result-verdict", Boolean.FALSE.equals(valid) ? "failed" : "passed");
        show(verdict, valid != null);
        show(value, valid == null || output != null && !output.getText().isEmpty());
        String fact = factKey == null ? "" : text(factKey);
        facts.setText(size + (size.isEmpty() || fact.isEmpty() ? "" : " · ") + fact);
        show(facts, !facts.getText().isEmpty());
        advice.setText(shownAdvice == null ? "" : shownAdvice.text());
        show(advice, shownAdvice != null);
    }

    private void drawValue() {
        if (output == null) return;
        boolean possible = GroupedHexArea.canGroup(output.getText());
        show(group, possible);
        boolean on = possible && group.isSelected();
        areas.forEach((area, grouped) -> {
            if (on && area == output) grouped.refresh();
            show(grouped, on && area == output);
            show(area, area == output);
        });
        output.setFocusTraversable(!on);
        tabs.forEach((area, tab) -> {
            show(tab, !area.getText().isBlank());
            tab.setSelected(area == output);
        });
        show(outputTabs, tabs.keySet().stream().filter(area -> !area.getText().isBlank()).count() > 1);
    }

    private Node row(Part part) {
        Label name = new Label(text(part.nameKey()));
        name.getStyleClass().add("cipher-field-label");
        Label shown = new Label(part.value());
        shown.getStyleClass().addAll("monospace-field", "result-part");
        shown.setWrapText(true);
        shown.setMinHeight(Region.USE_PREF_SIZE);
        shown.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(shown, Priority.ALWAYS);
        Button copy = new Button(text("resultPanel.action.copy"));
        copy.getStyleClass().addAll("quiet-button", "compact-button");
        copy.setMinWidth(Region.USE_PREF_SIZE);
        copy.setAccessibleText(text("resultPanel.action.copy") + ": " + name.getText());
        copy.setOnAction(event -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(part.value());
            Clipboard.getSystemClipboard().setContent(content);
        });
        HBox line = new HBox(8, shown, copy);
        line.setAlignment(Pos.TOP_LEFT);
        return new VBox(2, name, line);
    }

    private void localize() {
        group.setText(text("resultCard.group"));
        group.setTooltip(new Tooltip(text("resultCard.group.help")));
        group.setAccessibleHelp(text("resultCard.group.help"));
        if (!ownTitle) title.setText(text("module.common.outputResult"));
        ownTexts.forEach(Runnable::run);
        areas.keySet().stream().filter(area -> !area.isEditable()).forEach(area -> area.setPromptText(text("resultCard.empty")));
        showParts(shownParts);
        describe();
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static String text(String key, Object... arguments) {
        return arguments.length == 0 ? I18nService.getInstance().text(key) : I18nService.getInstance().text(key, arguments);
    }
}
