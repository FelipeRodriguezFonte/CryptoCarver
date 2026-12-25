package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.SessionOperationStep;
import com.cryptocarver.model.SessionTrailState;
import com.cryptocarver.model.ScreenConfiguration;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.SessionExport;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Owns session trail controls and user flows while the model owns its state. */
public final class SessionTrailCoordinator {
    private final SessionTrailState state;
    private final Label countLabel, positionLabel;
    private final Button exportButton, clearButton, previousButton, nextButton, openButton;
    private final MenuButton options;
    private final javafx.scene.layout.Pane navigation;
    private final DialogService dialogs;
    private final ExpandedTextViewer stepViewer;
    private final Supplier<Node> ownerNode;
    private final Supplier<OperationResult> currentResult;
    private final java.util.function.Function<OperationResult, List<com.cryptocarver.model.OperationFact>> facts;
    private final Supplier<ScreenConfiguration> activeScreenConfiguration;
    private final Supplier<Map<String, Object>> fallbackUiState;
    private final Consumer<SessionOperationStep> presentSavedStep;
    private final Consumer<OperationResult> presentResult;
    private final Runnable clearInspector, revealInspector;
    private final Consumer<String> status;
    private final BiConsumer<String, String> warning;
    private final I18nService i18n;

    public SessionTrailCoordinator(SessionTrailState state, Label countLabel, Label positionLabel,
            Button exportButton, Button clearButton, Button previousButton, Button nextButton, Button openButton,
            MenuButton options, javafx.scene.layout.Pane navigation, DialogService dialogs, ExpandedTextViewer stepViewer,
            Supplier<Node> ownerNode, Supplier<OperationResult> currentResult,
            java.util.function.Function<OperationResult, List<com.cryptocarver.model.OperationFact>> facts,
            Supplier<ScreenConfiguration> activeScreenConfiguration, Supplier<Map<String, Object>> fallbackUiState,
            Consumer<SessionOperationStep> presentSavedStep, Consumer<OperationResult> presentResult,
            Runnable clearInspector, Runnable revealInspector,
            Consumer<String> status, BiConsumer<String, String> warning, I18nService i18n) {
        this.state=state; this.countLabel=countLabel; this.positionLabel=positionLabel;
        this.exportButton=exportButton; this.clearButton=clearButton; this.previousButton=previousButton; this.nextButton=nextButton;
        this.openButton=openButton; this.options=options; this.navigation=navigation; this.dialogs=dialogs; this.stepViewer=stepViewer;
        this.ownerNode=ownerNode; this.currentResult=currentResult; this.facts=facts;
        this.activeScreenConfiguration=activeScreenConfiguration; this.fallbackUiState=fallbackUiState;
        this.presentSavedStep=presentSavedStep; this.presentResult=presentResult; this.clearInspector=clearInspector;
        this.revealInspector=revealInspector;
        this.status=status; this.warning=warning; this.i18n=i18n;
        if (options != null) options.setGraphic(IconRegistry.icon("more"));
    }

    /** One click, and one more to take it back. Only who hides the values is asked, because the log keeps them all in clear. */
    public void saveCurrentResultAsSessionStep() {
        OperationResult result = currentResult.get();
        if (result == null) { warning.accept(i18n.text("sessionTrail.title"), i18n.text("sessionTrail.noResult")); return; }
        if (!LabPrompt.SESSION_STEP.shouldShow()) {
            SessionOperationStep step = saveCurrentResultAsSessionStep(result.getOperation(), "");
            Node owner = ownerNode.get();
            if (owner != null) ToastService.show(owner, i18n.text("sessionTrail.saved", nameOf(step)), () -> remove(step));
            return;
        }
        CheckBox confirmation = new CheckBox(i18n.text("sessionTrail.unsafeConfirm")); confirmation.setWrapText(true);
        Label unsafe = new Label(i18n.text("sessionTrail.unsafeWarning")); unsafe.setWrapText(true); unsafe.getStyleClass().add("text-danger");
        askNames("sessionTrail.dialogTitle", "sessionTrail.dialogHeader", "sessionTrail.saveStep", result.getOperation(), "",
                List.of(unsafe, confirmation), confirmation.selectedProperty().not(), this::saveCurrentResultAsSessionStep);
    }

