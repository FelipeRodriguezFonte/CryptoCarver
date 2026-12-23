package com.cryptocarver.ui;

import com.cryptocarver.crypto.hsm.SimulatedHsmProvider;
import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardShelfManager;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TitledPane;
import javafx.scene.paint.Color;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pages built around a list offer only what can be done with what the list holds. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ListPagesUITest {
    private static final String TOKEN = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMifQ.AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";

    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;
    private Stage stage;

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
    void openShell() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            ClipboardShelfManager.getInstance().clear();
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            Scene scene = new Scene(root, 1400, 868);
            scene.getStylesheets().addAll(getClass().getResource("/css/styles.css").toExternalForm(),
                    getClass().getResource("/css/theme-dark.css").toExternalForm());
            stage = new Stage();
            stage.setScene(scene);
            stage.show();
        });
        fx(() -> { });
    }

    @AfterEach
    void restore() throws Exception {
        fx(() -> {
            ClipboardShelfManager.getInstance().clear();
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            stage.close();
        });
        AppSettings.resetInstanceForTesting();
    }

    @Test
    void theHistoryOffersNothingUntilSomethingHasRun() throws Exception {
        open("Recent Operations");
        fx(() -> {
            ((TableView<?>) node("historyTable")).getItems().clear();
            assertFalse(shown("historyDetailCard"));
            assertFalse(shown("help_handleClearHistoryFilter"));
        });
        open("UUID Generator");
        fx(() -> ((ButtonBase) node("help_handleGenerateUUID")).fire());
        open("Recent Operations");
        fx(() -> {
            assertTrue(shown("historyDetailCard"));
            assertTrue(((MenuButton) node("historyExportMenu")).getItems().stream().noneMatch(item -> item.isDisable()));
            ((TextInputControl) node("historyFilterField")).setText("no-such-operation");
        });
        fx(() -> {
            assertTrue(shown("help_handleClearHistoryFilter"));
            ((ButtonBase) node("help_handleClearHistoryFilter")).fire();
        });
        fx(() -> assertFalse(shown("help_handleClearHistoryFilter")));
    }

    @Test
    void theShelfShowsItsFiltersAndDetailsOnlyWhenTheyHaveSomethingToWorkOn() throws Exception {
        open("Clipboard Shelf");
        fx(() -> {
            assertFalse(shown("shelfFilters"));
            assertFalse(shown("clearShelfBtn"));
            assertFalse(shown("shelfDetailCard"));
            ClipboardShelfManager.getInstance().addEntry(new ClipboardEntry("Synthetic", "00FF",
                    ClipboardEntry.Format.HEX, OperationDetail.Classification.PUBLIC, "Hashing", "SHA-256"));
        });
        fx(() -> {
            assertTrue(shown("shelfFilters"));
            assertTrue(shown("clearShelfBtn"));
            ((TableView<?>) node("shelfTable")).getSelectionModel().clearSelection();
            assertFalse(shown("shelfDetailCard"));
            ((TableView<?>) node("shelfTable")).getSelectionModel().select(0);
        });
        fx(() -> assertTrue(shown("shelfDetailCard")));
    }

    @Test
    void theInspectorGivesEachPartOfATokenTheColourOfTheTheme() throws Exception {
        open("Token Inspector");
        fx(() -> {
            assertFalse(shown("joseFormActions"));
            ((TextInputControl) node("inspectorInputArea")).setText(TOKEN);
            ((ButtonBase) node("help_handleInspectToken")).fire();
        });
        fx(() -> {
            root.applyCss();
            TextFlow flow = (TextFlow) root.lookup(".token-breakdown");
            Set<String> tones = flow.getChildren().stream().flatMap(part -> part.getStyleClass().stream())
                    .filter(name -> name.startsWith("tone-")).collect(Collectors.toSet());
            assertTrue(tones.containsAll(Set.of("tone-header", "tone-payload", "tone-output")), tones.toString());
            for (Node part : flow.getChildren()) {
                assertTrue(((Color) ((Text) part).getFill()).getBrightness() > 0.5,
                        "Too dark for the dark theme: " + ((Text) part).getText());
            }
        });
        open("JWA (Algorithms)");
        fx(() -> assertFalse(shown("joseFormActions")));
        open("JWT (Signed)");
        fx(() -> assertTrue(shown("joseFormActions")));
    }

    @Test
    void theInventoriesHideTheirResultsUntilThereAreSome() throws Exception {
        open("ICSF / CCA Batch Analysis");
        fx(() -> assertFalse(shown("icsfBatchResults")));
        open("ICSF / CCA Inventory Comparison");
        fx(() -> assertFalse(shown("icsfCompareResults")));
    }

    @Test
    void theKeyLabWithoutKeysIsReadyToAddOne() throws Exception {
        open("Key Lab");
        fx(() -> {
            TableView<?> keys = (TableView<?>) node("keyLabTable");
            assertEquals(keys.getItems().isEmpty(), ((TitledPane) node("keyLabAddPane")).isExpanded());
            keys.getSelectionModel().clearSelection();
            assertFalse(shown("keyLabDetailCard"));
        });
    }

    @Test
    void theKeyLabSaysWhenTheSearchIsWhatHidesTheKeys() throws Exception {
        open("Key Lab");
        TableView<?> keys = (TableView<?>) node("keyLabTable");
        fx(() -> {
            ((TextInputControl) node("keyLabNewNameField")).setText("synthetic");
            ((ButtonBase) node("help_handleKeyLabGenerate")).fire();
        });
        fx(() -> {
            assertFalse(keys.getItems().isEmpty());
            ((TextInputControl) node("keyLabSearchField")).setText("no-such-key");
            assertTrue(keys.getItems().isEmpty());
            assertEquals(I18nService.getInstance().text("module.keys.noMatch"), ((Label) keys.getPlaceholder()).getText());
            I18nService.getInstance().setPreference(LanguagePreference.EN);
        });
        fx(() -> {
            assertEquals("No key matches the search and the status chosen.", ((Label) keys.getPlaceholder()).getText());
            ((TextInputControl) node("keyLabSearchField")).clear();
            assertFalse(keys.getItems().isEmpty());
        });
        SimulatedHsmProvider lab = SimulatedHsmProvider.getInstance();
        for (String id : lab.listKeyIds(true)) if ("synthetic".equals(lab.getKeyMetadata(id).getName())) lab.deleteKey(id);
    }

    @Test
    void aSecondaryWindowFollowsTheThemeOfItsOwner() throws Exception {
        fx(() -> {
            Region content = new Region();
            Scene scene = OwnedScene.of(content, 200, 100, stage);
            content.applyCss();
            assertEquals(stage.getScene().getStylesheets(), scene.getStylesheets());
            Color background = (Color) content.getBackground().getFills().get(0).getFill();
            assertTrue(background.getBrightness() < 0.3, background.toString());
        });
    }

    @Test
    void aCountOfZeroErrorsIsNotReportedAsAnError() throws Exception {
        fx(() -> {
            Label label = new Label();
            StatusBarPresenter bar = new StatusBarPresenter(label, null, null, I18nService.getInstance());
            bar.showStatus("7 token(s) leídos: 7 analizados, 0 con errores, 6 código(s) de hallazgo.");
            assertTrue(label.getText().startsWith("✓"), label.getText());
            bar.showStatus("7 token(s) read: 7 analysed, 0 with errors, 6 finding code(s).");
            assertTrue(label.getText().startsWith("✓"), label.getText());
            bar.showStatus("7 token(s) leídos: 5 analizados, 2 con errores, 6 código(s) de hallazgo.");
            assertTrue(label.getText().startsWith("×"), label.getText());
            bar.showStatus("7 token(s) leídos: 0 analizados, 10 con errores, 0 código(s) de hallazgo.");
            assertTrue(label.getText().startsWith("×"), label.getText());
        });
    }

    private void open(String operation) throws Exception {
        fx(() -> controller.navigateToModule(operation));
        fx(() -> { });
        fx(() -> { });
    }

    private Node node(String id) {
        Node node = root.lookup("#" + id);
        assertTrue(node != null, "No node " + id);
        return node;
    }

    private boolean shown(String id) {
        for (Node node = node(id); node != null; node = node.getParent()) {
            if (!node.isVisible()) return false;
        }
        return true;
    }

    private interface Action { void run() throws Exception; }

    private static void fx(Action action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable thrown) {
                failure.set(thrown);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(30, TimeUnit.SECONDS));
        if (failure.get() instanceof Error error) throw error;
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
