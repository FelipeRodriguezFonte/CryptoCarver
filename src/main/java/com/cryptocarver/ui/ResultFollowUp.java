package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.ResultPresentationPolicy;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.InputRecognizer;
import com.cryptocarver.service.InputRecognizer.Recognition;
import com.cryptocarver.service.InputRecognizer.Suggestion;
import com.cryptocarver.service.ResultExplainer;
import com.cryptocarver.service.ResultExplainer.Explanation;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** What can be done after a result: take it to another operation, or see how it came out. */
final class ResultFollowUp {
    record View(MenuButton useIn, Button explain, VBox panel, ScrollPane scroll, Node root) { }

    private final View view;
    private final Supplier<String> shownText;
    private final Consumer<Suggestion> open;
    private final Consumer<String> status;
    private final ExplanationPanel panel;
    /** Held here because the service only keeps a weak reference. */
    private final Consumer<Locale> localeListener = locale -> {
        if (Platform.isFxApplicationThread()) localize();
        else Platform.runLater(this::localize);
    };
    private OperationResult result;

    ResultFollowUp(View view, Supplier<String> shownText, Consumer<Suggestion> open, Consumer<String> status) {
        this.view = view;
        this.shownText = shownText;
        this.open = open;
        this.status = status;
        this.panel = new ExplanationPanel(view.panel(), this::close, status);
        view.useIn().setOnShowing(event -> fillMenu());
        view.explain().setOnAction(event -> explain());
        I18nService.getInstance().addLocaleChangeListener(localeListener);
        localize();
        close();
    }

    void published(OperationResult published) {
        result = published;
        // A menu without items does not open; the real ones are made when it does.
        view.useIn().getItems().setAll(new MenuItem(""));
        show(view.explain(), ResultExplainer.supports(published));
        if (!view.panel().isVisible()) return;
        if (ResultExplainer.supports(published)) explain();
        else close();
    }

    void redraw() { panel.redraw(); }

    void cleared() {
        result = null;
        close();
    }

    // ---- Use in ------------------------------------------------------------------------------

    private void fillMenu() {
        view.useIn().getItems().clear();
        Recognition recognition = blocked() ? null : recognize();
        if (recognition == null) {
            MenuItem none = new MenuItem(text(blocked() ? "useIn.hidden" : "useIn.none"));
            none.setDisable(true);
            view.useIn().getItems().add(none);
            return;
        }
        MenuItem kind = new MenuItem(text("start.kind." + recognition.kind()));
        kind.setDisable(true);
        kind.getStyleClass().add("use-in-kind");
        view.useIn().getItems().add(kind);
        for (Suggestion suggestion : recognition.suggestions()) {
            String operation = StartPage.operationTitle(suggestion.operation());
            MenuItem item = new MenuItem(StartPage.actionText(suggestion) + (operation.isEmpty() ? "" : "  ·  " + operation));
            item.setMnemonicParsing(false);
            item.setOnAction(event -> open.accept(suggestion));
            view.useIn().getItems().add(item);
        }
    }

    private boolean blocked() {
        return result != null && ResultPresentationPolicy.isShelfCaptureBlockedByVisibility(
                ResultPresentationPolicy.classifyPublishedResult(result), AppSettings.getInstance().getSecretVisibilityProfile());
    }

    /** The text on screen; when that is only a report about the result, the bytes of the result. */
    private Recognition recognize() {
        // A conversion publishes the bytes, which do not change; what matters is how they were written.
        if (result != null && result.getOperation().equals("Manual Conversion")) {
            String written = field("manualOutputArea");
            if (written != null && !written.isBlank()) return InputRecognizer.recognize(written);
        }
        Recognition shown = InputRecognizer.recognize(shownText.get());
        if (result == null || shown != null && !shown.kind().equals("text")) return shown;
        byte[] output = result.getOutput();
        if (output == null || output.length == 0 || output.length > InputRecognizer.MAX_CONTENT_BYTES) return shown;
        return InputRecognizer.recognize(ResultPresentationPolicy.renderBytesForDisplay(output));
    }

    // ---- Explanation -------------------------------------------------------------------------

    private void explain() {
        if (result == null) return;
        try {
            Explanation explanation = ResultExplainer.explain(result, this::field);
            if (explanation.secret() && !AppSettings.isFullLab()) {
                tell("explain.reason.hidden");
                return;
            }
            boolean opening = !view.panel().isVisible();
            panel.show(explanation);
            show(view.panel(), true);
            if (opening) Platform.runLater(this::scrollToPanel);
        } catch (ResultExplainer.NotExplainable reason) {
            tell(reason.getMessage());
        }
    }

    private void tell(String reason) {
        close();
        status.accept(text(reason));
    }

    private void close() {
        show(view.panel(), false);
        panel.clear();
    }

    private void scrollToPanel() {
        if (view.scroll() == null || view.scroll().getContent() == null) return;
        view.scroll().applyCss();
        view.scroll().layout();
        double content = view.scroll().getContent().getLayoutBounds().getHeight();
        double window = view.scroll().getViewportBounds().getHeight();
        Node page = view.scroll().getContent();
        double top = page.sceneToLocal(view.panel().localToScene(view.panel().getBoundsInLocal())).getMinY();
        if (content > window) view.scroll().setVvalue(Math.min(1, Math.max(0, top - 12) / (content - window)));
    }

    /** The field on screen with that identifier, or null. */
    private String field(String id) {
        List<Node> found = ModuleHelpInstaller.nodesById(view.root()).getOrDefault(id, List.of());
        Node node = found.stream().filter(SuggestionOpener::isOnScreen).findFirst().orElse(found.isEmpty() ? null : found.get(0));
        if (node instanceof TextInputControl input) return input.getText();
        if (node instanceof ComboBox<?> choice) return choice.getValue() == null ? null : choice.getValue().toString();
        return null;
    }

    private void localize() {
        view.useIn().setText(text("useIn.button"));
        view.useIn().setAccessibleText(text("useIn.button.help"));
        view.explain().setText(text("explain.button"));
        view.explain().setAccessibleText(text("explain.button.help"));
        panel.localize();
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static String text(String key) {
        return I18nService.getInstance().text(key);
    }
}
