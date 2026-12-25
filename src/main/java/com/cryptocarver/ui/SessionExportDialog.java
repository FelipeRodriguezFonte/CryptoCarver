package com.cryptocarver.ui;

import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.SessionExport;
import com.cryptocarver.service.SessionExport.Format;
import com.cryptocarver.service.SessionExport.Scope;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** Asks what the file is for, whether the keys go in it and where it goes. The log and the history are taken out the same way. */
final class SessionExportDialog {
    private static List<Format> last = List.of(Format.HTML);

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
        dialog.getDialogPane().lookupButton(export).disableProperty().bind(form.isEmpty());
        if (dialog.showAndWait().filter(export::equals).isEmpty()) return;
        List<Format> formats = last = form.formats();
        String name = "cryptocarver-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        try {
            if (formats.size() == 1) {
                Format format = formats.get(0);
                FileChooser chooser = LocalizedDialogSupport.fileChooser(title, "sessionExport.files." + format.name().toLowerCase(Locale.ROOT),
                        format.name(), "*" + format.extension());
                chooser.setInitialFileName(name + format.extension());
                File file = chooser.showSaveDialog(owner);
                if (file == null) return;
                write(file.toPath(), format, form.scope(), content);
                status.accept(i18n.text("sessionExport.done", file.getName()));
            } else {
                DirectoryChooser chooser = new DirectoryChooser();
                chooser.setTitle(i18n.text(title));
                File folder = chooser.showDialog(owner);
                if (folder == null) return;
                List<Path> files = writeAll(folder.toPath(), name, formats, form.scope(), content);
                status.accept(i18n.text("sessionExport.doneAll", String.valueOf(files.size()), folder.getName()));
            }
        } catch (IOException error) {
            warning.accept(i18n.text(title), error.getMessage());
        }
    }

    /** The same operations in several formats, side by side and with one name. What is already in the folder is never written over. */
    static List<Path> writeAll(Path folder, String name, List<Format> formats, Scope scope, BiFunction<Scope, String, SessionExport> content) throws IOException {
        String free = name;
        for (int copy = 2; taken(folder, free, formats); copy++) free = name + "-" + copy;
        List<Path> files = new ArrayList<>();
        SessionExport export = content.apply(scope, now());
        for (Format format : formats) {
            files.add(Files.writeString(folder.resolve(free + format.extension()), export.write(format), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW));
        }
        return files;
    }

    private static boolean taken(Path folder, String name, List<Format> formats) {
        return formats.stream().anyMatch(format -> Files.exists(folder.resolve(name + format.extension())));
    }

    private static String now() { return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")); }

    static void write(Path target, Format format, Scope scope, BiFunction<Scope, String, SessionExport> content) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(target, content.apply(scope, now()).write(format), StandardCharsets.UTF_8);
    }

    /** In the format that the name of the file says, with everything that can be seen on the screen. */
    static void write(Path target, SecretVisibilityProfile visibility, BiFunction<Scope, String, SessionExport> content) throws IOException {
        write(target, Format.of(target.getFileName().toString()), Scope.of(visibility, true), content);
    }
}
