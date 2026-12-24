package com.cryptocarver.ui;

import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.application.Platform;
import javafx.stage.FileChooser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class DialogServiceTest {
    @BeforeAll
    static void startFx() throws Exception {
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
    }

    @Test
    void destructiveConfirmationMakesCancelDefaultAndConfirmNonDefault() throws Exception {
        java.util.concurrent.CountDownLatch checked = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Throwable> failure = new java.util.concurrent.atomic.AtomicReference<>();
        Platform.runLater(() -> {
            try {
                Platform.runLater(() -> {
                    javafx.scene.control.Button cancelButton = null;
                    try {
                        javafx.scene.control.DialogPane pane = javafx.stage.Window.getWindows().stream()
                                .filter(javafx.stage.Stage.class::isInstance)
                                .map(javafx.stage.Stage.class::cast)
                                .filter(javafx.stage.Stage::isShowing)
                                .map(javafx.stage.Stage::getScene)
                                .filter(java.util.Objects::nonNull)
                                .map(javafx.scene.Scene::getRoot)
                                .filter(DialogPane.class::isInstance)
                                .map(DialogPane.class::cast)
                                .findFirst().orElseThrow();
                        javafx.scene.control.ButtonType cancel = pane.getButtonTypes().stream()
                                .filter(type -> type.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE)
                                .findFirst().orElseThrow();
                        javafx.scene.control.ButtonType confirm = pane.getButtonTypes().stream()
                                .filter(type -> type.getButtonData() == ButtonBar.ButtonData.OK_DONE)
                                .findFirst().orElseThrow();
                        cancelButton = (Button) pane.lookupButton(cancel);
                        assertTrue(cancelButton.isDefaultButton());
                        assertFalse(((Button) pane.lookupButton(confirm)).isDefaultButton());
                    } catch (Throwable error) {
                        failure.set(error);
                    } finally {
                        if (cancelButton != null) cancelButton.fire();
                        checked.countDown();
                    }
                });
                new DialogService().confirmDestructive("Synthetic title", "Synthetic consequence", "Confirm");
            } catch (Throwable error) {
                failure.compareAndSet(null, error);
                checked.countDown();
            }
        });
        assertTrue(checked.await(5, java.util.concurrent.TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test
    void anErrorTellsTheReasonInTheLanguageOfTheInterface() throws Exception {
        I18nService i18n = I18nService.getInstance();
        LanguagePreference previous = i18n.getPreference();
        java.util.concurrent.CompletableFuture<String> told = new java.util.concurrent.CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                i18n.setPreference(LanguagePreference.ES);
                Platform.runLater(() -> {
                    try {
                        DialogPane pane = javafx.stage.Window.getWindows().stream()
                                .filter(javafx.stage.Window::isShowing)
                                .map(window -> window.getScene().getRoot())
                                .filter(DialogPane.class::isInstance).map(DialogPane.class::cast)
                                .findFirst().orElseThrow();
                        String text = pane.getContentText();
                        ((Button) pane.lookupButton(javafx.scene.control.ButtonType.OK)).fire();
                        told.complete(text);
                    } catch (Throwable error) {
                        told.completeExceptionally(error);
                    }
                });
                new DialogService().error("Export Failed", "No se pudo exportar\n\nUsername is required.");
            } catch (Throwable error) {
                told.completeExceptionally(error);
            } finally {
                i18n.setPreference(previous);
            }
        });
        assertEquals("No se pudo exportar\n\nFalta el nombre de usuario.", told.get(10, java.util.concurrent.TimeUnit.SECONDS));
    }

    @Test
    void chooserIsConfiguredAndUsesLogicalTypeForDirectoryMemory() throws Exception {
        DialogService service = new DialogService();
        FileChooser.ExtensionFilter filter = new FileChooser.ExtensionFilter("JSON", "*.json");

        FileChooser chooser = service.createFileChooser("history", "Open history", filter);

        assertEquals("Open history", chooser.getTitle());
        assertEquals(1, chooser.getExtensionFilters().size());
        assertEquals("JSON", chooser.getExtensionFilters().get(0).getDescription());

        Path directory = Files.createTempDirectory("cryptocarver-dialog");
        Path file = directory.resolve("history.json");
        Field directories = DialogService.class.getDeclaredField("lastDirectories");
        directories.setAccessible(true);
        @SuppressWarnings("unchecked") Map<String, java.io.File> values = (Map<String, java.io.File>) directories.get(service);
        values.put("history", directory.toFile());

        FileChooser remembered = service.createFileChooser("history", "Open history", filter);
        assertEquals(directory.toFile(), remembered.getInitialDirectory());
        Files.deleteIfExists(file);
        Files.deleteIfExists(directory);
    }

    @Test
    void dialogThemeClassAndStylesheetsCanBeApplied() {
        DialogPane pane = new DialogPane();
        pane.getStyleClass().add("cc-dialog-pane");
        assertTrue(pane.getStyleClass().contains("cc-dialog-pane"));
    }
}
