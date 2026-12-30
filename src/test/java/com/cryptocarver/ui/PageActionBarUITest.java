package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a long form is filled for stays at hand, and what comes out of it is seen. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class PageActionBarUITest {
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
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            stage = new Stage();
            stage.setScene(new Scene(root, 1400, 720));
            stage.show();
            return null;
        });
        settle();
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> { if (stage != null) stage.close(); return null; });
        AppSettings.setInstanceForTesting(null);
    }

    @Test
    void theMainButtonIsAtTheFootWhileALongFormHidesIt() throws Exception {
        page("EMV Offline Data Authentication");
        assertEquals(List.of("Recover Keys", "Verify SDA", "Verify DDA", "Verify CDA"), repeated().subList(0, 4));

        fx(() -> { scroll().setVvalue(1); return null; });
        settle();
        assertEquals(List.of(), repeated(), "The real ones are on screen");
        assertFalse(fx(() -> bar().isVisible() || bar().isManaged()));

        page("Hash Calculation");
        assertEquals(List.of(), repeated(), "A short page needs no bar");
    }

    @Test
    void theCopyDoesWhatTheRealButtonDoes() throws Exception {
        page("EMV Offline Data Authentication");
        fx(() -> { ((Button) root.lookup("#examplePageButton")).fire(); return null; });
        settle();
        fx(() -> { ((Button) bar().getChildren().get(0)).fire(); return null; });
        settle();
        assertTrue(fx(() -> controller.shownResultText()).contains("Issuer"), fx(() -> controller.shownResultText()));
    }

    @Test
    void theResultUnderTheFormIsBroughtIntoView() throws Exception {
        fx(() -> { stage.setWidth(1000); return null; });
        settle();
        page("EMV Offline Data Authentication");
        fx(() -> { ((Button) root.lookup("#examplePageButton")).fire(); return null; });
        settle();
        fx(() -> { scroll().setVvalue(0); return null; });
        settle();
        assertFalse(fx(this::resultInSight), "Under the form in a narrow window");
        fx(() -> { ((Button) bar().getChildren().get(0)).fire(); return null; });
        settle();
        assertTrue(fx(this::resultInSight));
    }

    @Test
    void theFieldWithTheCursorIsNotUnderTheBar() throws Exception {
        page("EMV Offline Data Authentication");
        for (Node field : fx(() -> root.lookupAll(".text-input").stream()
                .filter(node -> node.getId() != null && node.getId().startsWith("oda") && ((TextInputControl) node).isEditable()).toList())) {
            fx(() -> { scroll().setVvalue(0); field.requestFocus(); return null; });
            settle();
            fx(() -> {
                Bounds shown = field.localToScene(field.getBoundsInLocal());
                double foot = bar().isVisible() ? bar().localToScene(0, 0).getY() : Double.MAX_VALUE;
                boolean below = shown.getMinY() >= foot + bar().getHeight();
                assertTrue(below || shown.getMaxY() <= foot + 1, field.getId() + " " + shown + " bar at " + foot);
                return null;
            });
        }
    }

    // ---- The window --------------------------------------------------------------------------

    private boolean resultInSight() {
        Node card = root.lookupAll(".text-area").stream().filter(node -> "odaResultArea".equals(node.getId())).findFirst().orElseThrow();
        while (!(card instanceof ResultCard)) card = card.getParent();
        Bounds window = scroll().localToScene(scroll().getLayoutBounds());
        Bounds shown = card.localToScene(card.getBoundsInLocal());
        return shown.getMinY() >= window.getMinY() && shown.getMinY() < window.getMinY() + window.getHeight() / 2;
    }

    private ScrollPane scroll() { return (ScrollPane) root.lookup("#mainScrollPane"); }

    private Pane bar() { return (Pane) root.lookup("#pageActionBar"); }

    private List<String> repeated() throws Exception {
        return fx(() -> bar().getChildren().stream().map(node -> ((Button) node).getText()).toList());
    }

    private void page(String operation) throws Exception {
        fx(() -> { controller.navigateToModule(operation); return null; });
        settle();
    }

    /** A few turns of the window: what is asked for in one is placed in the next. */
    private void settle() throws Exception {
        for (int turn = 0; turn < 6; turn++) {
            fx(() -> { root.applyCss(); root.layout(); return null; });
            Thread.sleep(40);
        }
    }

    private static <T> T fx(Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work);
        Platform.runLater(task);
        try {
            return task.get(30, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException failed) {
            if (failed.getCause() instanceof Error error) throw error;
            throw failed;
        }
    }
}
