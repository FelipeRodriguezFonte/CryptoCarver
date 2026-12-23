package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.InputRecognizer;
import com.cryptocarver.service.InputRecognizer.Recognition;
import com.cryptocarver.service.InputRecognizer.Suggestion;
import com.cryptocarver.service.RecognizerSamples;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TreeView;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Paste something on the start page, see what it is and land on an operation with it in place. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class StartPageUITest {
    @TempDir
    Path temporaryDirectory;

    private static RecognizerSamples samples;
    private ModernMainController controller;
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
        samples = new RecognizerSamples();
    }

    @BeforeEach
    void openShellInSpanish() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 1500, 900));
            stage.show();
        });
        settle();
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            if (root != null) ((Stage) root.getScene().getWindow()).close();
        });
    }

    /** Modules are not loaded beforehand, so this also covers the first visit to each one. */
    @Test
    void everySuggestionLandsOnItsFieldWithTheValueInPlace() throws Exception {
        Map<String, Suggestion> byAction = new LinkedHashMap<>();
        for (String text : samples.texts.values()) collect(InputRecognizer.recognize(text), byAction);
        for (Map.Entry<String, byte[]> file : samples.files.values()) {
            Path path = Files.write(temporaryDirectory.resolve(file.getKey()), file.getValue());
            collect(InputRecognizer.recognize(path, file.getValue(), file.getValue()), byAction);
        }
        List<String> wrong = new ArrayList<>();
        for (Suggestion suggestion : byAction.values()) {
            fx(() -> controller.showQuickStart());
            fx(() -> controller.openSuggestion(suggestion));
            settle();
            fx(() -> {
                TextInputControl field = visible(suggestion.field());
                if (field == null) wrong.add(suggestion.action() + ": " + suggestion.field() + " is not on screen");
                else if (!field.getText().strip().equals(suggestion.value().strip())) {
                    wrong.add(suggestion.action() + ": the field holds " + field.getText().length() + " characters");
                }
                suggestion.choices().forEach((id, value) -> {
                    ComboBox<?> combo = ModuleHelpInstaller.nodesById(root).getOrDefault(id, List.of()).stream()
                            .filter(ComboBox.class::isInstance).map(node -> (ComboBox<?>) node).findFirst().orElse(null);
                    if (combo == null || !value.equals(combo.getValue())) {
                        wrong.add(suggestion.action() + ": " + id + " is " + (combo == null ? "missing" : combo.getValue()));
                    }
                });
            });
        }
        assertEquals(List.of(), wrong);
        // Every action the page can offer has been opened.
        Set<String> texts = new TreeSet<>();
        for (String key : Collections.list(I18nService.getInstance().getBundle().getKeys())) {
            if (key.startsWith("start.action.")) texts.add(key.substring("start.action.".length()));
        }
        assertEquals(texts, new TreeSet<>(byAction.keySet()));
    }

    @Test
    void everythingItSaysIsInSpanish() throws Exception {
        fx(() -> {
            List<String> missing = new ArrayList<>();
            for (String text : samples.texts.values()) {
                input().setText(text);
                if (kind().isBlank() || kind().startsWith("start.")) missing.add(kind());
                String facts = ((Label) root.lookup("#startFactsLabel")).getText();
                if (facts.contains("start.") || facts.contains("{")) missing.add(facts);
                for (Button button : suggestions()) if (button.getAccessibleText().contains("start.")) missing.add(button.getAccessibleText());
            }
            assertEquals(List.of(), missing);
            input().setText(samples.texts.get("certificate"));
            assertEquals("Certificado X.509", kind());
            assertTrue(suggestions().get(0).getAccessibleText().startsWith("Leer el certificado"));
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            assertEquals("X.509 certificate", kind());
        });
    }

    @Test
    void aFileIsReadAndClearingLeavesThePageAsItWas() throws Exception {
        Path file = Files.write(temporaryDirectory.resolve("laboratorio.cer"), samples.certificate.getEncoded());
        fx(() -> {
            controller.startPage().read(file);
            assertEquals("Certificado X.509", kind());
            assertEquals("laboratorio.cer", ((Label) root.lookup("#startFileLabel")).getText());
            assertTrue(input().getText().isEmpty());
            ((Button) root.lookup("#startClearButton")).fire();
            assertTrue(suggestions().isEmpty());
            assertFalse(root.lookup("#startFileLabel").isVisible());
            controller.startPage().read(temporaryDirectory);
            assertEquals("No se puede leer este archivo", kind());
        });
    }

    @Test
    void theHomeButtonComesBackHereAndTheSameOperationCanBeOpenedAgain() throws Exception {
        fx(() -> controller.navigateToModule("Hashing"));
        settle();
        fx(() -> {
            assertFalse(root.lookup("#quickStartContainer").isVisible());
            assertFalse(homeIsMarked());
            ((Button) root.lookup("#railHomeButton")).fire();
            assertTrue(root.lookup("#quickStartContainer").isVisible());
            assertTrue(homeIsMarked());
            assertNull(root.lookup(".navigation-tree"), "The start page has no operations of its own");
            controller.navigateToModule("Hashing");
        });
        settle();
        fx(() -> assertFalse(root.lookup("#quickStartContainer").isVisible()));
    }

    @Test
    void theOperationsRunLatelyAndTheFavouritesOpenFromHere() throws Exception {
        fx(() -> {
            controller.getHistoryManager().clearHistory();
            controller.showQuickStart();
            assertFalse(root.lookup("#startShortcuts").isVisible(), "Nothing to list yet");
        });
        for (String operation : List.of("Hashing", "Symmetric Ciphers", "Hashing")) {
            fx(() -> {
                controller.navigateToModule(operation);
                controller.addToHistory(operation, List.<OperationDetail>of());
            });
            settle();
        }
        fx(() -> {
            controller.navigateToModule("Decode ASN.1");
            controller.handleToggleFavorite();
        });
        settle();
        fx(() -> {
            assertTrue(((NavigationRail) read("navigationRail")).lookupAll(".rail-button").stream()
                    .anyMatch(row -> row.getUserData() == NavigationRail.Section.ASN1 && ((ToggleButton) row).isSelected()));
            controller.showQuickStart();
            assertEquals(List.of(title("Hashing"), title("Symmetric Ciphers"), title("Decode ASN.1")),
                    shortcuts().stream().map(Button::getText).toList());
            shortcuts().get(1).fire();
        });
        settle();
        fx(() -> {
            assertFalse(root.lookup("#quickStartContainer").isVisible());
            assertEquals("Symmetric Ciphers", AppSettings.getInstance().getLastRoute());
        });
    }

    /** What is pasted may be a key: it must not reach a saved session or the last route. */
    @Test
    void whatIsPastedIsNotPartOfASavedSession() throws Exception {
        fx(() -> {
            input().setText("SECRETO-DE-PRUEBA");
            assertFalse(String.valueOf(UiStateSnapshot.capture(controller)).contains("SECRETO-DE-PRUEBA"));
        });
    }

    private static void collect(Recognition recognition, Map<String, Suggestion> byAction) {
        for (Suggestion suggestion : recognition.suggestions()) byAction.putIfAbsent(suggestion.action(), suggestion);
    }

    private TextInputControl visible(String id) {
        for (Node node : ModuleHelpInstaller.nodesById(root).getOrDefault(id, List.of())) {
            boolean shown = node.getScene() != null;
            for (Node up = node; up != null && shown; up = up.getParent()) shown = up.isVisible();
            if (shown && node instanceof TextInputControl field && field.getHeight() > 0) return field;
        }
        return null;
    }

    private List<Button> shortcuts() {
        return ((Parent) root.lookup("#startShortcuts")).lookupAll(".start-shortcut").stream().map(Button.class::cast).toList();
    }

    private static String title(String route) {
        return OperationTexts.title(OperationRegistry.getInstance().resolveNavigation(route).orElseThrow());
    }

    private Object read(String field) throws ReflectiveOperationException {
        var declared = ModernMainController.class.getDeclaredField(field);
        declared.setAccessible(true);
        return declared.get(controller);
    }

    private boolean homeIsMarked() {
        return root.lookup("#railHomeButton").getPseudoClassStates().stream()
                .anyMatch(state -> state.getPseudoClassName().equals("selected"));
    }

    private TextArea input() {
        return (TextArea) root.lookup("#startInputArea");
    }

    private String kind() {
        return ((Label) root.lookup("#startKindLabel")).getText();
    }

    private List<Button> suggestions() {
        return ((VBox) root.lookup("#startSuggestions")).getChildren().stream().map(Button.class::cast).toList();
    }

    private static void settle() throws Exception {
        for (int turn = 0; turn < 4; turn++) fx(() -> { });
    }

    private interface Action { void run() throws Exception; }

    private static void fx(Action action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable thrown) {
                failure.set(thrown);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
