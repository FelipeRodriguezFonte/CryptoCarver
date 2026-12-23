package com.cryptocarver.ui;

import com.cryptocarver.model.DiagnosticsReportBuilder;
import com.cryptocarver.model.KeyboardShortcutEntry;
import com.cryptocarver.model.KeyboardShortcutRegistry;
import com.cryptocarver.service.UiText;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** Coordinates shell notices and the custom informational dialogs. */
final class ShellDialogCoordinator {
    private final DialogService dialogs;
    private final Supplier<Window> ownerProvider;

    ShellDialogCoordinator(DialogService dialogs, Supplier<Window> ownerProvider) {
        this.dialogs = dialogs;
        this.ownerProvider = ownerProvider;
    }

    void info(String title, String message) {
        if (Boolean.getBoolean("test.mode")) {
            System.out.println("SHOW_INFO: " + title + " - " + message);
            return;
        }
        dialogs.info(ownerProvider.get(), UiText.localize(title), UiText.localize(message));
    }

    void warning(String title, String message) {
        if (Boolean.getBoolean("test.mode")) {
            System.out.println("SHOW_WARNING: " + title + " - " + message);
            return;
        }
        dialogs.warning(ownerProvider.get(), UiText.localize(title), UiText.localize(message));
    }

    void showKeyboardShortcuts() {
        VBox contentBox = new VBox(10);
        contentBox.setPrefWidth(720);
        GridPane grid = new GridPane();
        grid.setHgap(15);
        grid.setVgap(8);
        grid.setStyle("-fx-padding: 2 12 2 0;");
        int row = 0;
        for (KeyboardShortcutEntry shortcut : KeyboardShortcutRegistry.getShortcuts()) {
            Label comboLabel = new Label(shortcut.getDisplayCombination());
            comboLabel.getStyleClass().add("key-combination");
            comboLabel.setMinWidth(Label.USE_PREF_SIZE);
            Label actionLabel = new Label(UiText.localize(shortcut.getActionName()));
            actionLabel.getStyleClass().add("heading-text");
            actionLabel.setStyle("-fx-font-size: 12px;");
            actionLabel.setMinWidth(Label.USE_PREF_SIZE);
            Label descLabel = new Label(UiText.localize(shortcut.getDescription()));
            descLabel.getStyleClass().add("quick-start-description");
            descLabel.setWrapText(true);
            GridPane.setHgrow(descLabel, javafx.scene.layout.Priority.ALWAYS);
            grid.add(comboLabel, 0, row);
            grid.add(actionLabel, 1, row);
            grid.add(descLabel, 2, row);
            row++;
        }
        ScrollPane scrollPane = new ScrollPane(grid);
        scrollPane.setFitToWidth(true);
        scrollPane.setPrefHeight(420);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        contentBox.getChildren().add(scrollPane);
        dialogs.show(Alert.AlertType.INFORMATION, ownerProvider.get(), "Keyboard Shortcuts",
                "CryptoCarver Keyboard Shortcuts", contentBox, ButtonType.OK);
    }

    private static String text(String key, String fallback) {
        java.util.ResourceBundle bundle = com.cryptocarver.service.I18nService.getInstance().getBundle();
        return bundle != null && bundle.containsKey(key) ? bundle.getString(key) : fallback;
    }

    void showAbout(Consumer<String> statusUpdater) {
        String versionLine = com.cryptocarver.model.BuildInfo.technicalVersionLine();
        Node content = new Label(com.cryptocarver.service.I18nService.getInstance().text("about.body", versionLine));
        ButtonType copyVersion = new ButtonType(text("about.copyVersion", "Copy technical version"),
                ButtonBar.ButtonData.LEFT);
        Optional<ButtonType> selected = dialogs.show(Alert.AlertType.INFORMATION, ownerProvider.get(),
                "About CryptoCarver", "CryptoCarver", content, copyVersion, ButtonType.OK);
        if (selected.filter(copyVersion::equals).isPresent()) {
            ClipboardContent clipboardContent = new ClipboardContent();
            clipboardContent.putString(versionLine);
            Clipboard.getSystemClipboard().setContent(clipboardContent);
            statusUpdater.accept(text("about.versionCopied", "Technical version copied to clipboard"));
        }
    }

    void showDiagnostics(Supplier<String> displaySummaryProvider, Consumer<String> statusUpdater) {
        String diagnosticText = DiagnosticsReportBuilder.build(displaySummaryProvider.get());
        TextArea report = new TextArea(diagnosticText);
        report.setEditable(false);
        report.setWrapText(false);
        report.setPrefColumnCount(68);
        report.setPrefRowCount(15);
        report.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");
        ButtonType copyButton = new ButtonType(UiText.localize("Copy report"), ButtonBar.ButtonData.LEFT);
        Optional<ButtonType> selected = dialogs.show(Alert.AlertType.INFORMATION, ownerProvider.get(),
                "CryptoCarver diagnostics", "Runtime information (safe to copy)", new javafx.scene.layout.StackPane(report), copyButton, ButtonType.OK);
        if (selected.filter(copyButton::equals).isPresent()) {
            ClipboardContent clipboardContent = new ClipboardContent();
            clipboardContent.putString(diagnosticText);
            Clipboard.getSystemClipboard().setContent(clipboardContent);
            statusUpdater.accept(UiText.localize("Diagnostics copied to clipboard"));
        }
    }
}
