package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.InputRecognizer;
import com.cryptocarver.service.InputRecognizer.Recognition;
import com.cryptocarver.service.InputRecognizer.Suggestion;
import com.cryptocarver.service.InputRecognizer.Words;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The first screen: paste something or drop a file, read what it is and choose what to do with it.
 * What is pasted stays in this box: it is not logged, stored or part of a saved session.
 * Under it are the operations run lately and the favourites, whatever section they belong to.
 */
final class StartPage {
    private static final PseudoClass DROPPING = PseudoClass.getPseudoClass("dropping");
    private static final int HEAD_BYTES = 512;
    static final int RECENTS = 5;

    private final VBox box = new VBox(10);
    private final Label intro = new Label();
    private final TextArea input = new TextArea();
    private final Label file = new Label();
    private final Button paste = new Button();
    private final Button open = new Button();
    private final Button clear = new Button();
    private final VBox answer = new VBox(4);
    private final Label kind = new Label();
    private final Label facts = new Label();
    private final VBox suggestions = new VBox(6);
    private final GridPane shortcuts = new GridPane();
    private final Label guides = new Label();
    private final Consumer<Suggestion> chosen;
    private final Supplier<List<OperationDescriptor>> recents;
    private final Consumer<String> navigate;
    /** Held here because the service only keeps a weak reference. */
    private final Consumer<Locale> localeListener = locale -> onFxThread(this::localize);

    private Recognition recognition;
    private Path path;
    private String problem;

    /** Adds the page to {@code container}, between its title and the guides it already has. */
    StartPage(VBox container, Consumer<Suggestion> chosen, Supplier<List<OperationDescriptor>> recents,
            Consumer<String> navigate) {
        this.chosen = chosen;
        this.recents = recents;
        this.navigate = navigate;
        build();
        MainAction.visit(container, IconRegistry::showNamed);
        MainAction.visit(container, StartPage::answerKeyboard);
        container.getChildren().addAll(1, List.of(box, shortcuts, guides));
        container.visibleProperty().addListener((observable, before, visible) -> { if (visible) refreshShortcuts(); });
        input.textProperty().addListener((observable, before, text) -> {
            if (!text.isEmpty()) path = null;
            if (path == null) show(InputRecognizer.recognize(text), null);
        });
        paste.setOnAction(event -> pasteClipboard());
        open.setOnAction(event -> chooseFile());
        clear.setOnAction(event -> clear());
        I18nService.getInstance().addLocaleChangeListener(localeListener);
        localize();
    }

    /** The cards are pressed with the keyboard as with the mouse. */
    private static void answerKeyboard(Node node) {
        if (!node.getStyleClass().contains("start-card") || node.getOnMouseClicked() == null) return;
        node.setOnKeyPressed(event -> {
            if (event.getCode() != KeyCode.ENTER && event.getCode() != KeyCode.SPACE) return;
            node.getOnMouseClicked().handle(null);
            event.consume();
        });
    }

    private void build() {
        box.setId("startPage");
        box.getStyleClass().add("start-page");
        intro.getStyleClass().add("start-intro");
        intro.setWrapText(true);
        input.setId("startInputArea");
        input.setPrefRowCount(5);
        input.setWrapText(true);
        input.getStyleClass().add("monospace-field");
        file.setId("startFileLabel");
        file.getStyleClass().add("start-file");
        for (Button button : List.of(paste, open, clear)) button.getStyleClass().add("secondary-button");
        clear.setId("startClearButton");
        HBox actions = new HBox(8, paste, open, clear, file);
        actions.setAlignment(Pos.CENTER_LEFT);
        kind.setId("startKindLabel");
        kind.getStyleClass().add("start-kind");
        facts.setId("startFactsLabel");
        facts.getStyleClass().add("start-facts");
        facts.setWrapText(true);
        suggestions.setId("startSuggestions");
        suggestions.getStyleClass().add("start-suggestions");
        answer.getStyleClass().add("start-answer");
        answer.getChildren().addAll(kind, facts, suggestions);
        guides.getStyleClass().add("start-section");
        shortcuts.setId("startShortcuts");
        shortcuts.setHgap(16);
        shortcuts.setVgap(10);
        shortcuts.managedProperty().bind(shortcuts.visibleProperty());
        box.getChildren().addAll(intro, input, actions, answer);
        for (Node node : List.of(file, answer, facts, clear)) node.managedProperty().bind(node.visibleProperty());
    }

    void focus() {
        Platform.runLater(input::requestFocus);
    }

    void clear() {
        path = null;
        input.clear();
        show(null, null);
        input.requestFocus();
    }

    /** Takes files dropped anywhere on the window; {@code reveal} brings this page to the front. */
    void acceptDropsOn(Node window, Runnable reveal) {
        window.addEventHandler(DragEvent.DRAG_OVER, event -> {
            if (event.isConsumed() || !event.getDragboard().hasFiles()) return;
            event.acceptTransferModes(TransferMode.COPY);
            box.pseudoClassStateChanged(DROPPING, true);
            event.consume();
        });
        window.addEventHandler(DragEvent.DRAG_EXITED, event -> box.pseudoClassStateChanged(DROPPING, false));
        window.addEventHandler(DragEvent.DRAG_DROPPED, event -> {
            box.pseudoClassStateChanged(DROPPING, false);
            if (event.isConsumed() || !event.getDragboard().hasFiles()) return;
            File dropped = event.getDragboard().getFiles().get(0);
            reveal.run();
            read(dropped.toPath());
            event.setDropCompleted(true);
            event.consume();
        });
    }

