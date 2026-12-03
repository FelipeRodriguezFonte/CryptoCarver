package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.ExportProfile;
import com.cryptocarver.crypto.icsf.diff.DiffKind;
import com.cryptocarver.crypto.icsf.diff.IcsfInventorySnapshots;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff.DiffEntry;
import com.cryptocarver.crypto.icsf.diff.InventoryFixtures;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Drives the inventory comparison pane in a real JavaFX runtime. */
@Tag("ui")
class IcsfInventoryCompareControllerUITest {

    private static final String MARKER = "INV-SECRET-MARKER-";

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

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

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
        assertTrue(latch.await(60, TimeUnit.SECONDS), "FX action timed out");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static FXMLLoader load() throws Exception {
        FXMLLoader loader = UiTestFxml.loader(
                IcsfInventoryCompareControllerUITest.class.getResource("/fxml/icsf_compare.fxml"));
        assertNotNull(loader.getLocation(), "icsf_compare.fxml must be on the classpath");
        loader.load();
        return loader;
    }

    private static <T> T field(FXMLLoader loader, String id, Class<T> type) {
        Object node = loader.getNamespace().get(id);
        assertNotNull(node, "missing fx:id " + id);
        return type.cast(node);
    }

    private static void invoke(Object target, String method) throws Exception {
        var handle = target.getClass().getDeclaredMethod(method);
        handle.setAccessible(true);
        handle.invoke(target);
    }

    /** Spins a nested event loop until the background work has published. */
    private static void awaitIdle(IcsfInventoryCompareController controller) {
        if (!controller.isBusy()) return;
        Object key = new Object();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        PauseTransition poll = new PauseTransition(javafx.util.Duration.millis(10));
        poll.setOnFinished(event -> {
            if (!controller.isBusy() || System.nanoTime() > deadline) {
                Platform.exitNestedEventLoop(key, null);
            } else {
                poll.playFromStart();
            }
        });
        poll.play();
        Platform.enterNestedEventLoop(key);
    }

    private static Path write(Path directory, String name, String json) throws Exception {
        Path file = directory.resolve(name);
        Files.writeString(file, json, StandardCharsets.UTF_8);
        return file;
    }

    private static void loadBoth(IcsfInventoryCompareController controller, Path directory) throws Exception {
        Path before = write(directory, "before.json",
                IcsfInventorySnapshots.toJson(InventoryFixtures.before(MARKER)));
        Path after = write(directory, "after.json",
                IcsfInventorySnapshots.toJson(InventoryFixtures.after(MARKER)));
        controller.loadSnapshot(IcsfInventoryCompareController.Side.BEFORE, before);
        awaitIdle(controller);
        controller.loadSnapshot(IcsfInventoryCompareController.Side.AFTER, after);
        awaitIdle(controller);
        invoke(controller, "handleCompare");
        awaitIdle(controller);
    }

