package com.cryptocarver.ui;

import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.SessionExport;
import com.cryptocarver.service.SessionExport.Format;
import com.cryptocarver.service.SessionExport.Scope;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** Asks what the file is for, whether the keys go in it and where it goes. The log and the history are taken out the same way. */
final class SessionExportDialog {
    private static Format last = Format.HTML;

    private SessionExportDialog() { }

    /**
     * @param title   the key of what is being taken out
     * @param content what goes in the file, given what can be in clear and the time
     */
    static void show(Window owner, String title, SecretVisibilityProfile visibility, BiFunction<Scope, String, SessionExport> content,
                     Consumer<String> status, BiConsumer<String, String> warning) {
        I18nService i18n = I18nService.getInstance();
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(i18n.text(title));
        ButtonType export = new ButtonType(i18n.text("sessionExport.choose"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(export, ButtonType.CANCEL);
        SessionExportForm form = new SessionExportForm(last, visibility);
        dialog.getDialogPane().setContent(form);
        if (dialog.showAndWait().filter(export::equals).isEmpty()) return;
        Format format = last = form.format();
        FileChooser chooser = LocalizedDialogSupport.fileChooser(title, "sessionExport.files." + format.name().toLowerCase(Locale.ROOT),
                format.name(), "*" + format.extension());
        chooser.setInitialFileName("cryptocarver-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + format.extension());
        File file = chooser.showSaveDialog(owner);
        if (file == null) return;
        try {
            write(file.toPath(), format, form.scope(), content);
            status.accept(i18n.text("sessionExport.done", file.getName()));
        } catch (IOException error) {
            warning.accept(i18n.text(title), error.getMessage());
        }
    }

    static void write(Path target, Format format, Scope scope, BiFunction<Scope, String, SessionExport> content) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        Files.writeString(target, content.apply(scope, now).write(format), StandardCharsets.UTF_8);
    }

    /** In the format that the name of the file says, with everything that can be seen on the screen. */
    static void write(Path target, SecretVisibilityProfile visibility, BiFunction<Scope, String, SessionExport> content) throws IOException {
        write(target, Format.of(target.getFileName().toString()), Scope.of(visibility, true), content);
    }
}
