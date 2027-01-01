package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.beans.DefaultProperty;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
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
 *
 * <p>When what the page writes is a report, with headings and names, the card reads it and draws it as that,
 * with the value the operation returns on top. The text goes on being there for whoever prefers it.</p>
 */
@DefaultProperty("output")
public final class ResultCard extends VBox {
    /** Another value of the same result, such as the tag of an authenticated encryption. */
    record Part(String nameKey, String value) { }

    /** On an area, the text of the user that it holds: a message that was decrypted is not a report, however much it looks like one. */
    private static final Object DATA = new Object();
    /** Those that fit in the area as the page declares it. */
    private static final int USUAL_LINES = 8;
    /** The title, the size and the buttons of the card. */
    private static final double AROUND_THE_VALUE = 150;
    private static final PseudoClass EARLIER = PseudoClass.getPseudoClass("earlier");
    /** Small enough for its lines to stay whole, as in the fields. */
    private static final PseudoClass PEM = PseudoClass.getPseudoClass("pem");

    private final Label title = new Label();
    private final HBox format = new HBox();
    private final CheckBox group = new CheckBox();
    private final StackPane value = new StackPane();
    private final FlowPane outputTabs = new FlowPane(4, 4);
    private final FlowPane extraActions = new FlowPane(6, 6);
    private final VBox parts = new VBox(8);
    private final Label earlier = new Label();
    private final Label verdict = new Label();
    private final Label facts = new Label();
    private final FlowPane actions = new FlowPane(6, 6);
    private final Label advice = new Label();
    private final VBox explanation = new VBox();
    private final CheckBox asText = new CheckBox();
    private final Label mainName = new Label();
    private final Label mainValue = new Label();
    /** For a value that would push everything else off the page. */
    private final ToggleButton mainWhole = ReportView.wholeButton();
    private final HBox mainLine = new HBox(8, mainName, mainWhole);
    private final VBox mainRow = new VBox(2, mainLine, mainValue);
    private final ReportView report = new ReportView();
    /** The report as text in the language of the interface, over the area that holds it as the operation wrote it; made when it is asked for. */
    private TextArea written;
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
    private boolean filling;
    /** The height in which the whole card can be read at once. */
    private double room;
    private String ownPrompt;
    private List<Part> shownParts = List.of();
    private int[] sizes;
    private Supplier<String> ownFact;
    private boolean ownTitle;
    private Boolean valid;
    /** Whether what is here came after the last thing the page was asked to do. */
    private boolean answered;
    /** Whether the operation asked for last gave an error. */
    private boolean afterError;
    /** The tab the result came from once another one was opened, and the one that is open. */
    private Tab origin;
    private Tab openTab;
    /** The ways of writing what the operation returned, and the one the report uses. */
    private List<String> wanted = List.of();
    private String returned;
    private boolean returnsReport;
    private List<ReportText.Block> blocks = List.of();
    private boolean drawn;
    /** What the report itself concludes; it is said above and not again below. */
    private ReportText.Block outcome;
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
        // A long name takes two lines before it pushes out what is beside it.
        title.setMinWidth(0);
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        title.textProperty().addListener((observable, before, after) -> nameAreas());
        group.setMinWidth(Region.USE_PREF_SIZE);
        followGrouping(() -> { });
        group.setOnAction(event -> {
            AppSettings.getInstance().setGroupResultBytes(group.isSelected());
            onGrouping.run();
        });
        group.selectedProperty().addListener((observable, before, after) -> drawValue());
        group.getStyleClass().add("result-grouping");
        asText.getStyleClass().add("result-as-text");
        asText.setMinWidth(Region.USE_PREF_SIZE);
        asText.selectedProperty().addListener((observable, before, after) -> drawValue());
        HBox header = new HBox(10, title, gap, asText, group, format);
        header.setAlignment(Pos.CENTER_LEFT);
        facts.getStyleClass().add("input-info");
        actions.getStyleClass().add("result-actions");
        extraActions.getStyleClass().add("result-actions");
        extraActions.getChildren().addListener((ListChangeListener<Node>) change ->
                drawActions());
        show(outputTabs, false);
        others.addListener((ListChangeListener<TextArea>) change -> {
            while (change.next()) change.getAddedSubList().forEach(this::add);
        });
        advice.getStyleClass().add("result-advice");
        earlier.getStyleClass().add("result-earlier");
        show(earlier, false);
        for (Label text : List.of(facts, advice, earlier)) {
            text.setWrapText(true);
            text.setMinHeight(Region.USE_PREF_SIZE);
        }
        verdict.setMinHeight(Region.USE_PREF_SIZE);
        verdict.setWrapText(true);
        mainName.getStyleClass().add("report-name");
        mainValue.getStyleClass().addAll("monospace-field", "result-main");
        mainValue.setWrapText(true);
        mainValue.setMinHeight(Region.USE_PREF_SIZE);
        mainValue.setMaxWidth(Double.MAX_VALUE);
        mainName.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(mainName, Priority.ALWAYS);
        mainLine.setAlignment(Pos.CENTER_RIGHT);
        mainLine.managedProperty().bind(mainName.visibleProperty().or(mainWhole.visibleProperty()));
        mainWhole.setOnAction(event -> drawMain());
        show(mainWhole, false);
        VBox.setVgrow(value, Priority.ALWAYS);
        getChildren().addAll(header, earlier, outputTabs, verdict, mainRow, value, facts, parts, actions, extraActions, advice, report, explanation);
        I18nService.getInstance().addLocaleChangeListener(localeListener);
        localize();
        cleared();
    }

    /** The card of the page on screen, also when nothing has been drawn yet; null when it has none. */
    static ResultCard findShown(Node place) {
        return (ResultCard) ShownNodes.first(place, node -> node instanceof ResultCard);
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

    /** Every area of the card, also those that are not on screen. */
    java.util.Set<TextArea> areas() { return java.util.Collections.unmodifiableSet(areas.keySet()); }

    /** The results of the other operations of the page. With an accessible text, that is the name to go back to them. */
    public ObservableList<TextArea> getOthers() { return others; }

    private void add(TextArea area) {
        area.getStyleClass().add("result-value");
        area.setWrapText(true);
        area.setEditable(false);
        GroupedHexArea grouped = new GroupedHexArea(area);
        grouped.getStyleClass().add("result-value");
        // The size of the text goes by these, and it is the same value with blanks.
        if (area.getStyleClass().contains("result-report")) grouped.getStyleClass().add("result-report");
        areas.put(area, grouped);
        value.getChildren().addAll(area, grouped);
        if (written != null) written.toFront();
        if (area.getAccessibleText() != null) addTab(area);
        nameAreas();
        area.textProperty().addListener((observable, before, after) -> {
            // What was said of the previous value is not true of this one.
            cleared();
            answered = true;
            mainWhole.setSelected(false);
            showParts(List.of());
            if (!after.isBlank()) latest = area;
            else if (area == latest) latest = main;
            open(latest);
        });
        localize();
        drawValue();
    }

    /** What a screen reader says of each: its own name, or that of the card. */
    private void nameAreas() {
        areas.forEach((area, grouped) -> {
            if (!tabs.containsKey(area)) area.setAccessibleText(title.getText());
            grouped.setAccessibleText(area.getAccessibleText());
        });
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

    public boolean isFilling() { return filling; }

    /** For a page with a form longer than the usual result: next to it, the value takes the height there is. */
    public void setFilling(boolean fills) {
        filling = fills;
        showValue();
    }

    /** What is in sight at once: neither the card that fills its columns nor a long value takes more. */
    void allowHeight(double height) {
        if (Math.abs(room - height) < 1) return;
        room = height;
        requestLayout();
        Platform.runLater(this::showValue);
    }

    /** Only the value can take more: a card with just a yes or a no stays as it is. */
    @Override
    protected double computeMaxHeight(double width) {
        if (!filling) return super.computeMaxHeight(width);
        double needed = prefHeight(width < 0 && getWidth() > 0 ? getWidth() : width);
        return value.isManaged() ? Math.max(needed, room) : needed;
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
        showValue();
    }

    List<Part> parts() { return shownParts; }

    void published(int inputBytes, int outputBytes, SecurityAdvice found) {
        sizes = new int[] {inputBytes, outputBytes};
        shownAdvice = found;
        answered = true;
        origin = null;
        markEarlier(false);
        describe();
    }

    /** The bytes the operation returned, to find them in the report and put them above it. */
    void highlight(byte[] bytes) {
        if (!showsReport()) return;
        if (bytes == null || bytes.length == 0) {
            wanted = List.of();
            drawValue();
            return;
        }
        String asWritten = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        // A page that returns its own report has no size to tell and no value apart from what the report points at.
        returnsReport = compact(asWritten).equals(compact(output.getText()));
        wanted = returnsReport ? List.of() : List.of(compact(asWritten), com.cryptocarver.util.DataConverter.bytesToHex(bytes),
                java.util.Base64.getEncoder().encodeToString(bytes));
        describe();
        drawValue();
    }

    /** The value above the report; null when there is none apart. */
    String mainValue() { return mainRow.isVisible() ? returned : null; }

    private static String compact(String text) { return text.replaceAll("\\s", ""); }

    /** Writes what the user had encrypted: it is shown, copied and saved letter by letter. */
    static void showData(TextArea area, String text) {
        area.getProperties().put(DATA, text);
        area.setText(text);
    }

    private boolean holdsData() { return output != null && output.getText().equals(output.getProperties().get(DATA)); }

    /** The report of the page goes in the language of the interface, and without its drawings; any other text, as it is. */
    String readable(String text) {
        return showsReport() && !holdsData() && compact(text).equals(compact(output.getText())) ? ReportText.readable(text) : text;
    }

    /** What is selected of an area, in it or in what stands over it. */
    String selectedIn(TextArea area) {
        return area == output && written != null && written.isVisible() ? written.getSelectedText() : area.getSelectedText();
    }

    /** A check returns yes or no: the value of an earlier operation goes, the report of a page that writes one stays. */
    void checked(int inputBytes, boolean passed) {
        if (!showsReport()) output.clear();
        sizes = new int[] {inputBytes, 0};
        valid = passed;
        answered = true;
        origin = null;
        markEarlier(false);
        describe();
        drawValue();
    }

    /** For a page that checks something and writes a report of its own: says yes or no above it. */
    static void verdict(TextArea report, int inputBytes, boolean passed) {
        for (Node up = report; up != null; up = up.getParent()) {
            if (up instanceof ResultCard card) card.checked(inputBytes, passed);
        }
    }

    /** One more thing to know about the value, until the next one. */
    void addFact(String key) { addFact(() -> text(key)); }

    void addFact(Supplier<String> fact) {
        ownFact = fact;
        describe();
    }

    void cleared() {
        sizes = null;
        wanted = List.of();
        returnsReport = false;
        valid = null;
        ownFact = null;
        shownAdvice = null;
        origin = null;
        markEarlier(false);
        describe();
    }

    /** From here on, a result that stays is that of an earlier operation. */
    void asked() { answered = false; }

    /** The operation gave an error: a value that is still here is not its own, and says so. */
    void failed() { markEarlier(!answered && !editableOutput && output != null && !output.getText().isBlank()); }

    /** With no error on screen there is nothing to take the value for. */
    void errorLeft() { markEarlier(false); }

    /** The page went on to another of the tabs that share this card: what is here is told by the tab it came from. */
    void tabOpened(Tab before, Tab now) {
        if (origin == null && output != null && !output.getText().isBlank()) origin = before;
        openTab = now;
        sayEarlier();
    }

    private void markEarlier(boolean before) {
        afterError = before;
        sayEarlier();
    }

    private void sayEarlier() {
        boolean fromAnother = origin != null && origin != openTab;
        earlier.textProperty().unbind();
        if (fromAnother && !afterError) {
            Tab source = origin;
            earlier.textProperty().bind(Bindings.createStringBinding(() -> text("resultCard.fromTab", source.getText()), source.textProperty()));
        } else {
            earlier.setText(text("resultCard.earlier"));
        }
        show(earlier, afterError || fromAnother);
        pseudoClassStateChanged(EARLIER, afterError);
    }

    /** Whether the page writes a report here, with the value somewhere inside, instead of the value alone. */
    boolean showsReport() { return output != null && output.getStyleClass().contains("result-report"); }

    boolean hasResult() { return sizes != null; }

    /** Whether the text on screen comes from an operation that also returned its value by itself. */
    boolean returnedValue() { return hasResult() && valid == null && sizes[1] > 0 && showsLatest(); }

    private void describe() {
        // A page that only explains what it was given returns no bytes to count.
        String size = sizes == null || returnsReport || !showsLatest() || valid == null && sizes[1] == 0 ? ""
                : valid == null ? sizes[0] == 0 ? text("resultCard.outputSize", sizes[1]) : text("resultCard.size", sizes[0], sizes[1])
                : text("resultCard.checkedSize", sizes[0]);
        showVerdict();
        drawActions();
        showValue();
        String fact = ownFact == null ? "" : ownFact.get();
        facts.setText(size + (size.isEmpty() || fact.isEmpty() ? "" : " · ") + fact);
        show(facts, !facts.getText().isEmpty());
        advice.setText(shownAdvice == null ? "" : shownAdvice.text());
        show(advice, shownAdvice != null);
    }

    /** Yes or no, from the page that checked something or from the report when it comes to one conclusion. */
    private void showVerdict() {
        boolean passed = valid != null ? valid : outcome != null && ReportText.passed(outcome);
        verdict.setText(valid != null ? text((showsReport() ? "resultCard.report." : "resultCard.") + (valid ? "valid" : "invalid"))
                : outcome == null ? "" : (passed ? "✓ " : "✗ ") + ReportText.said(outcome));
        verdict.getStyleClass().setAll("label", "result-verdict", passed ? "passed" : "failed");
        show(verdict, valid != null || outcome != null);
    }

    /** Whether this value is on screen in groups. */
    boolean isGrouped(String value) {
        return group.isVisible() && group.isSelected() && GroupedHexArea.canGroup(value)
                && (value.equals(returned) || output != null && value.equals(output.getText()));
    }

    /** The value, or the part of it that is selected, as the user wants it copied: joined, or with the spaces that are on screen. */
    String toCopy(String value) {
        if (!AppSettings.getInstance().isCopyResultAsShown()) return value;
        GroupedHexArea drawnValue = areas.get(output);
        if (drawnValue != null && drawnValue.isVisible() && value.equals(drawnValue.selectedValue())) return drawnValue.getSelectedText().strip();
        return isGrouped(value) ? GroupedHexArea.group(value) : value;
    }

    private void drawValue() {
        if (output == null) return;
        drawReport();
        boolean possible = !drawn ? GroupedHexArea.canGroup(output.getText()) : GroupedHexArea.canGroup(returned);
        show(group, possible);
        drawMain();
        boolean on = !drawn && possible && group.isSelected();
        areas.forEach((area, grouped) -> {
            if (on && area == output) grouped.refresh();
            show(grouped, on && area == output);
            show(area, area == output);
        });
        boolean read = !drawn && asText.isVisible() && asText.isSelected();
        showWritten(read);
        output.setFocusTraversable(!on && !drawn && !read);
        tabs.forEach((area, tab) -> {
            show(tab, !area.getText().isBlank());
            tab.setSelected(area == output);
        });
        show(outputTabs, tabs.keySet().stream().filter(area -> !area.getText().isBlank()).count() > 1);
        drawActions();
    }

    private void drawMain() {
        if (returned == null) return;
        String beginning = ReportView.beginning(returned);
        show(mainWhole, !beginning.equals(returned));
        ReportView.nameWhole(mainWhole);
        String shown = mainWhole.isSelected() ? returned : beginning;
        mainValue.pseudoClassStateChanged(PEM, returned.startsWith("-----BEGIN "));
        if (!GroupedHexArea.canGroup(returned) || !group.isSelected()) mainValue.setText(shown);
        else mainValue.setText(shown.equals(returned) ? GroupedHexArea.group(returned)
                : GroupedHexArea.group(beginning.substring(0, beginning.length() - 1)) + "…");
    }

    private void showWritten(boolean asked) {
        if (written == null) {
            if (!asked) return;
            written = new TextArea();
            written.getStyleClass().addAll("result-value", "result-report");
            written.setWrapText(true);
            written.setEditable(false);
            value.getChildren().add(written);
        }
        show(written, asked);
        String text = asked ? ReportText.readable(output.getText()) : "";
        if (!text.equals(written.getText())) written.setText(text);
        if (!asked) return;
        written.setStyle(output.getStyle());
        written.setContextMenu(output.getContextMenu());
        written.setAccessibleText(output.getAccessibleText());
    }

    /** The report as names and values, with what the operation returned apart from the rest. */
    private void drawReport() {
        List<ReportText.Block> read = showsReport() && !output.isEditable() && !holdsData() ? ReportText.parse(output.getText()) : List.of();
        // The claims of a token are an object: the area keeps it as it came, and the card reads its members.
        if (read.isEmpty() && output != null && output.getStyleClass().contains("result-claims")) read = ReportText.claims(output.getText());
        show(asText, !read.isEmpty());
        if (asText.isSelected()) read = List.of();
        drawn = !read.isEmpty();
        outcome = valid == null ? ReportText.outcome(read) : null;
        if (outcome != null) read = ReportText.without(read, outcome);
        ReportText.Row main = hasResult() && valid == null ? ReportText.main(read, showsLatest() ? wanted : List.of()) : null;
        returned = main == null ? null : main.value();
        ReportText.Block opening = read.isEmpty() ? null : read.get(0);
        if (main != null) read = ReportText.without(read, main);
        // The value that a report opens with takes its heading along, which still names the report.
        boolean taken = opening instanceof ReportText.Heading && main != null && (read.isEmpty() || !read.get(0).equals(opening));
        blocks = ReportText.localize(read);
        showVerdict();
        // The first heading names the report, and there is already a place for that.
        String heading = taken ? ReportText.name(main)
                : !blocks.isEmpty() && blocks.get(0) instanceof ReportText.Heading first ? first.text() : null;
        if (!ownTitle) title.setText(heading == null ? text("module.common.outputResult") : heading);
        report.show(heading == null || ownTitle || taken ? blocks : blocks.subList(1, blocks.size()));
        show(report, !blocks.isEmpty());
        mainName.setText(main == null ? "" : ReportText.name(main));
        mainName.setVisible(!mainName.getText().equals(title.getText()));
        show(mainRow, main != null);
        showValue();
    }

    /** With the report drawn, the area stays in its place for whoever reads the page, without taking any. */
    private void showValue() {
        boolean something = valid == null || output != null && !output.getText().isEmpty();
        value.setVisible(something);
        value.setManaged(something && !drawn);
        value.setClip(drawn ? new javafx.scene.shape.Rectangle() : null);
        long lines = drawn || output == null ? 0 : linesOf(output.getText());
        value.setMinHeight(lines > 0 && (filling || showsReport() || lines > USUAL_LINES) ? heightOf(lines) : Region.USE_COMPUTED_SIZE);
        // What is told of a short value goes right under it, not at the end of an empty box.
        value.setPrefHeight(lines > 0 && lines <= 3 && !filling && !shownParts.isEmpty() ? 30 + 19 * lines : Region.USE_COMPUTED_SIZE);
    }

    private static long linesOf(String text) { return Math.max(1, text.lines().mapToLong(line -> 1 + line.length() / 58).sum()); }

    /** As tall as the text needs, up to what is in sight: reading a report or a signature through a slot is a nuisance. */
    private double heightOf(long lines) {
        double most = room == 0 ? 620 : Math.max(240, Math.min(620, room - AROUND_THE_VALUE));
        return Math.max(160, Math.min(most, 24 + 19 * lines));
    }

    /** Nothing can be done with a result until there is one. */
    private void drawActions() {
        boolean something = valid != null || areas.keySet().stream().anyMatch(area -> !area.getText().isBlank());
        show(actions, something);
        show(extraActions, something && !extraActions.getChildren().isEmpty());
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
        copy.setOnAction(event -> ReportView.copy(part.value()));
        HBox line = new HBox(8, shown, copy);
        line.setAlignment(Pos.TOP_LEFT);
        return new VBox(2, name, line);
    }

    private void localize() {
        group.setText(text("resultCard.group"));
        group.setTooltip(new Tooltip(text("resultCard.group.help")));
        group.setAccessibleHelp(text("resultCard.group.help"));
        if (!ownTitle) title.setText(text("module.common.outputResult"));
        sayEarlier();
        asText.setText(text("resultCard.asText"));
        asText.setTooltip(new Tooltip(text("resultCard.asText.help")));
        asText.setAccessibleHelp(text("resultCard.asText.help"));
        ownTexts.forEach(Runnable::run);
        areas.keySet().stream().filter(area -> !area.isEditable()).forEach(area -> area.setPromptText(text("resultCard.empty")));
        showParts(shownParts);
        describe();
        drawValue();
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static String text(String key, Object... arguments) {
        return arguments.length == 0 ? I18nService.getInstance().text(key) : I18nService.getInstance().text(key, arguments);
    }
}
