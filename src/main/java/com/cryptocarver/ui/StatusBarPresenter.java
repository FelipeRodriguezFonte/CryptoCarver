package com.cryptocarver.ui;

import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.ErrorWords;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import javafx.css.PseudoClass;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

/**
 * Owns the small, persistent status summary shown at the bottom of the shell.
 * Keeping the formatting here prevents operation controllers from having to know
 * about timestamps, status severity or the active privacy profile.
 */
final class StatusBarPresenter {
    private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");
    private static final java.util.regex.Pattern NOT = java.util.regex.Pattern.compile("\\bno ");
    private static final PseudoClass MISSING = PseudoClass.getPseudoClass("missing");
    private final Label messageLabel;
    private final Button visibilityButton;
    private final Label languageLabel;
    private final I18nService i18n;

    StatusBarPresenter(Label messageLabel, Button visibilityButton, Label languageLabel, I18nService i18n) {
        this.messageLabel = messageLabel;
        this.visibilityButton = visibilityButton;
        this.languageLabel = languageLabel;
        this.i18n = i18n;
    }

    void showStatus(String message) {
        boolean error = isError(message);
        show(error ? ErrorWords.localize(message) : UiText.localize(message), error ? ERROR : isUndecided(message) ? MISSING : null);
    }

    /** Something to fill in, which is not a failure. */
    void showMissing(String message) {
        show(InlineErrorPresenter.safeAccessibleText(message), MISSING);
    }

    /** For a message already known to be an error, whatever its wording or language. */
    void showError(String message) {
        show(InlineErrorPresenter.safeAccessibleText(message), ERROR);
    }

    private void show(String message, PseudoClass kind) {
        if (messageLabel == null) return;
        String safeMessage = message == null || message.isBlank() ? i18n.text("status.ready") : message;
        String icon = kind == ERROR ? "×" : kind == MISSING ? "!" : safeMessage.endsWith("…") ? "→" : "✓";
        String time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(i18n.getLocale()).format(LocalTime.now());
        messageLabel.setText(i18n.text("status.message", icon, safeMessage, time));
        messageLabel.pseudoClassStateChanged(ERROR, kind == ERROR);
        messageLabel.pseudoClassStateChanged(MISSING, kind == MISSING);
        messageLabel.setAccessibleText(safeMessage + ", " + time);
    }

    /** Marks the menu entry of {@code profile}, which has its name as user data. */
    static void mark(javafx.scene.control.ToggleGroup entries, SecretVisibilityProfile profile) {
        if (entries == null || profile == null) return;
        entries.getToggles().stream().filter(entry -> profile.name().equals(entry.getUserData())).findFirst()
                .ifPresent(entries::selectToggle);
    }

    void refreshContext(SecretVisibilityProfile profile) {
        if (visibilityButton != null) {
            SecretVisibilityProfile safeProfile = profile == null ? SecretVisibilityProfile.FULL_LAB : profile;
            visibilityButton.setText(i18n.text("status.visibility." + safeProfile.name().toLowerCase(java.util.Locale.ROOT)));
            visibilityButton.setTooltip(new javafx.scene.control.Tooltip(i18n.text("status.visibility.tooltip")));
            visibilityButton.setAccessibleText(i18n.text("status.visibility.accessible", visibilityButton.getText()));
        }
        if (languageLabel != null) {
            String language = i18n.text("app.language." + i18n.getPreference().name().toLowerCase(java.util.Locale.ROOT));
            languageLabel.setText(i18n.text("status.language", language));
        }
    }

    /** Checked without being able to tell whether it is good. */
    private static boolean isUndecided(String message) { return message != null && message.endsWith(": INDETERMINATE"); }

    /** The name of a profile may say that something is not valid: that is what it is for. */
    private boolean isProfileLoad(String message) {
        return java.util.stream.Stream.of("module.payments.status.profileLoaded", "module.payments.status.profileLoaded.press")
                .map(key -> java.util.Arrays.stream(i18n.text(key, "\0", "\0").split("\0", -1)).map(java.util.regex.Pattern::quote)
                        .collect(java.util.stream.Collectors.joining(".+")))
                .anyMatch(message::matches);
    }

    private boolean isError(String message) {
        if (message == null || isProfileLoad(message)) return false;
        // A count of zero errors is good news.
        String normalized = message.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("\\b0 (con |with )?(error|fall)\\p{L}*(\\(\\p{L}+\\))?", "");
        return normalized.contains("error") || normalized.contains("failed") || normalized.contains("fall")
                || normalized.contains("blocked") || normalized.contains("invalid") || NOT.matcher(normalized).find();
    }
}
