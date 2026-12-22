package com.cryptocarver.ui;

import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Reusable result surface for operation pages.
 *
 * <p>The component deliberately owns presentation only. Operation execution,
 * history and Shelf persistence remain controller responsibilities. Values are
 * rendered through the same classification policy used by the inspector, so a
 * result cannot accidentally bypass REDACTED/MASKED output rules.</p>
 */
public final class ResultPanel extends VBox {
    public enum Status { SUCCESS, ERROR, WARNING, EMPTY }

    private static final PseudoClass COMPACT = PseudoClass.getPseudoClass("compact");

    /** Only the actions, for a page that already shows the value in its own output field. */
    private final BooleanProperty compact = new SimpleBooleanProperty(this, "compact");
    private final Label statusLabel = new Label();
    private final Label operationLabel = new Label();
    private final Label metricsLabel = new Label();
    private final Label copiedLabel = new Label();
    private final VBox outputs = new VBox(8);
    private final ComboBox<String> formatSelector = new ComboBox<>();
    private final Label formatLabel = new Label("Formato:");
    private Status status = Status.EMPTY;
    private Consumer<String> copyHandler;
    private Consumer<String> shelfHandler;
    private Runnable expandHandler;
    private Runnable saveStepHandler;
    private Consumer<String> chainHandler;
    private final Button copyButton;
    private final Button shelfButton;
    private final Button expandButton;
    private final Button saveButton;
    private final Button chainButton;
    // Kept so changing the format re-renders the same result rather than needing it published
    // again, and so the re-render goes through the same visibility policy as the first one.
    private OperationResult lastResult;
    private SecretVisibilityProfile lastVisibility = SecretVisibilityProfile.REDACTED;
    private boolean lastOutputIsSummary = false;
    private String customOutputLabel;
    private final Consumer<Locale> localeListener;

    public ResultPanel() {
        getStyleClass().addAll("result-panel", "result-actions");
        setSpacing(10);
        setPadding(new Insets(12));

        statusLabel.getStyleClass().addAll("result-panel-status", "result-status-empty");
        operationLabel.getStyleClass().add("result-panel-operation");
        metricsLabel.getStyleClass().add("result-panel-metrics");
        copiedLabel.getStyleClass().add("result-panel-feedback");
        copiedLabel.setManaged(false);
        copiedLabel.setVisible(false);

        formatSelector.getItems().addAll("Texto", "Hex", "Base64");
        formatSelector.getSelectionModel().selectFirst();
        formatSelector.getStyleClass().add("result-panel-format");
        formatSelector.valueProperty().addListener((observable, previous, chosen) -> renderOutputs());
        // Without a caption the dropdown reads as an unlabelled box showing the
        // word "Texto", which says nothing about what it would change.
        formatLabel.getStyleClass().add("result-panel-format-label");
        formatLabel.setLabelFor(formatSelector);

        HBox header = new HBox(10, statusLabel, operationLabel, metricsLabel, formatLabel, formatSelector);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(operationLabel, Priority.ALWAYS);
        HBox.setHgrow(metricsLabel, Priority.NEVER);

        HBox actions = new HBox(6);
        actions.setAlignment(Pos.CENTER_RIGHT);
        copyButton = action(this::copyCurrent);
        shelfButton = action(this::addCurrentToShelf);
        expandButton = action(() -> run(expandHandler));
        saveButton = action(() -> run(saveStepHandler));
        chainButton = action(this::chainCurrent);
        // An action a module has not wired would be a button that quietly does nothing, so it
        // is hidden until a handler exists. Copy always works: it falls back to the clipboard.
        for (Button button : new Button[]{shelfButton, expandButton, saveButton, chainButton}) {
            button.setVisible(false);
            button.setManaged(false);
        }
        actions.getChildren().addAll(copyButton, shelfButton, expandButton, saveButton, chainButton);

        getChildren().addAll(header, new Separator(), outputs, actions, copiedLabel);
        compact.addListener((observable, previous, only) -> {
            for (Node part : getChildren()) {
                if (part == actions || part == copiedLabel) continue;
                part.setVisible(!only);
                part.setManaged(!only);
            }
            pseudoClassStateChanged(COMPACT, only);
        });

        localeListener = locale -> {
            if (Platform.isFxApplicationThread()) {
                updateLocalization();
            } else {
                try {
                    Platform.runLater(this::updateLocalization);
                } catch (IllegalStateException ignored) {
                    // No FX toolkit running (e.g. headless tests)
                }
            }
        };
        I18nService.getInstance().addLocaleChangeListener(localeListener);
        updateLocalization();
        showEmpty();
    }

