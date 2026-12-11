package com.cryptocarver.ui;

import com.cryptocarver.model.HistoryCommand;
import com.cryptocarver.model.HistoryCommandPolicy;
import com.cryptocarver.model.HistoryManager;
import com.cryptocarver.model.OperationDetail;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** The History view's Edit Label action: enablement, renaming, search and persistence. */
@Tag("ui")
class HistoryEditLabelUITest {
    @TempDir Path tempDir;

    @BeforeAll
    static void startToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyRunning) {
            latch.countDown();
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX toolkit failed to start");
    }

    private interface ThrowingRunnable { void run() throws Exception; }

    private static void onFxThread(ThrowingRunnable action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable throwable) {
                failure.set(throwable);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(20, TimeUnit.SECONDS), "FX action timed out");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(FXMLLoader loader, String id) {
        return (T) loader.getNamespace().get(id);
    }

    private static HistoryCommand entry(String label) {
        return HistoryCommandPolicy.create("ICSF Token Analysis",
                List.of(OperationDetail.publicDetail(HistoryCommandPolicy.LABEL_DETAIL, label)),
                Map.of(), null, null, null, ignored -> false);
    }

    @Test
    void renamingTheSelectedEntryUpdatesTheListTheSearchAndTheSavedHistory() throws Exception {
        Path file = tempDir.resolve("history.json");
        onFxThread(() -> {
            FXMLLoader loader = UiTestFxml.loader(HistoryEditLabelUITest.class.getResource("/fxml/history.fxml"));
            loader.load();
            HistoryController controller = loader.getController();
            HistoryManager manager = new HistoryManager(file);
            HistoryCommand first = entry("AUTO A");
            HistoryCommand second = entry("AUTO B");
            manager.addHistoryItem(first);
            manager.addHistoryItem(second);
            controller.setHistoryManager(manager);

            TableView<HistoryCommand> table = field(loader, "historyTable");
            Button edit = field(loader, "editLabelBtn");
            table.getSelectionModel().clearSelection();
            assertTrue(edit.isDisable(), "nothing selected");
            table.getSelectionModel().selectAll();
            assertTrue(edit.isDisable(), "two selected");
            table.getSelectionModel().clearSelection();
            table.getSelectionModel().select(first);
            assertFalse(edit.isDisable());

            controller.applyLabel(first, "CKDS PROD ZPK");
            assertEquals("ICSF Token Analysis — CKDS PROD ZPK",
                    table.getColumns().get(1).getCellData(first));
            assertEquals(first, table.getSelectionModel().getSelectedItem(), "selection is kept");

            TextField filter = field(loader, "historyFilterField");
            filter.setText("prod zpk");
            assertEquals(List.of(first), table.getItems());
            filter.clear();
        });
        assertEquals("CKDS PROD ZPK", new HistoryManager(file).getHistoryItems().stream()
                .filter(item -> item.getLabel() != null && item.getLabel().contains("PROD"))
                .findFirst().orElseThrow().getLabel());
    }

    @Test
    void deletingTheSelectedEntriesRemovesOnlyThoseAndSaves() throws Exception {
        Path file = tempDir.resolve("history-delete.json");
        onFxThread(() -> {
            FXMLLoader loader = UiTestFxml.loader(HistoryEditLabelUITest.class.getResource("/fxml/history.fxml"));
            loader.load();
            HistoryController controller = loader.getController();
            HistoryManager manager = new HistoryManager(file);
            HistoryCommand keep = entry("KEEP");
            HistoryCommand dropA = entry("DROP A");
            HistoryCommand dropB = entry("DROP B");
            manager.addHistoryItem(keep);
            manager.addHistoryItem(dropA);
            manager.addHistoryItem(dropB);
            controller.setHistoryManager(manager);

            TableView<HistoryCommand> table = field(loader, "historyTable");
            Button delete = field(loader, "deleteSelectedBtn");
            table.getSelectionModel().clearSelection();
            assertTrue(delete.isDisable(), "nothing selected");
            table.getSelectionModel().select(dropA);
            table.getSelectionModel().select(dropB);
            assertFalse(delete.isDisable());

            controller.deleteEntries(List.copyOf(table.getSelectionModel().getSelectedItems()));
            assertEquals(List.of(keep), table.getItems());
        });
        List<HistoryCommand> saved = new HistoryManager(file).getHistoryItems();
        assertEquals(1, saved.size());
        assertEquals("KEEP", saved.get(0).getLabel());
    }
}
