package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardShelfManager;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.FactNames;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.InputRecognizer;
import com.cryptocarver.service.UiText;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The Shelf beside the page: choose a field, click a value and it is there.
 *
 * <p>The values are together with the ones they were saved with, and the ones that suit the field go first.</p>
 */
final class ShelfPanel {
    /** What the panel needs from the window it is in. */
    interface Host {
        /** Where the fields it fills are. */
        Node page();
        void status(String message);
        void copy(String value);
        void use(InputRecognizer.Suggestion suggestion);
        void usePackage(ClipboardEntry entry);
        void usePrivateKey(ClipboardEntry entry);
        void manage();
        void counted(int entries);
    }

    /** More rows than these are not looked at, they are searched. */
    private static final int ROWS = 120;
    private static final int SUITING = 6;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Host host;
    private final ClipboardShelfManager manager;
    private final VBox root = new VBox(8);
    private final Label target = new Label();
    private final TextField search = new TextField();
    private final Button manage = new Button();
    private final VBox rows = new VBox(2);
    private final Runnable changed = () -> onFxThread(this::refresh);
    /** Held here because the service keeps only a weak reference. */
    private final Consumer<Locale> localeChanged = locale -> onFxThread(this::refresh);
    private final ChangeListener<Node> focusMoved = (observable, before, now) -> follow(now);
    private TextInputControl field;
    private boolean showing;

