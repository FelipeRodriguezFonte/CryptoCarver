package com.cryptocarver.ui;

import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.SessionTrailState;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Publishes a completed result to the summary bar, inspector, and history. */
final class ResultPublicationCoordinator {
    private final Consumer<OperationResult> accept, inspector;
    private final Runnable refreshTrail;
    private final BiConsumer<OperationResult, List<OperationDetail>> history;
    private final Consumer<String> status;
    private final Button addSessionStep;
    private final HBox summary;
    private final Label operation, algorithm, size, format, badge;
    private final Function<OperationResult, String> title;
    private final Supplier<String> outputFormat;
    private final I18nService i18n;
    private final SessionTrailState trailState;
    /** The one of the page on screen, which then says what the bar would; null when it has none. */
    private final Supplier<ResultCard> card;

    ResultPublicationCoordinator(Consumer<OperationResult> accept, Consumer<OperationResult> inspector,
            Runnable refreshTrail, BiConsumer<OperationResult, List<OperationDetail>> history,
            Consumer<String> status, Button addSessionStep, HBox summary, Label operation, Label algorithm,
            Label size, Label format, Label badge, Function<OperationResult, String> title,
            Supplier<String> outputFormat, I18nService i18n,
            SessionTrailState trailState, Supplier<ResultCard> card) {
        this.accept=accept; this.inspector=inspector; this.refreshTrail=refreshTrail; this.history=history; this.status=status;
        this.addSessionStep=addSessionStep; this.summary=summary; this.operation=operation; this.algorithm=algorithm;
        this.size=size; this.format=format; this.badge=badge; this.title=title; this.outputFormat=outputFormat; this.i18n=i18n;
        this.trailState = trailState;
        this.card = card;
    }

    void publish(OperationResult result) {
        if (result == null) return;
        if (!Platform.isFxApplicationThread()) { Platform.runLater(() -> publish(result)); return; }
        accept.accept(result); trailState.resultPublished(); inspector.accept(result); refreshTrail.run(); history.accept(result, com.cryptocarver.model.ResultPresentationPolicy.detailsForHistory(result));
        if (result.getStatusMessage() != null && !result.getStatusMessage().isBlank()) status.accept(result.getStatusMessage());
        boolean failed = result.getStatusMessage() != null && result.getStatusMessage().toLowerCase(java.util.Locale.ROOT).contains("failed");
        boolean payload = (result.getOutput() != null && result.getOutput().length > 0)
                || (result.getEnrichedOutput() != null && !result.getEnrichedOutput().isBlank());
        boolean inspectable = payload || !result.getDetails().isEmpty();
        if (addSessionStep != null) addSessionStep.setDisable(failed || !inspectable);
        ResultCard shown = card.get();
        if (shown != null) {
            if (failed || !inspectable) shown.cleared();
            else if (verdict(result) != null) shown.checked(length(result.getInput()), verdict(result));
            else {
                shown.published(length(result.getInput()), length(result.getOutput()),
                        SecurityAdvice.of(result.getOperation(), result.getDetails()));
                shown.highlight(result.getOutput());
            }
        }
        if (summary == null) return;
        if (shown != null || failed || !inspectable) { summary.setManaged(false); summary.setVisible(false); return; }
        summary.setManaged(true); summary.setVisible(true);
        if (operation != null) operation.setText(title.apply(result));
        String algo = null;
        for (OperationDetail detail : result.getDetails()) if ("Algorithm".equalsIgnoreCase(detail.name()) || "Type".equalsIgnoreCase(detail.name())) { algo = detail.value(); break; }
        write(algorithm, algo);
        if (size != null) size.setText(length(result.getInput()) == 0 ? i18n.text("result.size.output", length(result.getOutput()))
                : i18n.text("result.size", length(result.getInput()), length(result.getOutput())));
        write(format, outputFormat.get());
        if (badge != null) { badge.setText(i18n.text("result.success")); badge.getStyleClass().setAll("result-status-success"); badge.setStyle(""); badge.setAccessibleText(i18n.text("a11y.resultStatus", badge.getText())); }
    }

    /** Whether a signature or a MAC checked out; null for an operation that returns a value. */
    private static Boolean verdict(OperationResult result) {
        for (OperationDetail detail : result.getDetails()) {
            if (!"Result".equals(detail.name())) continue;
            if ("VALID".equals(detail.value())) return Boolean.TRUE;
            if ("INVALID".equals(detail.value())) return Boolean.FALSE;
        }
        return null;
    }

    private static int length(byte[] bytes) { return bytes == null ? 0 : bytes.length; }

    /** What the result does not say takes no room. */
    private static void write(Label label, String value) {
        if (label == null) return;
        boolean known = value != null && !value.isBlank() && !value.equals("N/A");
        label.setText(known ? value : "");
        label.setManaged(known);
        label.setVisible(known);
    }
}
