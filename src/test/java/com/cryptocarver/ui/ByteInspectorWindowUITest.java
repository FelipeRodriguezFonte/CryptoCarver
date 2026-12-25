package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the byte inspector says of the bytes goes in the language of the interface; the bytes stay as they are. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ByteInspectorWindowUITest {
    @TempDir
    Path temporaryDirectory;

    private Parent root;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); latch.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
    }

    @BeforeEach
    void openInSpanish() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            List<Window> before = List.copyOf(Window.getWindows());
            ByteInspectorWindow.show(null, null, null);
            root = Window.getWindows().stream().filter(window -> !before.contains(window)).findFirst().orElseThrow()
                    .getScene().getRoot();
        });
    }

    @AfterEach
    void close() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            if (root != null) ((Stage) root.getScene().getWindow()).close();
        });
    }

    @Test
    void theFormatsAreReadInSpanishAndKeepWorking() throws Exception {
        fx(() -> {
            ComboBox<String> format = format();
            assertEquals(List.of("Hexadecimal", "Base64", "Base64URL", "Texto (UTF-8)", "Binario", "Decimal"),
                    format.getItems().stream().map(format.getConverter()::toString).toList());
            format.setValue("Binary");
            assertTrue(inspect("0100100001101001", "Vista Hex").startsWith("Posición"));
            assertTrue(output().getText().contains("48 69"), output().getText());
        });
    }

    @Test
    void theReportsAreInSpanishAndWhatIsReadInTheBytesIsLeftAlone() throws Exception {
        fx(() -> {
            format().setValue("Text (UTF-8)");
            String charsets = inspect("Yes: Note", "Juegos de caracteres");
            assertTrue(charsets.contains("- Secuencia UTF-8 válida: Sí"), charsets);
            assertTrue(charsets.contains("Conclusión (solo heurística): Parece texto ASCII o UTF-8."), charsets);
            assertTrue(charsets.contains("\nUTF-8: Yes: Note\n"), charsets);
            String statistics = inspect("Yes: Note", "Estadísticas");
            assertTrue(statistics.contains("Entropía de Shannon: "), statistics);
            assertFalse(statistics.matches("(?s).*(Distinct|entropy|frequent).*"), statistics);
        });
    }

    private String inspect(String input, String button) {
        root.lookupAll(".text-area").stream().map(TextArea.class::cast).filter(TextArea::isEditable).findFirst().orElseThrow().setText(input);
        root.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(candidate -> button.equals(candidate.getText())).findFirst().orElseThrow().fire();
        return output().getText();
    }

    private TextArea output() {
        return root.lookupAll(".text-area").stream().map(TextArea.class::cast).filter(area -> !area.isEditable()).findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private ComboBox<String> format() {
        return root.lookupAll(".combo-box").stream().map(node -> (ComboBox<String>) node)
                .filter(combo -> combo.getItems().contains("Base64URL")).findFirst().orElseThrow();
    }

    private static void fx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                done.complete(null);
            } catch (Throwable problem) {
                done.completeExceptionally(problem);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}