    @Test
    void thePaneLoadsAndStartsEmpty() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            TitledPane pane = loader.getRoot();
            assertTrue(pane.getText().contains("Inventory Comparison"));
            IcsfInventoryCompareController controller = loader.getController();
            assertNull(controller.diff());
            assertTrue(field(loader, "icsfCompareBeforeLabel", Label.class).getText().contains("Nothing"));
            assertEquals(ExportProfile.SHAREABLE_SUMMARY,
                    field(loader, "icsfCompareProfileCombo", ComboBox.class).getValue(),
                    "the shareable summary is the default profile");
        });
    }

    @Test
    void comparingTwoSnapshotsFromFilesFillsTheSummaryTheTableAndTheDetail(@TempDir Path directory)
            throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfInventoryCompareController controller = loader.getController();
            loadBoth(controller, directory);

            assertNotNull(controller.diff());
            assertEquals(1, controller.diff().count(DiffKind.ADDED));
            assertEquals(1, controller.diff().count(DiffKind.REMOVED));
            assertEquals(3, controller.diff().count(DiffKind.CHANGED));
            assertTrue(field(loader, "icsfCompareBeforeLabel", Label.class).getText().contains("23"));
            assertTrue(field(loader, "icsfCompareAfterLabel", Label.class).getText().contains("24"));
            assertTrue(field(loader, "icsfCompareSummaryLabel", Label.class).getText().contains("Added: 1"));
            assertEquals(controller.diff().entries().size(), controller.visibleRows().size());

            // Filter by category.
            ComboBox<?> filter = field(loader, "icsfCompareKindCombo", ComboBox.class);
            assertEquals(DiffKind.values().length + 1, filter.getItems().size());
            @SuppressWarnings("unchecked") ComboBox<Object> raw = (ComboBox<Object>) filter;
            raw.setValue(raw.getItems().get(1 + DiffKind.CHANGED.ordinal()));
            assertEquals(3, controller.visibleRows().size());
            assertTrue(controller.visibleRows().stream().allMatch(row -> row.kind() == DiffKind.CHANGED));
            raw.setValue(raw.getItems().get(1 + DiffKind.ADDED.ordinal()));
            assertEquals(1, controller.visibleRows().size());
            raw.setValue(raw.getItems().get(0));
            assertEquals(controller.diff().entries().size(), controller.visibleRows().size());

            // The detail of the selected row: before and after of what changed.
            raw.setValue(raw.getItems().get(1 + DiffKind.CHANGED.ordinal()));
            @SuppressWarnings("unchecked")
            TableView<DiffEntry> table = field(loader, "icsfCompareTable", TableView.class);
            TextArea detail = field(loader, "icsfCompareDetailArea", TextArea.class);
            int target = -1;
            for (int index = 0; index < table.getItems().size(); index++) {
                if (table.getItems().get(index).id().equals(MARKER + "07")) target = index;
            }
            assertTrue(target >= 0);
            table.getSelectionModel().select(target);
            assertTrue(detail.getText().contains(MARKER + "07"), detail.getText());
            assertTrue(detail.getText().contains("Key type"), detail.getText());
            assertTrue(detail.getText().contains("→"), detail.getText());
            assertTrue(detail.getText().contains("Priority"), detail.getText());

            // Duplicate and unreadable entries raise warnings.
            ListView<?> warnings = field(loader, "icsfCompareWarningsList", ListView.class);
            assertFalse(warnings.getItems().isEmpty());
        });
    }

    @Test
    void theShareableSummaryIsWrittenWithoutIdsAndAtomically(@TempDir Path directory) throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfInventoryCompareController controller = loader.getController();
            loadBoth(controller, directory);

            Path text = directory.resolve("summary.txt");
            controller.export(text, false, ExportProfile.SHAREABLE_SUMMARY);
            assertTrue(controller.isBusy() || Files.exists(text));
            awaitIdle(controller);
            Path csv = directory.resolve("summary.csv");
            controller.export(csv, true, ExportProfile.SHAREABLE_SUMMARY);
            awaitIdle(controller);

            String writtenText = Files.readString(text, StandardCharsets.UTF_8);
            String writtenCsv = Files.readString(csv, StandardCharsets.UTF_8);
            assertTrue(writtenText.contains("Profile: Shareable summary"), writtenText);
            assertFalse(writtenText.contains("INV-SECRET"));
            assertFalse(writtenCsv.contains("INV-SECRET"));
            assertTrue(writtenCsv.contains("CATEGORY;ADDED;1;"));
            try (var files = Files.list(directory)) {
                assertTrue(files.noneMatch(path -> path.getFileName().toString().endsWith(".tmp")),
                        "no temporary file left behind");
            }

            Path detail = directory.resolve("detail.txt");
            controller.export(detail, false, ExportProfile.LOCAL_DETAIL);
            awaitIdle(controller);
            assertTrue(Files.readString(detail, StandardCharsets.UTF_8).contains(MARKER + "24"));
        });
    }

    @Test
    void aSnapshotOfAnotherVersionIsRefusedAndTheResultStaysEmpty(@TempDir Path directory) throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfInventoryCompareController controller = loader.getController();
            String json = IcsfInventorySnapshots.toJson(InventoryFixtures.before(MARKER))
                    .replace("\"schemaVersion\": 1", "\"schemaVersion\": 2");
            controller.loadSnapshot(IcsfInventoryCompareController.Side.BEFORE,
                    write(directory, "v2.json", json));
            awaitIdle(controller);
            Label feedback = field(loader, "icsfCompareFeedbackLabel", Label.class);
            assertTrue(feedback.getText().contains("version 2"), feedback.getText());
            assertTrue(feedback.getStyleClass().contains("error-text"));
            assertTrue(field(loader, "icsfCompareBeforeLabel", Label.class).getText().contains("Nothing"));

            invoke(controller, "handleCompare");
            assertNull(controller.diff(), "comparing needs both sides");
        });
    }

    @Test
    void useCurrentBatchReadsTheBatchPanesReport() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfInventoryCompareController controller = loader.getController();
            invoke(controller, "handleBatchBefore");
            assertTrue(field(loader, "icsfCompareFeedbackLabel", Label.class).getStyleClass()
                    .contains("error-text"), "no batch yet");

            controller.setBatchReportSupplier(() ->
                    InventoryFixtures.analyse(InventoryFixtures.beforeLines(MARKER)));
            invoke(controller, "handleBatchBefore");
            invoke(controller, "handleBatchAfter");
            assertTrue(field(loader, "icsfCompareBeforeLabel", Label.class).getText().contains("23"));
            invoke(controller, "handleCompare");
            awaitIdle(controller);
            assertEquals(23, controller.diff().count(DiffKind.UNCHANGED));
        });
    }
}