    /**
     * The panel as it looks before anything has been published.
     *
     * <p>The format selector is absent here rather than merely disabled. With no
     * result there are no bytes to re-encode, so a dropdown offering Text, Hex
     * and Base64 is a control whose every option does the same nothing — which
     * is exactly the rule the action buttons above already follow. The status
     * also says so in words instead of leaving the header blank.</p>
     */
    private void showEmpty() {
        statusLabel.setText(statusText(Status.EMPTY));
        showFormatSelector(false);
    }

    private void showFormatSelector(boolean visible) {
        formatLabel.setVisible(visible);
        formatLabel.setManaged(visible);
        formatSelector.setVisible(visible);
        formatSelector.setManaged(visible);
    }

    public BooleanProperty compactProperty() { return compact; }
    public boolean isCompact() { return compact.get(); }
    public void setCompact(boolean value) { compact.set(value); }

    private static Button action(Runnable handler) {
        Button button = new Button();
        button.getStyleClass().add("quiet-button");
        button.setOnAction(event -> handler.run());
        return button;
    }

    private void updateLocalization() {
        I18nService i18n = I18nService.getInstance();
        statusLabel.setText(statusText(status));
        formatSelector.setAccessibleText(i18n.text("resultPanel.format.accessibleText"));
        copiedLabel.setText(i18n.text("resultPanel.feedback.copied"));

        copyButton.setText(i18n.text("resultPanel.action.copy"));
        copyButton.setAccessibleText(i18n.text("resultPanel.action.copy.accessibleText"));

        shelfButton.setText(i18n.text("resultPanel.action.shelf"));
        shelfButton.setAccessibleText(i18n.text("resultPanel.action.shelf.accessibleText"));

        expandButton.setText(i18n.text("resultPanel.action.expand"));
        expandButton.setAccessibleText(i18n.text("resultPanel.action.expand.accessibleText"));

        saveButton.setText(i18n.text("resultPanel.action.saveStep"));
        saveButton.setAccessibleText(i18n.text("resultPanel.action.saveStep.accessibleText"));

        chainButton.setText(i18n.text("resultPanel.action.chain"));
        chainButton.setAccessibleText(i18n.text("resultPanel.action.chain.accessibleText"));

        renderOutputs();
    }

    public void setResult(OperationResult result, SecretVisibilityProfile visibility,
                          Status resultStatus, long durationMillis) {
        Objects.requireNonNull(result, "result");
        status = resultStatus == null ? Status.SUCCESS : resultStatus;
        statusLabel.setText(statusText(status));
        statusLabel.getStyleClass().removeIf(style -> style.startsWith("result-status-"));
        statusLabel.getStyleClass().add("result-status-" + status.name().toLowerCase());
        operationLabel.setText(result.getOperation());
        int inputSize = result.getInput() == null ? 0 : result.getInput().length;
        int outputSize = result.getOutput() == null ? 0 : result.getOutput().length;
        metricsLabel.setText(inputSize + " B → " + outputSize + " B · " + Math.max(0, durationMillis) + " ms");

        lastResult = result;
        lastVisibility = visibility;
        boolean hasOutput = (result.getOutput() != null && result.getOutput().length > 0)
                || (result.getEnrichedOutput() != null && !result.getEnrichedOutput().isBlank());
        lastOutputIsSummary = !hasOutput;
        customOutputLabel = null;
        // A summary has no bytes to re-encode, so offering a format for it would be a control
        // that changes nothing.
        showFormatSelector(hasOutput);
        renderOutputs();
    }

    private void renderOutputs() {
        outputs.getChildren().clear();
        if (lastResult == null) return;
        String label = customOutputLabel != null
                ? customOutputLabel
                : (lastOutputIsSummary
                ? I18nService.getInstance().text("resultPanel.output.summary")
                : I18nService.getInstance().text("resultPanel.output.output"));
        addOutput(label, OperationResultRenderer.render(lastResult, lastVisibility,
                OperationResultRenderer.OutputFormat.of(formatSelector.getValue())));
    }