    ShelfPanel(ClipboardShelfManager manager, Host host) {
        this.manager = manager;
        this.host = host;
        root.setId("shelfPanel");
        root.getStyleClass().add("shelf-panel");
        target.setId("shelfPanelTarget");
        target.setWrapText(true);
        target.setMinHeight(Region.USE_PREF_SIZE);
        target.getStyleClass().add("shelf-target");
        search.setId("shelfPanelSearch");
        search.setAccessibleText(t("search"));
        search.textProperty().addListener(observable -> refresh());
        search.setOnKeyPressed(event -> {
            if (event.getCode() != KeyCode.ESCAPE || search.getText().isEmpty()) return;
            search.clear();
            event.consume();
        });
        manage.setId("shelfPanelManage");
        manage.setText(t("manage"));
        manage.getStyleClass().addAll("quiet-button", "compact-button");
        manage.setOnAction(event -> host.manage());
        rows.setId("shelfPanelRows");
        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("shelf-panel-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        root.getChildren().addAll(target, search, scroll, manage);
        manager.addChangeListener(changed);
        I18nService.getInstance().addLocaleChangeListener(localeChanged);
        root.sceneProperty().addListener((observable, before, now) -> watch(before, now));
        refresh();
    }

    Node node() { return root; }

    /** The rows are only drawn while somebody can see them. */
    void setShowing(boolean now) {
        if (showing == now) return;
        showing = now;
        refresh();
    }

    void dispose() {
        manager.removeChangeListener(changed);
        I18nService.getInstance().removeLocaleChangeListener(localeChanged);
        if (root.getScene() != null) root.getScene().focusOwnerProperty().removeListener(focusMoved);
    }

    void focusSearch() { search.requestFocus(); }

    // ---- The field it fills ------------------------------------------------------------------

    private void watch(Scene before, Scene now) {
        if (before != null) before.focusOwnerProperty().removeListener(focusMoved);
        if (now != null) {
            now.focusOwnerProperty().addListener(focusMoved);
            follow(now.getFocusOwner());
        }
    }

    private void follow(Node focused) {
        if (!(focused instanceof TextInputControl text) || !text.isEditable() || !isOfThePage(text)) return;
        field = text;
        refresh();
    }

    private boolean isOfThePage(Node node) {
        for (Node up = node; up != null; up = up.getParent()) {
            if (up instanceof ResultCard || up == root) return false;
            if (up == host.page()) return true;
        }
        return false;
    }

    /** The chosen field, or null when its page is no longer the open one. */
    private TextInputControl field() {
        if (field != null && (field.getScene() == null || !SuggestionOpener.isOnScreen(field) || field.isDisabled() || !field.isEditable())) field = null;
        return field;
    }

    void put(ClipboardEntry entry) {
        if (entry.isSessionOnlyPrivateKey()) {
            host.usePrivateKey(entry);
            return;
        }
        TextInputControl into = field();
        String name = FactNames.shown(entry.getLabel());
        if (into == null) {
            host.status(t("chooseFirst"));
            target.getStyleClass().remove("shelf-target-missing");
            target.getStyleClass().add("shelf-target-missing");
            return;
        }
        ComboBox<String> selector = FieldFormats.selectorOf(into);
        String value = entry.getValue();
        if (selector != null) {
            FieldFormats.choose(selector, entry.getFormat());
        } else {
            String readable = ShelfFit.readable(into, entry);
            // One that the field does not take is put as it is: the field itself says what is wrong with it.
            if (readable != null) value = readable;
        }
        // Replacing, unlike writing it anew, can be undone with the keyboard.
        into.replaceText(0, into.getLength(), value);
        into.requestFocus();
        into.end();
        host.status(t("put", name, FactNames.shown(ScreenFacts.nameOf(into))));
    }

    // ---- What it shows -----------------------------------------------------------------------

    void refresh() {
        List<ClipboardEntry> all = manager.getEntries();
        host.counted(all.size());
        if (!showing) return;
        TextInputControl into = field();
        target.getStyleClass().remove("shelf-target-missing");
        target.setText(into == null ? t("choose")
                : t("goesTo", FactNames.shown(ScreenFacts.nameOf(into))));
        search.setPromptText(t("search"));
        search.setAccessibleText(search.getPromptText());
        manage.setText(t("manage"));
        List<ClipboardEntry> found = manager.search(search.getText(), null, null, null, null);
        search.setVisible(!all.isEmpty());
        search.setManaged(!all.isEmpty());
        rows.getChildren().clear();
        if (found.isEmpty()) {
            rows.getChildren().add(note(all.isEmpty() ? "empty" : "noMatch"));
            return;
        }
        List<ClipboardEntry> suiting = into == null ? List.of() : found.stream().filter(this::isReadable)
                .filter(entry -> ShelfFit.fits(into, entry)).limit(SUITING).toList();
        if (!suiting.isEmpty()) {
            rows.getChildren().add(heading(t("suits"), List.of(), "shelf-suits"));
            for (ClipboardEntry entry : suiting) rows.getChildren().add(row(entry, true));
        }
        int left = ROWS;
        for (List<ClipboardEntry> group : groups(found)) {
            List<ClipboardEntry> rest = group.stream().filter(entry -> !suiting.contains(entry)).toList();
            if (rest.isEmpty()) continue;
            if (left <= 0) {
                rows.getChildren().add(note("more"));
                break;
            }
            rows.getChildren().add(heading(titleOf(group.get(0)), group, "shelf-group"));
            for (ClipboardEntry entry : rest) rows.getChildren().add(row(entry, false));
            left -= rest.size();
        }
    }

    /** What was saved together, the last first. Older versions did not say it: one operation at one moment is the same. */
    static List<List<ClipboardEntry>> groups(List<ClipboardEntry> entries) {
        Map<String, List<ClipboardEntry>> groups = new LinkedHashMap<>();
        for (ClipboardEntry entry : entries) {
            String key = entry.getGroup() != null ? entry.getGroup()
                    : entry.getSourceOperation() + '|' + entry.getAlgorithm() + '|' + DAY.format(entry.getCreatedAt());
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
        }
        return List.copyOf(groups.values());
    }

    static String titleOf(ClipboardEntry entry) {
        LocalDateTime saved = entry.getCreatedAt();
        String operation = entry.getSourceOperation() == null ? "" : OperationTexts.record(entry.getSourceOperation());
        String algorithm = entry.getAlgorithm() == null || operation.contains(entry.getAlgorithm()) ? "" : " · " + entry.getAlgorithm();
        return operation + algorithm + " · " + (saved.toLocalDate().equals(LocalDate.now()) ? TIME : DAY).format(saved);
    }

    private Node note(String key) {
        Label note = new Label(t(key));
        note.setWrapText(true);
        note.setMinHeight(Region.USE_PREF_SIZE);
        note.getStyleClass().add("helper-text");
        return note;
    }

    private Node heading(String text, List<ClipboardEntry> group, String styleClass) {
        Label title = new Label(text);
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        title.setMaxWidth(Double.MAX_VALUE);
        title.getStyleClass().add("shelf-group-title");
        HBox.setHgrow(title, Priority.ALWAYS);
        HBox heading = new HBox(4, title);
        heading.setAlignment(Pos.CENTER_LEFT);
        heading.getStyleClass().add(styleClass);
        if (group.size() > 1) {
            MenuButton more = more(t("options", text));
            List<ClipboardEntry> copied = group.stream().filter(this::isReadable).filter(entry -> !entry.isSessionOnlyPrivateKey()).toList();
            MenuItem copy = item(t("copyAll"), () -> copyAll(copied));
            copy.setDisable(copied.isEmpty());
            more.getItems().addAll(copy, item(t("deleteAll"), () -> delete(group)));
            heading.getChildren().add(more);
        }
        return heading;
    }

    private Node row(ClipboardEntry entry, boolean suits) {
        boolean readable = isReadable(entry);
        String called = FactNames.shown(entry.getLabel());
        Label name = new Label(called);
        name.setMinWidth(0);
        name.getStyleClass().add("shelf-value-name");
        if (entry.isPinned()) name.setGraphic(IconRegistry.icon("pin"));
        Label size = new Label(entry.getByteLength() == null ? "" : entry.getByteLength() + " bytes");
        size.setMinWidth(Region.USE_PREF_SIZE);
        size.getStyleClass().add("shelf-value-size");
        Region between = new Region();
        HBox.setHgrow(between, Priority.ALWAYS);
        Label preview = new Label(preview(entry, readable));
        preview.setMinWidth(0);
        preview.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        preview.getStyleClass().add("shelf-value-preview");
        // The name has the line for itself: it is what the row is looked for by.
        HBox value = new HBox(6, preview, between, size);
        value.setAlignment(Pos.BASELINE_LEFT);
        VBox content = new VBox(1, name, value);
        if (suits) {
            Label from = new Label(titleOf(entry));
            from.setMinWidth(0);
            from.getStyleClass().add("shelf-value-size");
            content.getChildren().add(from);
        }
        Button put = new Button();
        put.setGraphic(content);
        put.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        put.setMaxWidth(Double.MAX_VALUE);
        put.setMinWidth(0);
        put.setPrefWidth(0);
        put.setAlignment(Pos.CENTER_LEFT);
        content.prefWidthProperty().bind(put.widthProperty().subtract(14));
        content.setMinWidth(0);
        put.getStyleClass().add("shelf-value");
        put.setAccessibleText(called + ", " + titleOf(entry));
        put.setDisable(!readable);
        put.setOnAction(event -> put(entry));
        HBox.setHgrow(put, Priority.ALWAYS);
        HBox row = new HBox(2, put);
        row.setUserData(entry);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("shelf-row");
        if (suits) row.getStyleClass().add("shelf-row-suits");
        // A private key only goes to the page made for it, never through the clipboard of the computer.
        if (!entry.isSessionOnlyPrivateKey()) {
            Button copy = new Button();
            copy.setGraphic(IconRegistry.icon("copy"));
            copy.getStyleClass().addAll("quiet-button", "compact-button", "shelf-copy");
            copy.setAccessibleText(t("copy", called));
            copy.setTooltip(new Tooltip(copy.getAccessibleText()));
            copy.setDisable(!readable);
            copy.setOnAction(event -> {
                host.copy(entry.getValue());
                host.status(t("copied", called));
            });
            row.getChildren().add(copy);
        }
        MenuButton more = more(t("options", called));
        // Recognising what it is takes a moment, and only matters to whoever opens it.
        more.getItems().add(new MenuItem());
        more.setOnShowing(event -> more.getItems().setAll(options(entry, row, readable)));
        row.getChildren().add(more);
        return row;
    }

    private List<MenuItem> options(ClipboardEntry entry, HBox row, boolean readable) {
        List<MenuItem> options = new ArrayList<>();
        if (readable) {
            Menu use = new Menu(t("useIn"));
            if (entry.isSessionOnlyPrivateKey()) {
                use.getItems().add(item(UiText.localize("Key & Certificate Format Workbench"), () -> host.usePrivateKey(entry)));
            } else if (entry.getShelfPackage() != null) {
                use.getItems().add(item(StartPage.operationTitle("Symmetric Ciphers"), () -> host.usePackage(entry)));
            } else {
                for (InputRecognizer.Suggestion suggestion : InputRecognizer.recognize(entry.getValue()).suggestions()) {
                    MenuItem item = new MenuItem(StartPage.actionText(suggestion) + "  ·  " + StartPage.operationTitle(suggestion.operation()));
                    item.setOnAction(event -> host.use(suggestion));
                    use.getItems().add(item);
                }
            }
            if (!use.getItems().isEmpty()) options.addAll(List.of(use, new SeparatorMenuItem()));
        }
        options.add(item(t("rename"), () -> rename(entry, row)));
        options.add(item(t(entry.isPinned() ? "unpin" : "pin"), () -> manager.togglePin(entry.getId())));
        options.add(item(t("delete"), () -> delete(List.of(entry))));
        return options;
    }

    private static MenuButton more(String called) {
        MenuButton more = new MenuButton();
        more.setGraphic(IconRegistry.icon("more"));
        more.setAccessibleText(called);
        more.getStyleClass().addAll("quiet-button", "compact-button", "more-button");
        return more;
    }

    private static MenuItem item(String text, Runnable action) {
        MenuItem item = new MenuItem(text);
        item.setOnAction(event -> action.run());
        return item;
    }

    // ---- What can be done with a value -------------------------------------------------------

    private void copyAll(List<ClipboardEntry> group) {
        StringBuilder text = new StringBuilder();
        for (ClipboardEntry entry : group) text.append(FactNames.shown(entry.getLabel())).append(": ").append(entry.getValue()).append('\n');
        host.copy(text.toString().stripTrailing());
        host.status(t("copiedAll", group.size()));
    }

    private void delete(List<ClipboardEntry> entries) {
        List<ClipboardEntry> removed = manager.removeEntries(entries.stream().map(ClipboardEntry::getId).toList());
        announce(root, manager, removed);
    }

    /** Tells what has been deleted and offers to put it back. */
    static void announce(Node owner, ClipboardShelfManager manager, List<ClipboardEntry> removed) {
        if (removed.isEmpty() || owner.getScene() == null) return;
        String message = removed.size() == 1 ? t("deleted", FactNames.shown(removed.get(0).getLabel()))
                : t("deletedAll", removed.size());
        ToastService.show(owner, message, () -> manager.restoreEntries(removed));
    }

    /** The name is changed where it is read: Enter leaves it, Escape gives up. */
    private void rename(ClipboardEntry entry, HBox row) {
        TextField name = new TextField(FactNames.shown(entry.getLabel()));
        name.setId("shelfPanelRename");
        name.setAccessibleText(t("newName"));
        HBox.setHgrow(name, Priority.ALWAYS);
        boolean[] done = {false};
        Runnable leave = () -> {
            if (done[0]) return;
            done[0] = true;
            String called = name.getText().strip();
            if (called.isEmpty() || called.equals(FactNames.shown(entry.getLabel()))) refresh();
            else manager.renameEntry(entry.getId(), called);
        };
        name.setOnAction(event -> leave.run());
        name.focusedProperty().addListener((observable, before, focused) -> { if (!focused) leave.run(); });
        name.setOnKeyPressed(event -> {
            if (event.getCode() != KeyCode.ESCAPE) return;
            done[0] = true;
            event.consume();
            refresh();
        });
        row.getChildren().setAll(name);
        name.requestFocus();
        name.selectAll();
    }

    // ---- What the visibility lets see --------------------------------------------------------

    /** The same rule as in the page of the Shelf: what is hidden cannot be taken out either. */
    private boolean isReadable(ClipboardEntry entry) {
        return AppSettings.isFullLab() || !entry.isSessionOnlyPrivateKey() && entry.getClassification() == Classification.PUBLIC;
    }

    private static String preview(ClipboardEntry entry, boolean readable) {
        if (!readable) return "••••••••";
        String value = entry.getValue().strip();
        // The first line of a PEM is the same in all of them.
        if (value.startsWith("-----BEGIN ") && value.indexOf('\n') > 0) value = value.substring(value.indexOf('\n') + 1);
        String line = value.replaceAll("\\s+", " ");
        return line.length() <= 160 ? line : line.substring(0, 80) + "…" + line.substring(line.length() - 60);
    }

    private static String t(String key, Object... values) { return I18nService.getInstance().text("shelf.panel." + key, values); }

    private static void onFxThread(Runnable update) {
        if (Platform.isFxApplicationThread()) update.run();
        else Platform.runLater(update);
    }
}
