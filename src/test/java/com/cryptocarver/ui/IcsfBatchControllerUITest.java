package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.ExportProfile;
import com.cryptocarver.crypto.icsf.FindingCode;
import com.cryptocarver.crypto.icsf.IcsfHex;
import com.cryptocarver.crypto.icsf.IcsfTvv;
import com.cryptocarver.crypto.icsf.InventoryColumn;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.animation.PauseTransition;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Loads the ICSF batch pane in a real JavaFX runtime and drives its four views. */
@Tag("ui")
class IcsfBatchControllerUITest {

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

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static FXMLLoader load() throws Exception {
        FXMLLoader loader = UiTestFxml.loader(
                IcsfBatchControllerUITest.class.getResource("/fxml/icsf_batch.fxml"));
        assertNotNull(loader.getLocation(), "icsf_batch.fxml must be on the classpath");
        loader.load();
        return loader;
    }

    @Test
    void choosingATr31UsageAnswersTokenByTokenAndCountsThem() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            @SuppressWarnings("unchecked")
            javafx.scene.control.ComboBox<IcsfTr31Choice> usage =
                    field(loader, "icsfBatchTr31Combo", javafx.scene.control.ComboBox.class);
            javafx.scene.control.CheckBox hide =
                    field(loader, "icsfBatchTr31HideCheck", javafx.scene.control.CheckBox.class);
            TableView<?> inventory = field(loader, "icsfBatchInventoryTable", TableView.class);
            javafx.scene.control.Label count =
                    field(loader, "icsfBatchTr31CountLabel", javafx.scene.control.Label.class);

            field(loader, "icsfBatchInputArea", TextArea.class)
                    .setText(com.cryptocarver.crypto.icsf.IcsfSamples.batch(java.util.Locale.ENGLISH));
            analyse(controller);
            int all = controller.visibleInventory().size();
            assertTrue(hide.isDisabled(), "with no usage chosen there is nothing to hide");

            usage.setValue(new IcsfTr31Choice(com.cryptocarver.crypto.icsf.Tr31Usage.V1));
            assertEquals(InventoryColumn.values().length + 1, inventory.getColumns().size());
            assertEquals("Can it as V1?", inventory.getColumns().get(2).getText());
            assertTrue(count.getText().contains("1 of " + all + " tokens can"), count.getText());
            assertTrue(inventory.getColumns().get(2).getCellData(0).toString().startsWith("No: it is IMPORTER"));
            assertTrue(inventory.getColumns().get(2).getCellData(2).toString().startsWith("Yes, mode V N"));
            assertEquals(all, controller.visibleInventory().size(), "choosing hides nothing by itself");

            hide.setSelected(true);
            assertEquals(1, controller.visibleInventory().size());
            assertEquals("PINVER", controller.visibleInventory().get(0).get(InventoryColumn.KEY_TYPE));

