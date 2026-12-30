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
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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
    void theInspectorTellsThePartsOfATokenInTheCardOfTheOtherPages() throws Exception {
        open("Token Inspector");
        fx(() -> {
            assertFalse(shown("joseFormActions"));
            ((TextInputControl) node("inspectorInputArea")).setText(TOKEN);
            ((ButtonBase) node("help_handleInspectToken")).fire();
        });
        fx(() -> {
            String report = ((TextInputControl) node("inspectorReportArea")).getText();
            assertTrue(report.contains("=== HEADER ===") && report.contains("=== PAYLOAD ===") && report.contains("=== SIGNATURE ==="), report);
            assertFalse(ResultCard.findShown(root).lookupAll(".report-row").isEmpty());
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

    @Test
    void theClaimsOfATokenAreReadOneByOne() throws Exception {
        open("JWT (Signed)");
        fx(() -> ((TextInputControl) node("jwtDecodedPayloadArea")).setText("{\"sub\":\"ada\",\"aud\":\"lab\"}"));
        fx(() -> {
            Node card = node("jwtDecodedPayloadArea");
            while (!(card instanceof ResultCard)) card = card.getParent();
            assertEquals(java.util.List.of("sub", "aud"), card.lookupAll(".report-view .report-name").stream()
                    .map(name -> ((Label) name).getText()).toList());
            assertEquals("{\"sub\":\"ada\",\"aud\":\"lab\"}", ((TextInputControl) node("jwtDecodedPayloadArea")).getText());
        });
    }

    @Test
    void whatIsAskedOfATokenIsNextToTheTokenThatIsChecked() throws Exception {
        open("JWT (Signed)");
        fx(() -> {
            for (String asked : new String[] {"jwtAllowedAlgorithmsField", "jwtExpectedNonceField", "jwtExpectedX5tField", "jwtTrustAnchorsArea"}) {
                assertEquals(form("jwtValidateTokenArea"), form(asked), asked);
            }
        });
    }

    /** The two columns that a field is in. */
    private Node form(String id) {
        Node node = node(id);
        while (!(node instanceof ResponsiveColumns)) node = node.getParent();
        return node;
    }

    @Test
    void aContainerAsksOnlyForWhatItsLevelKeeps() throws Exception {
        open("ASiC-S Containers");
        fx(() -> {
            assertFalse(shown("asicRevocationBox"));
            ((javafx.scene.control.ComboBox<?>) node("asicLevelCombo")).getSelectionModel().select(1);
            assertTrue(shown("asicTsaUrlField"));
            assertFalse(shown("asicRevocationBox"));
            ((javafx.scene.control.ComboBox<?>) node("asicLevelCombo")).getSelectionModel().select(2);
            assertTrue(shown("asicRevocationBox") && shown("asicOnlineRevocationCheck"));
        });
    }

    @Test
    void aPathShowsItsEndAndAllOfItWhenPointedAt() throws Exception {
        String path = "/a/folder/with/a/very/long/name/that/does/not/fit/in/the/field/at/all/payload.txt";
        assertTrue(PathFields.isPath(path) && PathFields.isPath("C:\\folder\\key.p12"));
        assertFalse(PathFields.isPath("00112233") || PathFields.isPath("/") || PathFields.isPath(null));
        open("ASiC-S Containers");
        fx(() -> ((TextInputControl) node("asicInputPathField")).setText(path));
        fx(() -> { });
        fx(() -> {
            TextInputControl field = (TextInputControl) node("asicInputPathField");
            assertEquals(path.length(), field.getCaretPosition());
            assertEquals(path, field.getTooltip().getText());
            field.setText("payload.txt");
        });
        fx(() -> { });
        fx(() -> {
            javafx.scene.control.Tooltip left = ((TextInputControl) node("asicInputPathField")).getTooltip();
            assertTrue(left == null || !"payload.txt".equals(left.getText()), "a name that fits needs no tooltip");
        });
    }

    @Test
    void theMenuOfALowWindowScrollsAsOneAndKeepsTheOpenOperationInSight() throws Exception {
        fx(() -> stage.setHeight(560));
        open("ICSF / CCA Key Export / Import");
        fx(() -> { });
        fx(() -> {
            javafx.scene.control.ScrollPane menu = (javafx.scene.control.ScrollPane) node("navigationScroll");
            Node tree = menu.lookup(".tree-view");
            assertTrue(((Region) tree).getHeight() > 0);
            java.util.List<Node> bars = tree.lookupAll(".scroll-bar").stream().filter(Node::isVisible).toList();
            boolean whole = menu.getContent().getBoundsInParent().getHeight() > menu.getViewportBounds().getHeight() + 1;
            assertFalse(whole && !bars.isEmpty(), "one bar inside another");
            Node open = tree.lookupAll(".tree-cell").stream().filter(cell -> ((javafx.scene.control.TreeCell<?>) cell).isSelected())
                    .findFirst().orElseThrow();
            javafx.geometry.Bounds row = open.localToScene(open.getBoundsInLocal());
            javafx.geometry.Bounds place = menu.localToScene(menu.getBoundsInLocal());
            assertTrue(row.getMinY() >= place.getMinY() - 1 && row.getMaxY() <= place.getMaxY() + 1, row + " in " + place);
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