    private void askNames(String dialogTitle, String header, String accept, String name, String words, List<Node> more,
                          javafx.beans.value.ObservableBooleanValue pending, BiConsumer<String, String> then) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(windowOf(ownerNode.get()));
        dialog.setTitle(i18n.text(dialogTitle));
        if (header != null) dialog.setHeaderText(i18n.text(header));
        ButtonType save = new ButtonType(i18n.text(accept), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
        TextField title = new TextField(name); title.setPromptText(i18n.text("sessionTrail.titlePrompt")); title.setId("sessionStepTitle");
        TextField tags = new TextField(words); tags.setPromptText(i18n.text("sessionTrail.tagsPrompt")); tags.setId("sessionStepTags");
        Label titleLabel = new Label(i18n.text("sessionTrail.stepTitle")), tagsLabel = new Label(i18n.text("sessionTrail.tags"));
        titleLabel.setLabelFor(title); tagsLabel.setLabelFor(tags);
        GridPane form = new GridPane(); form.setHgap(10); form.setVgap(10);
        form.addRow(0, titleLabel, title); form.addRow(1, tagsLabel, tags);
        for (int index = 0; index < more.size(); index++) form.add(more.get(index), 0, 2 + index, 2, 1);
        GridPane.setHgrow(title, Priority.ALWAYS); GridPane.setHgrow(tags, Priority.ALWAYS);
        dialog.getDialogPane().setContent(form); dialog.getDialogPane().setMinWidth(480);
        javafx.beans.binding.BooleanBinding nameless = title.textProperty().isEmpty();
        dialog.getDialogPane().lookupButton(save).disableProperty().bind(pending == null ? nameless : nameless.or(pending));
        Platform.runLater(() -> { title.requestFocus(); title.selectAll(); });
        if (dialog.showAndWait().filter(save::equals).isPresent()) then.accept(title.getText(), tags.getText());
    }

    /** What can be done with a step that is already in the log. */
    private List<MenuItem> optionsOfSelected() {
        int index = state.selectedIndex();
        if (index < 0 || index >= state.size()) return List.of();
        SessionOperationStep step = state.steps().get(index);
        MenuItem rename = new MenuItem(i18n.text("sessionTrail.rename"));
        rename.setOnAction(event -> askNames("sessionTrail.renameTitle", null, "sessionTrail.renameAccept", nameOf(step), String.join(", ", step.getTags()),
                List.of(), null, (title, tags) -> rename(step, title, tags)));
        MenuItem remove = new MenuItem(i18n.text("sessionTrail.removeStep"));
        remove.setOnAction(event -> remove(step));
        return List.of(rename, remove);
    }

    void rename(SessionOperationStep step, String title, String commaSeparatedTags) {
        // Left as it was offered, it is still the operation and changes with the language.
        String name = title.strip().equals(com.cryptocarver.model.OperationTexts.record(step.getOperation())) ? step.getOperation() : title.strip();
        if (!state.rename(step.getId(), name, tagsOf(commaSeparatedTags))) return;
        refresh();
        status.accept(i18n.text("sessionTrail.renamed", title.strip()));
    }

    void remove(SessionOperationStep step) {
        if (!state.remove(step.getId(), currentResult.get() != null)) return;
        if (currentResult.get() != null) presentResult.accept(currentResult.get()); else clearInspector.run();
        refresh();
        status.accept(i18n.text("sessionTrail.removed", nameOf(step)));
    }

    /** The name the user gave it, or the operation in the language of the interface. */
    private static String nameOf(SessionOperationStep step) {
        return step.getTitle() == null || step.getTitle().equals(step.getOperation())
                ? com.cryptocarver.model.OperationTexts.record(step.getOperation()) : step.getTitle();
    }

    private static List<String> tagsOf(String commaSeparated) {
        return commaSeparated == null || commaSeparated.isBlank() ? List.of()
                : Arrays.stream(commaSeparated.split(",")).map(String::trim).filter(value -> !value.isEmpty()).toList();
    }

    public SessionOperationStep saveCurrentResultAsSessionStep(String title, String commaSeparatedTags) {
        OperationResult result = currentResult.get();
        if (result == null) throw new IllegalStateException("No completed operation result is available");
        SessionOperationStep step = state.add(result, title, tagsOf(commaSeparatedTags), captureClearTextTrailParameters(), facts.apply(result));
        refresh(); presentSavedStep.accept(step); revealInspector.run();
        status.accept(i18n.text("sessionTrail.saved", nameOf(step)));
        return step;
    }

    /** Unattended counterpart of the save dialog: an exercise session keeps every result. */
    SessionOperationStep recordCurrentResult() {
        OperationResult result = currentResult.get();
        if (result == null) return null;
        SessionOperationStep captured = state.add(result, result.getOperation(), List.of(), captureClearTextTrailParameters(), facts.apply(result));
        refresh();
        return captured;
    }

    public void refresh() {
        int count = state.size();
        if (countLabel != null) {
            String notice = state.isTrailRedacted() ? " · " + i18n.text("sessionTrail.redacted") : "";
            countLabel.setText(i18n.text("sessionTrail.compactCount", count) + notice);
            countLabel.setAccessibleText(i18n.text("sessionTrail.count", count) + notice);
        }
        if (exportButton != null) exportButton.setDisable(count == 0);
        if (clearButton != null) clearButton.setDisable(count == 0);
        refreshNavigation();
    }