            invoke(controller, "handleClearFilter");
            assertEquals(all, controller.visibleInventory().size());
            assertEquals(InventoryColumn.values().length, inventory.getColumns().size());
            assertEquals("", count.getText());
        });
    }

    @Test
    void thePaneLoadsWithItsFourViews() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            TitledPane pane = loader.getRoot();

            assertNotNull(loader.getController());
            assertTrue(pane.getText().contains("ICSF"));
            assertEquals(5, field(loader, "icsfBatchTabs", TabPane.class).getTabs().size());
            assertNotNull(field(loader, "icsfBatchStatisticsTable", TableView.class));
            assertNotNull(field(loader, "icsfBatchFindingsTable", TableView.class));
            assertNotNull(field(loader, "icsfBatchInventoryTable", TableView.class));
            assertNotNull(field(loader, "icsfBatchReportArea", TextArea.class));
        });
    }

    @Test
    void theInventoryTableIsBuiltFromTheModelSoItCannotDrift() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            TableView<?> inventory = field(loader, "icsfBatchInventoryTable", TableView.class);

            assertEquals(InventoryColumn.values().length, inventory.getColumns().size());
            assertEquals(20, inventory.getColumns().size());
            for (int index = 0; index < InventoryColumn.values().length; index++) {
                assertEquals(InventoryColumn.values()[index], inventory.getColumns().get(index).getUserData());
            }
        });
    }

    @Test
    void analysingABatchFillsEveryView() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();

            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);

            assertFalse(field(loader, "icsfBatchStatisticsTable", TableView.class).getItems().isEmpty());
            assertFalse(field(loader, "icsfBatchFindingsTable", TableView.class).getItems().isEmpty());
            assertEquals(4, field(loader, "icsfBatchInventoryTable", TableView.class).getItems().size());

            String report = field(loader, "icsfBatchReportArea", TextArea.class).getText();
            assertTrue(report.contains("STATISTICS"));
            assertTrue(report.contains("AUDIT FINDINGS"));
            assertTrue(report.contains("INVENTORY"));
            // The report shown on screen is the one that gets saved, notice and all.
            assertTrue(report.contains("decrypts nothing"));
        });
    }

    /** The report says when it was made, and the two that are compared can fall on either side of a second. */
    private static String withoutTime(String report) {
        return report.replaceAll("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}", "<time>");
    }

    @Test
    void openingADetailAndGoingBackKeepsTheInventoryContext() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);

            @SuppressWarnings("unchecked")
            TableView<com.cryptocarver.crypto.icsf.InventoryRow> inventory =
                    field(loader, "icsfBatchInventoryTable", TableView.class);
            TabPane tabs = field(loader, "icsfBatchTabs", TabPane.class);
            Button open = field(loader, "icsfBatchOpenDetailButton", Button.class);
            assertTrue(open.isDisabled(), "no selection, nothing to open");

            field(loader, "icsfBatchFilterField", TextField.class).setText("BYTE59");
            assertEquals(1, inventory.getItems().size());
            inventory.getSelectionModel().select(0);
            assertFalse(open.isDisabled());
            var selected = inventory.getSelectionModel().getSelectedItem();

            invoke(controller, "handleOpenDetail");
            assertSame(field(loader, "icsfBatchDetailTab", javafx.scene.control.Tab.class),
                    tabs.getSelectionModel().getSelectedItem());
            var item = controller.openDetailItem();
            assertNotNull(item);
            assertSame(selected, item.row());
            String title = field(loader, "icsfBatchDetailTitleLabel", Label.class).getText();
            assertTrue(title.startsWith("#" + item.entry().index()), title);
            assertTrue(title.contains("BYTE59.ODD"), title);
            assertEquals(withoutTime(com.cryptocarver.crypto.icsf.IcsfTokenReport.renderText(item.result(),
                            controller.report().origin(), item.entry().data(),
                            I18nService.getInstance().getLocale())).replace("\r\n", "\n"),
                    // A TextArea stores line breaks as \n on every platform, Windows included.
                    withoutTime(field(loader, "icsfBatchDetailArea", TextArea.class).getText()).replace("\r\n", "\n"));
            assertFalse(field(loader, "icsfBatchDetailSummaryTable", TableView.class).getItems().isEmpty());
            assertFalse(field(loader, "icsfBatchDetailArea", TextArea.class).isVisible(),
                    "drawn in rows, as in the page of a single token");

            invoke(controller, "handleBackToInventory");
            assertSame(field(loader, "icsfBatchInventoryTab", javafx.scene.control.Tab.class),
                    tabs.getSelectionModel().getSelectedItem());
            assertEquals("BYTE59", field(loader, "icsfBatchFilterField", TextField.class).getText());
            assertEquals(1, inventory.getItems().size());
            assertSame(selected, inventory.getSelectionModel().getSelectedItem());
        });
    }

    @Test
    void aRowThatFailedToReadShowsItsErrorInTheDetail() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);
            @SuppressWarnings("unchecked")
            TableView<com.cryptocarver.crypto.icsf.InventoryRow> inventory =
                    field(loader, "icsfBatchInventoryTable", TableView.class);
            var failed = controller.items().stream().filter(i -> i.entry().failedToRead())
                    .findFirst().orElseThrow();
            inventory.getSelectionModel().select(failed.row());
            invoke(controller, "handleOpenDetail");
            assertSame(failed, controller.openDetailItem());
            assertTrue(field(loader, "icsfBatchDetailArea", TextArea.class).getText()
                    .contains(failed.entry().error()));
            assertTrue(field(loader, "icsfBatchDetailArea", TextArea.class).isVisible(), "there are no rows to draw");
        });
    }

    @Test
    void clearEmptiesTheDetailAndANewAnalysisResetsIt() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);
            @SuppressWarnings("unchecked")
            TableView<com.cryptocarver.crypto.icsf.InventoryRow> inventory =
                    field(loader, "icsfBatchInventoryTable", TableView.class);
            inventory.getSelectionModel().select(0);
            invoke(controller, "handleOpenDetail");
            assertNotNull(controller.openDetailItem());

            analyse(controller);
            assertNull(controller.openDetailItem(), "a new report publishes a clean detail tab");
            assertTrue(field(loader, "icsfBatchDetailArea", TextArea.class).getText().isEmpty());

            inventory.getSelectionModel().select(0);
            invoke(controller, "handleOpenDetail");
            assertNotNull(controller.openDetailItem());
            invoke(controller, "handleClear");
            assertNull(controller.openDetailItem());
            assertTrue(field(loader, "icsfBatchDetailArea", TextArea.class).getText().isEmpty());
            assertTrue(field(loader, "icsfBatchDetailTitleLabel", Label.class).getText().isEmpty());
            assertTrue(field(loader, "icsfBatchOpenDetailButton", Button.class).isDisabled());
        });
    }

    @Test
    void openDetailIsDisabledWhileAnAnalysisRuns() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);
            @SuppressWarnings("unchecked")
            TableView<com.cryptocarver.crypto.icsf.InventoryRow> inventory =
                    field(loader, "icsfBatchInventoryTable", TableView.class);
            inventory.getSelectionModel().select(0);
            Button open = field(loader, "icsfBatchOpenDetailButton", Button.class);
            assertFalse(open.isDisabled());
            field(loader, "icsfBatchInputArea", TextArea.class).setText(batch(2000));
            invoke(controller, "handleAnalyze");
            assertTrue(controller.isBusy());
            assertTrue(open.isDisabled());
            invoke(controller, "handleCancel");
        });
    }

    @Test
    void theFilterNarrowsTheInventory() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);

            TableView<?> inventory = field(loader, "icsfBatchInventoryTable", TableView.class);
            assertEquals(4, inventory.getItems().size());

            field(loader, "icsfBatchFilterField", TextField.class).setText("SINGLE");
            assertTrue(inventory.getItems().size() < 4, "the filter must narrow the inventory");
            assertFalse(inventory.getItems().isEmpty());

            invoke(controller, "handleClearFilter");
            assertEquals(4, inventory.getItems().size());
        });
    }

    @Test
    void filteringByAFindingSwitchesToTheInventoryAndNarrowsIt() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);

            controller.filterByFinding(FindingCode.DES_56_BITS);

            TabPane tabs = field(loader, "icsfBatchTabs", TabPane.class);
            assertEquals("icsfBatchInventoryTab", tabs.getSelectionModel().getSelectedItem().getId());
            assertEquals("DES-56-BITS", field(loader, "icsfBatchFilterField", TextField.class).getText());
            assertEquals(1, controller.visibleInventory().size(),
                    "only the single-length DES key raises DES-56-BITS in this batch");
        });
    }

    @Test
    void selectingAFindingExplainsWhatItIsAndWhatToDo() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);

            @SuppressWarnings("unchecked")
            TableView<IcsfBatchController.FindingRow> findings =
                    field(loader, "icsfBatchFindingsTable", TableView.class);
            int row = -1;
            for (int index = 0; index < findings.getItems().size(); index++) {
                if (findings.getItems().get(index).code() == FindingCode.BYTE59_FUERA_DE_TABLA) row = index;
            }
            assertTrue(row >= 0, "the batch must raise BYTE59-FUERA-DE-TABLA");
            findings.getSelectionModel().select(row);

            String detail = field(loader, "icsfBatchFindingDetailArea", TextArea.class).getText();
            assertTrue(detail.contains("BYTE59-FUERA-DE-TABLA"));
            assertTrue(detail.contains("SUBDIVID"),
                    "the explanation must keep the point that older levels subdivided that byte");
            assertTrue(detail.contains("Tokens:"));
        });
    }

    @Test
    void doubleClickingAFindingRowFiltersTheInventory() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);

            @SuppressWarnings("unchecked")
            TableView<IcsfBatchController.FindingRow> findings =
                    field(loader, "icsfBatchFindingsTable", TableView.class);
            int row = -1;
            for (int index = 0; index < findings.getItems().size(); index++) {
                if (findings.getItems().get(index).code() == FindingCode.DES_56_BITS) row = index;
            }
            assertTrue(row >= 0);
            findings.getSelectionModel().select(row);

            // Fire the real event rather than calling the method behind it, so the
            // handler wiring itself is covered and not just the code it delegates to.
            findings.fireEvent(new javafx.scene.input.MouseEvent(
                    javafx.scene.input.MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                    javafx.scene.input.MouseButton.PRIMARY, 2,
                    false, false, false, false, true, false, false, true, false, true, null));

            assertEquals("DES-56-BITS",
                    field(loader, "icsfBatchFilterField", TextField.class).getText());
            assertEquals("icsfBatchInventoryTab",
                    field(loader, "icsfBatchTabs", TabPane.class)
                            .getSelectionModel().getSelectedItem().getId());
        });
    }

    @Test
    void theReportTabSaysWhatItIsShowing() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);

            String report = field(loader, "icsfBatchReportArea", TextArea.class).getText();
            // The screen shows the summary; the saved file may carry the detail as well,
            // and the pane states that rather than leaving it to be inferred.
            assertFalse(report.contains("FULL PER-TOKEN DETAIL"));
            assertTrue(report.contains("INVENTORY"));
        });
    }

    @Test
    void theSecurityNoticeIsPermanentAndTranslated() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            Label security = field(loader, "icsfBatchSecurityLabel", Label.class);

            I18nService.getInstance().setPreference(LanguagePreference.EN);
            assertTrue(security.getText().contains("decrypts nothing"), security.getText());
            assertTrue(security.isVisible(), "the notice must not be dismissible");

            I18nService.getInstance().setPreference(LanguagePreference.ES);
            assertTrue(security.getText().contains("no descifra nada"), security.getText());
            assertTrue(security.getText().contains("master key"));
        });
    }

    @Test
    void theInventoryHeadersFollowTheSelectedLanguage() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            TableView<?> inventory = field(loader, "icsfBatchInventoryTable", TableView.class);

            I18nService.getInstance().setPreference(LanguagePreference.ES);
            assertTrue(inventory.getColumns().stream()
                            .anyMatch(column -> "Hallazgos".equals(column.getText())),
                    "column headers must be rebuilt on a language change");

            I18nService.getInstance().setPreference(LanguagePreference.EN);
            assertTrue(inventory.getColumns().stream()
                    .anyMatch(column -> "Findings".equals(column.getText())));
        });
    }

    @Test
    void anEmptyBatchIsRefusedInlineWithoutThrowing() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();

            analyse(controller);

            assertFalse(field(loader, "icsfBatchFeedbackLabel", Label.class).getText().isBlank());
            assertTrue(controller.items().isEmpty());
        });
    }

    @Test
    void resetEmptiesEveryView() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);
            invoke(controller, "handleReset");

            assertTrue(field(loader, "icsfBatchInputArea", TextArea.class).getText().isEmpty());
            assertTrue(field(loader, "icsfBatchStatisticsTable", TableView.class).getItems().isEmpty());
            assertTrue(field(loader, "icsfBatchFindingsTable", TableView.class).getItems().isEmpty());
            assertTrue(field(loader, "icsfBatchInventoryTable", TableView.class).getItems().isEmpty());
            assertTrue(field(loader, "icsfBatchReportArea", TextArea.class).getText().isEmpty());
        });
    }

    @Test
    void theExampleBatchLoadsAndEveryEntryInItAnalyses() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();

            invoke(controller, "handleLoadSample");
            assertFalse(field(loader, "icsfBatchInputArea", TextArea.class).getText().isBlank());
            analyse(controller);

            // Labelled lines and a two-row token together: only automatic reading takes both.
            assertEquals(7, controller.items().size());
            assertTrue(controller.items().stream().allMatch(item -> item.isOk()));
            assertTrue(controller.report().findings().stream()
                    .anyMatch(finding -> finding.code() == FindingCode.BYTE59_FUERA_DE_TABLA));
        });
    }

    // --- asynchronous analysis and export -----------------------------------
    /** Starts the analysis and spins a nested event loop until it has published or failed. */
    private static void analyse(IcsfBatchController controller) throws Exception {
        invoke(controller, "handleAnalyze");
        awaitIdle(controller);
    }

    /** Waits on the FX thread without blocking it, so the task's callbacks can run. */
    private static void awaitIdle(IcsfBatchController controller) {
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

    private static void waitUntilIdle(IcsfBatchController controller) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (controller.isBusy() && System.nanoTime() < deadline) Thread.sleep(10);
        assertFalse(controller.isBusy(), "the background work did not finish");
    }

    @Test
    void theSnapshotIsWrittenInTheBackgroundAndHoldsNoToken(@TempDir Path directory) throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);
            Path target = directory.resolve("snapshot.json");
            controller.exportSnapshot(target);
            assertTrue(controller.isBusy());
            awaitIdle(controller);

            String json = Files.readString(target, StandardCharsets.UTF_8);
            var parsed = com.cryptocarver.crypto.icsf.diff.IcsfInventorySnapshots.parse(json);
            assertEquals(4, parsed.snapshot().entries().size());
            assertEquals("KEK.IMPORTER.01", parsed.snapshot().entries().get(0).id());
            assertFalse(json.toLowerCase().contains(IcsfHex.hex(
                    des("00427D0003410000", "00427D0003210000", 16, null)).toLowerCase()));
            assertTrue(field(loader, "icsfBatchFeedbackLabel", Label.class).getText()
                    .contains("inventory identifiers, not tokens"));
        });
    }

    @Test
    void analysisRunsInTheBackgroundAndPublishesWhenDone() throws Exception {
        FXMLLoader[] holder = new FXMLLoader[1];
        onFxThread(() -> {
            holder[0] = load();
            IcsfBatchController controller = holder[0].getController();
            field(holder[0], "icsfBatchInputArea", TextArea.class).setText(batch(300));
            invoke(controller, "handleAnalyze");

            assertTrue(controller.isBusy());
            assertNull(controller.report(), "nothing is published until the task finishes");
            assertTrue(field(holder[0], "icsfBatchCancelButton", Button.class).isVisible());
            assertTrue(field(holder[0], "icsfBatchProgress", javafx.scene.control.ProgressIndicator.class).isVisible());
            for (String id : List.of("icsfBatchAnalyzeButton", "icsfBatchSaveTextButton",
                    "icsfBatchSaveCsvButton", "icsfBatchClearButton", "icsfBatchResetButton")) {
                assertTrue(field(holder[0], id, Button.class).isDisabled(), id + " must be disabled while working");
            }
        });
        IcsfBatchController controller = holder[0].getController();
        waitUntilIdle(controller);
        onFxThread(() -> {
            assertEquals(300, controller.report().total());
            assertEquals(300, field(holder[0], "icsfBatchInventoryTable", TableView.class).getItems().size());
            assertFalse(field(holder[0], "icsfBatchCancelButton", Button.class).isVisible());
            assertFalse(field(holder[0], "icsfBatchAnalyzeButton", Button.class).isDisabled());
        });
    }

    @Test
    void cancellingKeepsThePreviousReportUntouched() throws Exception {
        FXMLLoader[] holder = new FXMLLoader[1];
        Object[] before = new Object[2];
        onFxThread(() -> {
            holder[0] = load();
            IcsfBatchController controller = holder[0].getController();
            field(holder[0], "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);
            before[0] = controller.report();
            before[1] = field(holder[0], "icsfBatchReportArea", TextArea.class).getText();

            field(holder[0], "icsfBatchInputArea", TextArea.class).setText(batch(2000));
            invoke(controller, "handleAnalyze");
            assertTrue(controller.isBusy());
            invoke(controller, "handleCancel");

            assertFalse(controller.isBusy());
            assertSame(before[0], controller.report());
            assertTrue(field(holder[0], "icsfBatchFeedbackLabel", Label.class).getText().contains("cancelled"));
        });
        // Give the abandoned analysis time to finish: its result must still be discarded.
        Thread.sleep(1500);
        onFxThread(() -> {
            IcsfBatchController controller = holder[0].getController();
            assertSame(before[0], controller.report());
            assertEquals(before[1], field(holder[0], "icsfBatchReportArea", TextArea.class).getText());
            assertEquals(4, field(holder[0], "icsfBatchInventoryTable", TableView.class).getItems().size());
            assertFalse(controller.isBusy());
        });
    }

    @Test
    void theFxThreadStaysResponsiveWhileFiveThousandRowsAreAnalysed() throws Exception {
        FXMLLoader[] holder = new FXMLLoader[1];
        onFxThread(() -> {
            holder[0] = load();
            field(holder[0], "icsfBatchInputArea", TextArea.class).setText(batch(5000));
            invoke(holder[0].getController(), "handleAnalyze");
        });
        IcsfBatchController controller = holder[0].getController();
        long worst = 0;
        int probes = 0;
        while (controller.isBusy() && probes < 200) {
            CountDownLatch ran = new CountDownLatch(1);
            long asked = System.nanoTime();
            Platform.runLater(ran::countDown);
            assertTrue(ran.await(5, TimeUnit.SECONDS));
            worst = Math.max(worst, System.nanoTime() - asked);
            probes++;
            Thread.sleep(20);
        }
        assertTrue(probes > 0, "the analysis finished before a single probe: batch too small to prove anything");
        assertTrue(TimeUnit.NANOSECONDS.toMillis(worst) < 500, "FX latency " + TimeUnit.NANOSECONDS.toMillis(worst) + " ms");
        waitUntilIdle(controller);
        onFxThread(() -> assertEquals(5000, controller.report().total()));
    }

    @Test
    void theShareableProfileIsTheDefaultAndALocalSaveAsksFirst() throws Exception {
        onFxThread(() -> {
            FXMLLoader loader = load();
            IcsfBatchController controller = loader.getController();
            @SuppressWarnings("unchecked")
            ComboBox<ExportProfile> combo = field(loader, "icsfBatchProfileCombo", ComboBox.class);
            assertEquals(ExportProfile.SHAREABLE_SUMMARY, combo.getValue());
            assertTrue(field(loader, "icsfBatchDetailCheck", CheckBox.class).isDisabled());

            field(loader, "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);
            combo.setValue(ExportProfile.LOCAL_DETAIL);
            assertFalse(field(loader, "icsfBatchDetailCheck", CheckBox.class).isDisabled());
            boolean[] asked = {false};
            controller.setLocalDetailConfirmation(() -> { asked[0] = true; return false; });
            invoke(controller, "handleSaveText");
            invoke(controller, "handleSaveCsv");

            assertTrue(asked[0], "a full-token file must be confirmed first");
            assertFalse(controller.isBusy(), "declining the warning must write nothing");
        });
    }

    @Test
    void exportWritesTheChosenProfileAtomically(@TempDir Path directory) throws Exception {
        FXMLLoader[] holder = new FXMLLoader[1];
        Path summary = directory.resolve("icsf-batch-summary.txt");
        Path csv = directory.resolve("icsf-batch-summary.csv");
        onFxThread(() -> {
            holder[0] = load();
            IcsfBatchController controller = holder[0].getController();
            field(holder[0], "icsfBatchInputArea", TextArea.class).setText(sampleBatch());
            analyse(controller);
            controller.export(summary, false, ExportProfile.SHAREABLE_SUMMARY, true);
            assertTrue(controller.isBusy());
            awaitIdle(controller);
            controller.export(csv, true, ExportProfile.SHAREABLE_SUMMARY, false);
            awaitIdle(controller);
        });
        String text = Files.readString(summary, StandardCharsets.UTF_8);
        assertTrue(text.startsWith("Profile: Shareable summary"));
        assertFalse(text.contains("KEK.IMPORTER.01"));
        assertFalse(new String(Files.readAllBytes(csv), StandardCharsets.UTF_8).contains("KEK.IMPORTER.01"));
        try (var files = Files.list(directory)) {
            assertEquals(2, files.count(), "no temporary file may be left behind");
        }
        String feedback = field(holder[0], "icsfBatchFeedbackLabel", Label.class).getText();
        assertTrue(feedback.contains("icsf-batch-summary.csv"), feedback);
        assertFalse(feedback.contains("in hexadecimal"), "a shareable file carries no tokens: " + feedback);
    }

    @Test
    void aFailedOrCancelledWriteLeavesNoFileBehind(@TempDir Path directory) throws Exception {
        Path target = directory.resolve("out.txt");
        Files.writeString(target, "previous");
        IcsfBatchController.writeAtomically(target, "new".getBytes(StandardCharsets.UTF_8), () -> true);
        assertEquals("previous", Files.readString(target), "a cancelled write must not touch the target");
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }

        Path missing = directory.resolve("no-such-dir").resolve("out.txt");
        assertThrows(java.io.IOException.class, () -> IcsfBatchController.writeAtomically(
                missing, new byte[]{1}, () -> false));
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }

        IcsfBatchController.writeAtomically(target, "new".getBytes(StandardCharsets.UTF_8), () -> false);
        assertEquals("new", Files.readString(target));
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
    }

    /** {@code rows} distinct, valid DES tokens, one per line, each with its own label. */
    private static String batch(int rows) {
        List<String> lines = new ArrayList<>(rows);
        for (int index = 0; index < rows; index++) {
            lines.add("ROW." + index + "|" + IcsfHex.hex(
                    des("00427D0003410000", "00427D0003210000", 16, null, index)));
        }
        return String.join("\n", lines);
    }

    // --- helpers ---------------------------------------------------------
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

    /** Four tokens covering a clean key, an odd byte 59, a 56-bit DES key and a bad line. */
    private static String sampleBatch() {
        return String.join("\n",
                "# a sample batch",
                "KEK.IMPORTER.01|" + IcsfHex.hex(des("00427D0003410000", "00427D0003210000", 16, null)),
                "BYTE59.ODD|" + IcsfHex.hex(des("00427D0003410000", "00427D0003210000", 16, 0x40)),
                "DATA.LEGACY|" + IcsfHex.hex(des(null, null, 8, null)),
                "NOT-HEX-AT-ALL");
    }

    private static byte[] des(String cvLeft, String cvRight, int keyLength, Integer byte59) {
        return des(cvLeft, cvRight, keyLength, byte59, 0);
    }

    private static byte[] des(String cvLeft, String cvRight, int keyLength, Integer byte59, int seed) {
        byte[] token = new byte[64];
        token[0] = 0x02;
        token[4] = (byte) (keyLength == 8 ? 0x00 : 0x01);
        token[6] = (byte) (cvLeft == null ? 0x80 : 0xC0);
        for (int index = 0; index < keyLength; index++) {
            int target = index < 8 ? 16 + index : 24 + (index - 8);
            token[target] = (byte) ((0x11 * (index + 1)) & 0xFF);
        }
        token[16] ^= (byte) (seed >>> 8);
        token[17] ^= (byte) seed;
        if (cvLeft != null) {
            System.arraycopy(IcsfHex.clean(cvLeft), 0, token, 32, 8);
            if (keyLength > 8) System.arraycopy(IcsfHex.clean(cvRight), 0, token, 40, 8);
        } else {
            token[59] = (byte) (keyLength == 8 ? 0x00 : 0x10);
        }
        if (byte59 != null) token[59] = byte59.byteValue();
        long tvv = IcsfTvv.compute(token);
        token[60] = (byte) ((tvv >>> 24) & 0xFF);
        token[61] = (byte) ((tvv >>> 16) & 0xFF);
        token[62] = (byte) ((tvv >>> 8) & 0xFF);
        token[63] = (byte) (tvv & 0xFF);
        return token;
    }
}
