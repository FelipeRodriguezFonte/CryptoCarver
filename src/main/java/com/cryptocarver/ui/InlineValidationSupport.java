package com.cryptocarver.ui;

import java.util.List;
import com.cryptocarver.service.ErrorWords;
import com.cryptocarver.service.I18nService;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Region;

import java.util.concurrent.Callable;

/** Small adapter that keeps controller validation on the shared accessible error contract. */
final class InlineValidationSupport {
    private InlineValidationSupport() {}

    static void show(StatusReporter reporter, String title, String detail, String remedy,
                     String fieldKey, Throwable cause) {
        if (reporter == null) return;
        reporter.showError(new UserFacingError(
                InlineErrorPresenter.redactSecrets(title),
                InlineErrorPresenter.redactSecrets(detail),
                InlineErrorPresenter.redactSecrets(remedy),
                fieldKey,
                cause));
    }

    /**
     * The operation gave nothing back: what an earlier one left on screen goes, and the reason is told
     * as an error, next to the field when there is one, and never written where a value would be.
     */
    static void noResult(StatusReporter reporter, TextArea result, String detail, String fieldKey, Throwable cause) {
        String reason = sentence(detail);
        if (reporter == null) {
            if (result != null) result.setText(InlineErrorPresenter.redactSecrets(reason));
            return;
        }
        if (result != null) result.clear();
        I18nService texts = I18nService.getInstance();
        show(reporter, texts.text(cause == null ? "preflight.title" : "error.wrap.fallback.title"),
                reason, reason, fieldKey, cause);
    }

    /** For a window of its own, which has no banner: the place between the buttons and the result where it says what went wrong. */
    static Label problem() {
        Label problem = new Label();
        problem.getStyleClass().add("report-bad");
        problem.setWrapText(true);
        problem.setMinHeight(Region.USE_PREF_SIZE);
        problem.managedProperty().bind(problem.visibleProperty());
        problem.setVisible(false);
        return problem;
    }

    static void attempt(TextArea result, Label problem, Callable<String> work) {
        try {
            result.setText(work.call());
            problem.setVisible(false);
        } catch (Exception error) {
            result.clear();
            problem.setText("✗ " + ErrorWords.localize(sentence(error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage())));
            problem.setVisible(true);
        }
    }

    /** The banner already says that it is an error. */
    static String sentence(String detail) {
        String text = detail == null ? "" : detail.strip().replaceFirst("(?i)^error:\\s*", "");
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** A field the operation cannot do without, and what to ask for when it is empty. */
    record Needed(TextInputControl field, String request) { }

    static Needed need(TextInputControl field, String request) { return new Needed(field, request); }

    /** Asks for the first of these that is empty, on the field itself; false when they all have something. */
    static boolean missing(StatusReporter reporter, Needed... needed) {
        for (Needed one : needed) {
            if (one.field() == null || one.field().getText() != null && !one.field().getText().isBlank()) continue;
            if (reporter != null) reporter.showError(new UserFacingError("Validation Error", one.request(), one.request(), one.field().getId()));
            return true;
        }
        return false;
    }

    /**
     * Says by their names which of the fields an operation needs are empty, and goes to the first; false when none is.
     * The result of before goes away: it is not that of what is now on the form.
     */
    static boolean incomplete(StatusReporter reporter, TextArea result, TextInputControl... required) {
        List<TextInputControl> empty = java.util.stream.Stream.of(required)
                .filter(field -> field != null && (field.getText() == null || field.getText().isBlank())).toList();
        if (empty.isEmpty()) return false;
        if (result != null) result.clear();
        I18nService i18n = I18nService.getInstance();
        List<String> names = empty.stream().map(InlineValidationSupport::called).distinct().toList();
        if (names.size() > NAMED) {
            names = new java.util.ArrayList<>(names.subList(0, NAMED));
            names.add(i18n.text("feedback.missing.more", empty.size() - NAMED));
        }
        String last = names.get(names.size() - 1);
        String said = names.size() == 1 ? i18n.text("feedback.missing", last)
                : i18n.text("feedback.missing.several", String.join(", ", names.subList(0, names.size() - 1)), last);
        if (reporter != null) reporter.showError(new UserFacingError("Validation Error", said, said, empty.get(0).getId()));
        return true;
    }

    /** More than these are not read, they are counted. */
    private static final int NAMED = 3;

    private static String called(TextInputControl field) {
        javafx.scene.control.Label label = MissingInput.labelOf(field);
        String name = label != null && !label.getText().isBlank() ? label.getText() : field.getAccessibleText();
        I18nService i18n = I18nService.getInstance();
        return name == null || name.isBlank() ? i18n.text("feedback.missing.data")
                : i18n.text("feedback.missing.field", name.strip().replaceFirst("\\s*:$", ""));
    }

    /** The first of these the reader left empty, which is where to go; the first one when none is. */
    static String firstEmpty(TextInputControl... fields) {
        for (TextInputControl field : fields) if (field != null && (field.getText() == null || field.getText().isBlank())) return field.getId();
        return fields[0] == null ? null : fields[0].getId();
    }

    static void showValidation(StatusReporter reporter, String title, String detail, String remedy,
                               FieldValidationException error) {
        show(reporter, title, detail, remedy, error == null ? null : error.fieldKey(), error);
    }
}
