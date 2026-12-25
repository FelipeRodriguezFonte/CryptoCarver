package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardShelfManager;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.SecretVisibilityProfile;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The menu of a result and its buttons, on pages that are loaded when they are opened. */
@Tag("ui")
class ResultMenuUITest {
    private static final int EXPAND = 0, SHELF = 1, COPY_ALL = 2, COPY = 4;

    private ModernMainController shell;
    private Parent root;
    private int mark;

    @BeforeAll
    static void startFx() {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException started) { Platform.setImplicitExit(false); }
    }

    @BeforeEach
    void open() throws Exception {
        fx(() -> {
            mark = UiTestFxml.mark();
            AppSettings.getInstance().setSecretVisibilityProfile(SecretVisibilityProfile.FULL_LAB);
            ClipboardShelfManager.getInstance().clear();
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            shell = loader.getController();
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 1300, 900));
            stage.show();
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        fx(() -> {
            AppSettings.getInstance().setSecretVisibilityProfile(SecretVisibilityProfile.FULL_LAB);
            ClipboardShelfManager.getInstance().clear();
            UiTestFxml.releaseFrom(mark);
            return null;
        });
    }

    @Test
    void everyResultAndEveryTableHasItsMenuOnceItsPageIsLoaded() throws Exception {
        List<String> without = fx(() -> {
            shell.materializeModulesForTesting();
            List<String> missing = new ArrayList<>();
            int[] cards = {0};
            MainAction.visit(root, node -> {
                if (node instanceof ResultCard card) {
                    cards[0]++;
                    card.areas().stream().filter(area -> area.getContextMenu() == null).forEach(area -> missing.add(area.getId()));
                } else if (node instanceof TableView<?> table && table.getContextMenu() == null) missing.add(table.getId());
            });
            assertTrue(cards[0] > 80, "The pages have to be loaded: " + cards[0]);
            return missing;
        });
        assertEquals(List.of(), without);
    }

    @Test
    void theMenuDoesTheSameAsTheButtonsOnAPublishedResult() throws Exception {
        TextArea area = show("Modular Arithmetic", "68656C6C6F");
        fx(() -> {
            shell.publish(OperationResult.forOperation("Modular Arithmetic").output("hello".getBytes(), OperationDetail.Classification.PUBLIC).build());
            return null;
        });
        assertEquals("68656C6C6F", copied(() -> shell.handleCopyOutput()));
        assertEquals("68656C6C6F", copied(() -> press(area, COPY_ALL)));
        assertEquals(kept(() -> shell.handleAddCurrentOutputToShelf()).getValue(), kept(() -> press(area, SHELF)).getValue());
        assertEquals("6865", copied(() -> { area.selectRange(0, 4); press(area, COPY); }));
        assertEquals("6865", kept(() -> { area.selectRange(0, 4); press(area, SHELF); }).getValue());
    }

    @Test
    void aResultThatIsShownAndNotPublishedIsKeptAndEnlargedToo() throws Exception {
        TextArea area = show("Format-Preserving Encryption", "4000001234567899");
        for (Runnable way : List.<Runnable>of(() -> shell.handleAddCurrentOutputToShelf(), () -> press(area, SHELF))) {
            ClipboardEntry entry = kept(way);
            assertNotNull(entry);
            assertEquals("4000001234567899", entry.getValue());
            assertEquals(OperationDetail.Classification.SENSITIVE, entry.getClassification(), "Nobody has said that it is public");
        }
        for (Runnable way : List.<Runnable>of(() -> shell.handleOpenExpandedResultViewer(), () -> press(area, EXPAND))) {
            assertEquals("4000001234567899", enlarged(way));
        }
    }

    @Test
    void whatTheVisibilityHidesIsNotTakenOutByTheMenu() throws Exception {
        TextArea area = show("Modular Arithmetic", "SECRET-VALUE");
        fx(() -> {
            // Details and no value: the case in which what is kept is what the page shows.
            shell.publish(OperationResult.forOperation("Modular Arithmetic").detail(OperationDetail.secretDetail("Key", "SECRET-VALUE")).build());
            return null;
        });
        assertEquals("SECRET-VALUE", kept(() -> press(area, SHELF)).getValue());
        for (SecretVisibilityProfile profile : List.of(SecretVisibilityProfile.MASKED, SecretVisibilityProfile.REDACTED)) {
            fx(() -> { AppSettings.getInstance().setSecretVisibilityProfile(profile); return null; });
            assertEquals("-", copied(() -> press(area, COPY_ALL)));
            assertEquals("-", copied(() -> { area.selectRange(0, 6); press(area, COPY); }));
            assertEquals(null, kept(() -> press(area, SHELF)));
            assertEquals(null, kept(() -> { area.selectRange(0, 6); press(area, SHELF); }));
            assertEquals(null, kept(() -> shell.handleAddCurrentOutputToShelf()));
        }
    }

    /** Opens a page as the user does and writes in its result; one that does not calculate by itself while typing. */
    private TextArea show(String page, String text) throws Exception {
        fx(() -> { shell.navigateToModule(page); return null; });
        fx(() -> null);
        return fx(() -> {
            ResultCard card = ResultCard.findShown(root.lookup("#contentContainer"));
            assertNotNull(card, page);
            card.getOutput().setText(text);
            return card.getOutput();
        });
    }

    private static void press(TextArea area, int item) {
        ContextMenu menu = area.getContextMenu();
        menu.getItems().get(item).getOnAction().handle(null);
    }

    private String copied(Runnable action) throws Exception {
        return fx(() -> {
            ClipboardContent content = new ClipboardContent();
            content.putString("-");
            Clipboard.getSystemClipboard().setContent(content);
            action.run();
            return Clipboard.getSystemClipboard().getString();
        });
    }

    /** What an action leaves first in an empty Shelf; null when it leaves nothing. */
    private ClipboardEntry kept(Runnable action) throws Exception {
        return fx(() -> {
            ClipboardShelfManager shelf = ClipboardShelfManager.getInstance();
            shelf.clear();
            action.run();
            List<ClipboardEntry> entries = List.copyOf(shelf.getEntries());
            shelf.clear();
            for (TextArea area : ResultCard.findShown(root.lookup("#contentContainer")).areas()) area.deselect();
            return entries.isEmpty() ? null : entries.get(0);
        });
    }

    private String enlarged(Runnable action) throws Exception {
        return fx(() -> {
            action.run();
            String text = null;
            for (Window window : List.copyOf(Window.getWindows())) {
                if (window == root.getScene().getWindow() || !(window instanceof Stage stage)) continue;
                if (stage.getScene().getRoot().lookup(".text-area") instanceof TextArea shown) text = shown.getText();
                stage.hide();
            }
            return text;
        });
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(60, TimeUnit.SECONDS);
    }
}