    /** Publishes a plain text result for legacy controls that still own their output area. */
    public void showText(String operation, String value) {
        String text = value == null ? "" : value;
        String opName = operation == null || operation.isBlank()
                ? I18nService.getInstance().text("resultPanel.output.defaultOperation")
                : operation;
        OperationResult result = OperationResult.forOperation(opName)
                .output(text.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .build();
        setResult(result, SecretVisibilityProfile.FULL_LAB,
                text.isBlank() ? Status.EMPTY : Status.SUCCESS, 0);
    }

    public void addOutput(String label, String value) {
        String displayLabel = label == null || label.isBlank()
                ? I18nService.getInstance().text("resultPanel.output.output")
                : label;
        Label name = new Label(displayLabel);
        name.getStyleClass().add("result-panel-output-label");
        TextArea area = new TextArea(value == null ? "" : value);
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(3);
        area.setAccessibleText(I18nService.getInstance().text("resultPanel.output.accessibleText", name.getText()));
        area.getStyleClass().add("result-panel-output");
        VBox row = new VBox(4, name, area);
        row.getStyleClass().add("result-panel-output-row");
        outputs.getChildren().add(row);
    }

    /**
     * Wires the actions the shell performs on the current result.
     *
     * <p>The reporter is supplied lazily because a module is built before the shell hands it
     * one: reading it at click time is what makes the buttons work at all. Chaining is not here
     * — feeding a result back as input is the module's own business, so a module that has
     * somewhere to put it calls {@link #setChainHandler}, and one that does not shows no button.
     */
    public void connectTo(java.util.function.Supplier<StatusReporter> shell) {
        Objects.requireNonNull(shell, "shell");
        setCopyHandler(value -> {
            StatusReporter reporter = shell.get();
            if (reporter != null) reporter.copyCurrentResult();
            else copyToClipboard(value);
        });
        setShelfHandler(value -> {
            StatusReporter reporter = shell.get();
            if (reporter != null) reporter.addCurrentResultToShelf();
        });
        setExpandHandler(() -> {
            StatusReporter reporter = shell.get();
            if (reporter != null) reporter.expandCurrentResult();
        });
        setSaveStepHandler(() -> {
            StatusReporter reporter = shell.get();
            if (reporter != null) reporter.saveCurrentResultAsSessionStep();
        });
    }

    public void setCopyHandler(Consumer<String> handler) { copyHandler = handler; }

    public void setShelfHandler(Consumer<String> handler) {
        shelfHandler = handler;
        show(shelfButton, handler != null);
    }

    public void setExpandHandler(Runnable handler) {
        expandHandler = handler;
        show(expandButton, handler != null);
    }

    public void setSaveStepHandler(Runnable handler) {
        saveStepHandler = handler;
        show(saveButton, handler != null);
    }

    public void setChainHandler(Consumer<String> handler) {
        chainHandler = handler;
        show(chainButton, handler != null);
    }

    private static void show(Button button, boolean visible) {
        button.setVisible(visible);
        button.setManaged(visible);
    }
    public Status getStatus() { return status; }
    public VBox getOutputs() { return outputs; }

    private String currentValue() {
        return outputs.getChildren().stream()
                .filter(VBox.class::isInstance)
                .map(VBox.class::cast)
                .flatMap(row -> row.getChildren().stream())
                .filter(TextArea.class::isInstance)
                .map(Node::toString)
                .findFirst()
                .orElse("");
    }

    private String currentText() {
        for (Node rowNode : outputs.getChildren()) {
            if (rowNode instanceof VBox row) {
                for (Node child : row.getChildren()) {
                    if (child instanceof TextArea area) return area.getText();
                }
            }
        }
        return "";
    }

    private void copyCurrent() {
        String value = currentText();
        if (copyHandler != null) copyHandler.accept(value);
        else copyToClipboard(value);
        copiedLabel.setText(I18nService.getInstance().text("resultPanel.feedback.copied"));
        copiedLabel.setManaged(true);
        copiedLabel.setVisible(true);
    }

    private static void copyToClipboard(String value) {
        javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
        content.putString(value == null ? "" : value);
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
    }

    private void addCurrentToShelf() {
        if (shelfHandler != null) shelfHandler.accept(currentText());
    }

    private void chainCurrent() {
        if (chainHandler != null) chainHandler.accept(currentText());
    }

    private static void run(Runnable handler) { if (handler != null) handler.run(); }

    private static String statusText(Status value) {
        I18nService i18n = I18nService.getInstance();
        return switch (value) {
            case SUCCESS -> i18n.text("resultPanel.status.success");
            case ERROR -> i18n.text("resultPanel.status.error");
            case WARNING -> i18n.text("resultPanel.status.warning");
            case EMPTY -> i18n.text("resultPanel.status.empty");
        };
    }

    /** Groups hexadecimal bytes into stable, readable blocks without changing their value. */
    public static String groupHex(String hex, int blockSize) {
        if (hex == null || hex.isBlank()) return "";
        if (blockSize <= 0) throw new IllegalArgumentException("blockSize must be positive");
        String compact = hex.replaceAll("\\s+", "");
        if (!compact.matches("(?i)[0-9a-f]+")) return hex;
        StringBuilder grouped = new StringBuilder(compact.length() + compact.length() / blockSize);
        for (int i = 0; i < compact.length(); i++) {
            if (i > 0 && i % blockSize == 0) grouped.append(' ');
            grouped.append(compact.charAt(i));
        }
        return grouped.toString();
    }
}