    public void refreshNavigation() {
        int count = state.size(); int selected = state.selectedIndex();
        if (selected >= count) { state.showCurrentResult(); selected = state.selectedIndex(); }
        if (navigation != null) { navigation.setVisible(count > 0); navigation.setManaged(count > 0); }
        if (previousButton != null) previousButton.setDisable(count == 0 || selected == 0);
        if (nextButton != null) nextButton.setDisable(count == 0 || selected < 0 || (selected == count - 1 && !state.hasUnsavedResult()));
        if (openButton != null) openButton.setDisable(selected < 0);
        if (options != null) {
            options.setAccessibleText(i18n.text("sessionTrail.options"));
            options.setDisable(selected < 0);
            options.getItems().setAll(optionsOfSelected());
        }
        if (positionLabel != null) {
            if (selected >= 0) {
                SessionOperationStep step = state.steps().get(selected);
                positionLabel.setText(i18n.text("sessionTrail.position", selected + 1, count, nameOf(step)));
                positionLabel.setTooltip(new Tooltip(nameOf(step)));
            } else {
                positionLabel.setText(i18n.text(currentResult.get() == null ? "sessionTrail.selectStep" : "sessionTrail.currentResult"));
                positionLabel.setTooltip(null);
            }
        }
    }

    public void showSessionStep(int index) {
        if (!state.select(index)) return;
        SessionOperationStep step = state.steps().get(index);
        presentSavedStep.accept(step); refreshNavigation();
    }
    public void previous() { int index = state.previous(); if (index >= 0) showSessionStep(index); }
    public void next() {
        int prior = state.selectedIndex(); int index = state.next();
        if (index >= 0) showSessionStep(index);
        else if (prior >= 0 && state.hasUnsavedResult() && currentResult.get() != null) { presentResult.accept(currentResult.get()); refreshNavigation(); }
    }
    public void openSelected() {
        int index = state.selectedIndex(); if (index < 0 || index >= state.size()) return;
        SessionOperationStep step = state.steps().get(index);
        stepViewer.show(windowOf(ownerNode.get()), i18n.text("sessionTrail.viewStepTitle", nameOf(step)),
                SessionTrailViewFormatter.step(step, AppSettings.getInstance().getSecretVisibilityProfile(), i18n,
                        state.isTrailRedacted()));
    }
    /** Asks what the file is for and whether the keys go in it, and writes the whole session. */
    public void handleExport() {
        if (state.log().isEmpty()) { warning.accept(i18n.text("sessionExport.title"), i18n.text("sessionTrail.nothingToExport")); return; }
        SessionExportDialog.show(windowOf(ownerNode.get()), "sessionExport.title", AppSettings.getInstance().getSecretVisibilityProfile(), this::content, status, warning);
    }

    /** In the format that the name of the file says, with everything that can be seen on the screen. */
    public void export(Path target) throws IOException {
        if (target == null) throw new IllegalArgumentException("Export target is required");
        SessionExportDialog.write(target, AppSettings.getInstance().getSecretVisibilityProfile(), this::content);
    }

    private SessionExport content(SessionExport.Scope scope, String now) { return SessionExport.of(state.log(), state.isTrailRedacted(), scope, now); }

    public void clear() {
        if (state.log().isEmpty()) return;
        Node owner = ownerNode.get();
        if (dialogs.show(Alert.AlertType.CONFIRMATION, windowOf(owner), i18n.text("sessionTrail.title"), i18n.text("sessionTrail.clear"),
                new Label(i18n.text("sessionTrail.clearConfirm")), ButtonType.CANCEL, ButtonType.OK).filter(ButtonType.OK::equals).isPresent()) {
            state.clear(); if (currentResult.get() != null) presentResult.accept(currentResult.get()); else clearInspector.run();
            refresh(); status.accept(i18n.text("sessionTrail.cleared"));
        }
    }

    private Map<String, Object> captureClearTextTrailParameters() {
        try {
            return new java.util.LinkedHashMap<>(activeScreenConfiguration.get().toState());
        } catch (RuntimeException unsupportedRoute) {
            org.slf4j.LoggerFactory.getLogger(SessionTrailCoordinator.class)
                    .debug("Falling back to full UI-state capture for session trail", unsupportedRoute);
            return new java.util.LinkedHashMap<>(fallbackUiState.get());
        }
    }
    private static javafx.stage.Window windowOf(Node node) { return node == null || node.getScene() == null ? null : node.getScene().getWindow(); }
}