    private void pasteClipboard() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        if (clipboard.hasFiles() && !clipboard.getFiles().isEmpty()) {
            read(clipboard.getFiles().get(0).toPath());
        } else if (clipboard.hasString()) {
            path = null;
            input.setText(clipboard.getString());
        }
    }

    private void chooseFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(text("start.open"));
        File selected = chooser.showOpenDialog(box.getScene() == null ? null : box.getScene().getWindow());
        if (selected != null) read(selected.toPath());
    }

    /** Reads what the file is. A large one is only looked at from the start. */
    void read(Path selected) {
        path = null;
        input.clear();
        path = selected;
        try {
            if (!Files.isRegularFile(selected)) throw new IOException("not a regular file");
            byte[] head;
            try (InputStream start = Files.newInputStream(selected)) {
                head = start.readNBytes(HEAD_BYTES);
            }
            byte[] content = Files.size(selected) <= InputRecognizer.MAX_CONTENT_BYTES ? Files.readAllBytes(selected) : null;
            show(InputRecognizer.recognize(selected, head, content), null);
        } catch (IOException unreadable) {
            show(null, "start.unreadable");
        }
    }

    private void show(Recognition found, String problemKey) {
        recognition = found;
        problem = problemKey;
        render();
    }

    private void render() {
        file.setVisible(path != null);
        file.setText(path == null || path.getFileName() == null ? "" : path.getFileName().toString());
        clear.setVisible(path != null || !input.getText().isEmpty());
        answer.setVisible(recognition != null || problem != null);
        suggestions.getChildren().clear();
        facts.setText("");
        if (problem != null) kind.setText(text(problem));
        if (recognition != null) {
            kind.setText(text("start.kind." + recognition.kind()));
            facts.setText(recognition.facts().stream().map(StartPage::say).filter(fact -> !fact.isBlank())
                    .collect(Collectors.joining(" · ")));
            for (Suggestion suggestion : recognition.suggestions()) suggestions.getChildren().add(button(suggestion));
        }
        facts.setVisible(!facts.getText().isEmpty());
    }

    private Button button(Suggestion suggestion) {
        Label action = new Label(actionText(suggestion));
        action.getStyleClass().add("start-suggestion-action");
        action.setMinWidth(Region.USE_PREF_SIZE);
        Label operation = new Label(operationTitle(suggestion.operation()));
        operation.getStyleClass().add("start-suggestion-operation");
        HBox content = new HBox(10, action, operation);
        content.setAlignment(Pos.CENTER_LEFT);
        Button button = new Button();
        button.setGraphic(content);
        button.setMaxWidth(Double.MAX_VALUE);
        button.getStyleClass().add("start-suggestion");
        button.setAccessibleText(action.getText() + ", " + operation.getText());
        button.setOnAction(event -> chosen.accept(suggestion));
        return button;
    }

    /** Reads again what has been run and what is a favourite; a list with nothing in it is not shown. */
    void refreshShortcuts() {
        shortcuts.getChildren().clear();
        addShortcuts("side.recent", recents.get().stream()
                .map(operation -> shortcut(OperationTexts.title(operation), operation.getNavigationPath())).toList());
        addShortcuts("start.favorites", AppSettings.getInstance().getFavorites().stream()
                .map(route -> shortcut(OperationRegistry.getInstance().resolveNavigation(route)
                        .map(OperationTexts::title).orElseGet(() -> OperationTexts.name(route)), route)).toList());
        shortcuts.setVisible(!shortcuts.getChildren().isEmpty());
    }

    private void addShortcuts(String title, List<Button> buttons) {
        if (buttons.isEmpty()) return;
        Label heading = new Label(text(title));
        heading.getStyleClass().add("start-shortcuts-title");
        heading.setMinWidth(Region.USE_PREF_SIZE);
        FlowPane row = new FlowPane(8, 8);
        row.getChildren().addAll(buttons);
        GridPane.setHgrow(row, Priority.ALWAYS);
        GridPane.setValignment(heading, VPos.TOP);
        shortcuts.addRow(shortcuts.getRowCount(), heading, row);
    }

    private Button shortcut(String title, String route) {
        Button button = new Button(title);
        button.getStyleClass().add("start-shortcut");
        UiNavigationRegistry.resolve(route).map(NavigationController::sectionFor)
                .ifPresent(section -> button.setGraphic(IconRegistry.icon(section.getIcon())));
        OperationRegistry.getInstance().resolveNavigation(route)
                .ifPresent(operation -> button.setTooltip(new Tooltip(OperationTexts.summary(operation))));
        button.setOnAction(event -> navigate.accept(route));
        return button;
    }

    static String actionText(Suggestion suggestion) {
        return text("start.action." + suggestion.action());
    }

    static String operationTitle(String route) {
        // Track 2 is a page of the EMV operation without an entry of its own; the action already names it.
        return OperationRegistry.getInstance().resolveNavigation(route).map(OperationTexts::title).orElse("");
    }

    static String say(Words words) {
        if (words.key() == null) return String.valueOf(words.arguments().get(0));
        Object[] arguments = words.arguments().stream().map(argument -> argument instanceof LocalDate date
                ? DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                        .withLocale(I18nService.getInstance().getLocale()).format(date)
                : argument).toArray();
        return arguments.length == 0 ? text(words.key()) : I18nService.getInstance().text(words.key(), arguments);
    }

    private void localize() {
        intro.setText(text("start.intro"));
        input.setPromptText(text("start.prompt"));
        input.setAccessibleText(text("start.intro"));
        paste.setText(text("start.paste"));
        open.setText(text("start.open"));
        clear.setText(text("start.clear"));
        guides.setText(text("start.guides"));
        refreshShortcuts();
        render();
    }

    private static String text(String key) {
        return I18nService.getInstance().text(key);
    }

    private static void onFxThread(Runnable update) {
        if (Platform.isFxApplicationThread()) update.run();
        else Platform.runLater(update);
    }
}
