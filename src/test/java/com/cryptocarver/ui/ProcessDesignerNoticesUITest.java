package com.cryptocarver.ui;

import com.cryptocarver.model.process.ProcessDefinition;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TitledPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** A process that cannot run says which blocks stop it, marks them and asks before replacing a file. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ProcessDesignerNoticesUITest {
    private interface Check { void on(ProcessDesignerController designer, Scene scene) throws Exception; }

    @BeforeAll static void startJavaFx() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException running) {
            started.countDown();
        }
        assertTrue(started.await(15, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    private static void check(Check check) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Throwable[] failure = new Throwable[1];
        Platform.runLater(() -> {
            Stage stage = new Stage();
            try {
                FXMLLoader loader = UiTestFxml.loader(ProcessDesignerNoticesUITest.class.getResource("/fxml/process_designer.fxml"));
                TitledPane root = loader.load();
                Scene scene = new Scene(root, 1300, 800);
                stage.setScene(scene);
                stage.show();
                root.applyCss();
                root.layout();
                check.on(loader.getController(), scene);
            } catch (Throwable problem) {
                failure[0] = problem;
            } finally {
                stage.close();
                done.countDown();
            }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS), "timed out on the FX thread");
        if (failure[0] != null) throw new AssertionError(failure[0]);
    }

    private static ProcessDefinition.Node add(ProcessDesignerController designer, String method, String type, double x, double y) throws Exception {
        var found = ProcessDesignerController.class.getDeclaredMethod(method, String.class, String.class, double.class, double.class);
        found.setAccessible(true);
        try {
            ProcessDefinition.Node node = (ProcessDefinition.Node) found.invoke(designer, type, type, x, y);
            designer.select(node);
            return node;
        } catch (InvocationTargetException wrapped) {
            throw new AssertionError(wrapped.getCause());
        }
    }

    private static ProcessDefinition.Node node(ProcessDesignerController designer, String type) {
        return designer.nodes.stream().filter(node -> node.type.equals(type)).findFirst().orElseThrow();
    }

    private static void write(ProcessDesignerController designer, String setting, String value) {
        ((TextInputControl) designer.getInspectorControl(setting)).setText(value);
    }

    private static String output(Scene scene) { return ((TextArea) scene.lookup("#executionOutputArea")).getText(); }

    private static int marked(Scene scene) { return scene.getRoot().lookupAll(".process-block.problem").size(); }

    @Test void aProcessThatCannotRunOpensTheBlockAndForgetsItOnceItIsRight() throws Exception {
        check((designer, scene) -> {
            designer.handleClearCanvas();
            add(designer, "addBlock", "CONSOLE_INPUT", 60, 80);
            ProcessDefinition.Node cipher = add(designer, "addBlock", "ENCRYPT", 300, 80);
            ProcessDefinition.Node shown = add(designer, "addBlock", "CONSOLE_OUTPUT", 500, 80);
            ProcessDefinition.Node loose = add(designer, "addNode", "HASH", 500, 300);
            cipher.label = "Cipher";
            assertEquals(0, marked(scene), "a block just added is not a mistake");

            designer.handleRunProcess();
            assertEquals(2, marked(scene));
            assertEquals(java.util.Set.of(cipher.id), designer.selectedNodeIds, "the first block to correct is open");
            Label problem = (Label) scene.lookup("#nodeProblemLabel");
            assertTrue(problem.isVisible());
            assertTrue(output(scene).contains("Cipher: " + problem.getText()), output(scene));
            assertFalse(output(scene).contains(cipher.id));

            ((PasswordField) designer.getInspectorControl("key")).setText("00112233445566778899AABBCCDDEEFF");
            assertFalse(problem.isVisible());
            assertEquals(1, marked(scene), "the loose block is still there");
            designer.selectNodeById(loose.id);
            designer.handleDeleteSelected();
            assertEquals(0, marked(scene));
            assertNotNull(shown);
        });
    }

    @Test void theSimulationCountsWhatIsIncomplete() throws Exception {
        check((designer, scene) -> {
            ProcessDefinition.Node loose = add(designer, "addNode", "FILE_OUTPUT", 500, 300);
            designer.handleDryRunProcess();
            String status = ((Label) scene.lookup("#processStatusLabel")).getText();
            assertEquals(com.cryptocarver.service.I18nService.getInstance().text("module.process.drySummary", 3, 1, 0), status);
            assertEquals(1, marked(scene));
            assertFalse(output(scene).contains(loose.id));
        });
    }

    @Test void aFileIsOnlyReplacedWithAYes() throws Exception {
        Path file = Files.writeString(Files.createTempFile("process", ".txt"), "old");
        try {
            CountDownLatch finished = new CountDownLatch(1);
            check((designer, scene) -> {
                designer.handleClearCanvas();
                add(designer, "addBlock", "CONSOLE_INPUT", 60, 80);
            write(designer, "value", "new");
                add(designer, "addBlock", "FILE_OUTPUT", 300, 80);
            write(designer, "path", file.toString());
                designer.selectedNodeIds.clear();
                designer.select(node(designer, "CONSOLE_INPUT"));
                List<File> asked = new ArrayList<>();
                designer.onExecutionFinished = finished::countDown;
                designer.confirmOverwrite = files -> { asked.addAll(files); return false; };
                designer.handleRunProcess();
                assertEquals(List.of(file.toFile()), asked);
                assertEquals("old", Files.readString(file));
                assertEquals(1, finished.getCount(), "nothing has run");
                designer.confirmOverwrite = files -> true;
                designer.handleRunProcess();
            });
            assertTrue(finished.await(20, TimeUnit.SECONDS));
            assertEquals("new", Files.readString(file));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test void aFailureWhileRunningIsMarkedInItsBlock() throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        ProcessDesignerController[] kept = new ProcessDesignerController[1];
        Scene[] keptScene = new Scene[1];
        check((designer, scene) -> {
            designer.handleClearCanvas();
            add(designer, "addBlock", "CONSOLE_INPUT", 60, 80);
            write(designer, "value", "zz");
            add(designer, "addBlock", "HEX_DECODE", 300, 80);
            add(designer, "addBlock", "CONSOLE_OUTPUT", 500, 80);
            kept[0] = designer;
            keptScene[0] = scene;
            designer.onExecutionFinished = finished::countDown;
            designer.handleRunProcess();
        });
        assertTrue(finished.await(20, TimeUnit.SECONDS));
        check((other, scene) -> {
            assertEquals(1, marked(keptScene[0]));
            assertTrue(((Label) keptScene[0].lookup("#processStatusLabel")).getText().contains("HEX_DECODE"), output(keptScene[0]));
            assertTrue(output(keptScene[0]).lines().findFirst().orElse("").contains("HEX_DECODE"));
            assertEquals(List.of("SUCCESS", "ERROR", "SKIPPED"),
                    kept[0].executionStatusTable.getItems().stream().map(ProcessExecutionRow::getStatus).toList());
            add(kept[0], "addNode", "HASH", 60, 300);
            kept[0].handleUndo();
            kept[0].handleClearCanvas();
            assertEquals(0, marked(keptScene[0]));
        });
    }

    @Test void aPresetLeavesNothingOfTheRunBefore() throws Exception {
        check((designer, scene) -> {
            designer.handleDryRunProcess();
            assertFalse(designer.executionStatusTable.getItems().isEmpty());
            designer.handleLoadAesGcmRoundTripPreset();
            assertTrue(designer.executionStatusTable.getItems().isEmpty());
            assertFalse(output(scene).contains("{0}"), output(scene));
            assertEquals("Hello, CryptoForge", ((TextInputControl) designer.getInspectorControl("value")).getText());
            assertTrue(output(scene).contains(designer.toDefinition().name));
        });
    }
}
