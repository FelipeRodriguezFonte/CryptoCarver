package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.event.ActionEvent;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.kordamp.ikonli.javafx.FontIcon;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What acts on a whole page is in the header, and a page offers nothing to do with a result it does not have yet. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class PageHeaderUITest {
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
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            stage.close();
        });
        AppSettings.resetInstanceForTesting();
    }

    @Test
    void theToolsOfEachPageAreInTheHeader() throws Exception {
        open("JWT (Signed)");
        fx(() -> {
            assertTrue(shown("joseFormActions"));
            assertSame(node("pageToolsDock"), node("joseFormActions").getParent());
            assertFalse(shown("clearPageButton"), "The page already has its own");
        });
        open("Random Number Generator");
        fx(() -> assertTrue(shown("clearPageButton")));
        open("Recent Operations");
        fx(() -> assertFalse(shown("clearPageButton")));
    }

    @Test
    void clearingAPageGivesItsFieldsTheirFirstValues() throws Exception {
        open("Random Number Generator");
        fx(() -> {
            TextField bytes = (TextField) node("randomBytesField");
            assertEquals("16", bytes.getText());
            bytes.setText("99");
            ((ButtonBase) node("clearPageButton")).fire();
            assertEquals("16", bytes.getText());
        });
    }

    @Test
    void aResultCardOffersItsActionsOnceThereIsAResult() throws Exception {
        open("UUID Generator");
        fx(() -> assertFalse(shown("resultUseInButton")));
        fx(() -> ((ButtonBase) node("help_handleGenerateUUID")).fire());
        fx(() -> { });
        fx(() -> assertTrue(shown("resultUseInButton")));
    }

    @Test
    void theHeaderSaysWhichPagesAreExperimental() throws Exception {
        open("Process Designer");
        fx(() -> assertTrue(shown("pageStatusLabel")));
        open("Hashing");
        fx(() -> assertFalse(shown("pageStatusLabel")));
    }

    @Test
    void inANarrowWindowTheHeaderGivesWayBeforeTheNameIsSplitInsideAWord() throws Exception {
        resize(1000);
        for (String page : new String[] {"ICSF / CCA Key Export / Import", "Digital Signatures", "Hashing"}) {
            open(page);
            fx(() -> { });
            fx(() -> {
                Label name = (Label) node("breadcrumbOperationLabel");
                javafx.scene.text.Text word = new javafx.scene.text.Text();
                word.setFont(name.getFont());
                for (String part : name.getText().split("\\s+")) {
                    word.setText(part);
                    assertTrue(word.getLayoutBounds().getWidth() <= name.getWidth(), page + ": " + part);
                }
                javafx.scene.layout.HBox header = (javafx.scene.layout.HBox) node("breadcrumbContainer").getParent();
                for (Node child : header.getChildren()) {
                    if (child.isManaged()) assertTrue(child.getBoundsInParent().getMaxX() <= header.getWidth() + 1, page + ": " + child);
                }
            });
        }
        resize(1400);
        fx(() -> assertTrue(shown("toolbarSaveSessionButton"), "It comes back when there is room"));
    }

    @Test
    void thePathGivesWayBeforeTheNameOfThePageTakesTwoLines() throws Exception {
        // Wide enough for the path next to all the buttons of the header, also with those fonts.
        resize(1800);
        open("Key Material Inspector");
        fx(() -> { });
        fx(() -> assertTrue(shown("breadcrumbSectionBtn"), "With room the path is there"));
        // With the wider fonts of some systems the name needs two lines before it does here: hence the second width.
        for (int width : new int[] {1024, 760}) {
            resize(width);
            fx(() -> { });
            fx(() -> {
                Label name = (Label) node("breadcrumbOperationLabel");
                boolean oneLine = name.getHeight() < name.getFont().getSize() * 2;
                assertTrue(oneLine || !shown("breadcrumbSectionBtn") && !shown("breadcrumbModuleBtn"),
                        "In two lines next to its path: " + name.getText());
            });
        }
    }

    @Test
    void aGuideStartsWithTheKeyboard() throws Exception {
        fx(() -> controller.handleQuickStart());
        fx(() -> {
            Node card = root.lookup(".start-card");
            assertTrue(card.isFocusTraversable());
            card.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        fx(() -> assertTrue(shown("guidedFlowPanel")));
    }

    @Test
    void theDesignerDrawsItsConnectionsAndAddsTheFirstBlockFound() throws Exception {
        open("Process Designer");
        fx(() -> {
            Pane canvas = (Pane) node("workflowCanvas");
            assertTrue(canvas.getChildren().stream().anyMatch(javafx.scene.shape.Shape.class::isInstance), "No connection");
            int blocks = canvas.lookupAll(".process-block").size();
            TextField search = (TextField) node("paletteSearchField");
            search.setText("Base64");
            search.fireEvent(new ActionEvent());
            assertEquals(blocks + 1, canvas.lookupAll(".process-block").size());
        });
    }

    @Test
    void everyDialogHasTheThemeAndTheIconsOfTheApplication() throws Exception {
        fx(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Synthetic");
            DialogLook.dress(alert.getDialogPane());
            assertTrue(alert.getDialogPane().getGraphic() instanceof FontIcon);
            Dialog<ButtonType> plain = new Dialog<>();
            plain.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            DialogPane pane = plain.getDialogPane();
            plain.show();
            assertTrue(pane.getStyleClass().contains("cc-dialog-pane"));
            assertFalse(pane.getStylesheets().isEmpty());
            assertNull(pane.getGraphic());
            plain.close();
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

    @Test
    void spacesAreOnlyDrawnWhenAskedAndWithTheSameTextSize() throws Exception {
        open("Key Generation");
        fx(() -> {
            ((Button) node("help_handleGenerateKey")).fire();
            ResultCard card = ResultCard.findShown(node("contentContainer"));
            TextArea value = card.getOutput();
            CheckBox spaces = (CheckBox) card.lookup(".result-grouping");
            Node spaced = card.lookupAll(".text-area").stream().filter(GroupedHexArea.class::isInstance).findFirst().orElseThrow();
            assertEquals("Con espacios", spaces.getText());
            assertFalse(spaces.isSelected());
            assertFalse(spaced.isVisible());
            assertFalse(value.getText().contains(" "));
            spaces.fire();
            root.applyCss();
            assertTrue(spaced.isVisible());
            assertTrue(((TextArea) spaced).getText().contains(" "));
            assertFalse(value.getText().contains(" "), "the value itself never changes");
            assertEquals(value.getFont().getSize(), ((TextArea) spaced).getFont().getSize());
        });
    }

    @Test
    void theSummaryOfAGeneratedKeyIsInTheLanguageOfTheInterface() throws Exception {
        open("Key Generation");
        fx(() -> {
            ComboBox<?> type = (ComboBox<?>) node("keyTypeCombo");
            type.getSelectionModel().select(type.getItems().stream().map(String::valueOf).toList().indexOf("3DES-2KEY"));
            ((Button) node("help_handleGenerateKey")).fire();
            assertEquals("Aplicada", ((Label) node("summaryParityLabel")).getText());
            assertEquals("Generada en local", ((Label) node("summaryOriginLabel")).getText());
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            assertEquals("Applied", ((Label) node("summaryParityLabel")).getText());
            assertEquals("Generated locally", ((Label) node("summaryOriginLabel")).getText());
        });
    }

    /** The window manager of some systems takes several turns to give the window its new size. */
    private void resize(int width) throws Exception {
        fx(() -> stage.setWidth(width));
        double[] actual = new double[1];
        for (int wait = 0; wait < 200; wait++) {
            fx(() -> actual[0] = root.getScene().getWidth());
            if (Math.abs(actual[0] - width) <= 40) {
                fx(() -> {
                    root.applyCss();
                    root.layout();
                });
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("The window is " + actual[0] + " wide and not " + width);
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
