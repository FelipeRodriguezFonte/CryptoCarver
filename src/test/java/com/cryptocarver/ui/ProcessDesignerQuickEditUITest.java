package com.cryptocarver.ui;

import com.cryptocarver.model.process.ProcessDefinition;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.shape.CubicCurve;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Changing a process with few steps: blocks that connect themselves and settings that need no saving. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ProcessDesignerQuickEditUITest {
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
                FXMLLoader loader = UiTestFxml.loader(ProcessDesignerQuickEditUITest.class.getResource("/fxml/process_designer.fxml"));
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

    private static boolean linked(ProcessDesignerController designer, ProcessDefinition.Node from, ProcessDefinition.Node to) {
        return designer.connections.stream().anyMatch(link -> link.from.equals(from.id) && link.to.equals(to.id));
    }

    @Test void aBlockDroppedOnAConnectionGoesInsideItInOneStep() throws Exception {
        check((designer, scene) -> {
            ProcessDefinition.Node hash = node(designer, "HASH");
            ProcessDefinition.Node output = node(designer, "CONSOLE_OUTPUT");
            double outputX = output.x;
            ProcessDefinition.Node encode = add(designer, "dropBlock", "BASE64_ENCODE", (hash.x + 150 + output.x) / 2, hash.y + 35);
            assertTrue(linked(designer, hash, encode));
            assertTrue(linked(designer, encode, output));
            assertFalse(linked(designer, hash, output));
            assertEquals(3, designer.connections.size());
            assertTrue(encode.x >= hash.x + 150 && output.x >= encode.x + 150, "no block covers another");
            designer.handleUndo();
            assertEquals(3, designer.nodes.size());
            assertEquals(2, designer.connections.size());
            assertEquals(outputX, node(designer, "CONSOLE_OUTPUT").x);
        });
    }

    @Test void aBlockThatDoesNotFitIsAddedLooseAndSaysSo() throws Exception {
        check((designer, scene) -> {
            ProcessDefinition.Node hash = node(designer, "HASH");
            ProcessDefinition.Node output = node(designer, "CONSOLE_OUTPUT");
            // It reads Base64, and a digest is bytes.
            add(designer, "dropBlock", "BASE64_DECODE", (hash.x + 150 + output.x) / 2, hash.y + 35);
            assertEquals(4, designer.nodes.size());
            assertEquals(2, designer.connections.size());
            assertTrue(linked(designer, hash, output));
            assertFalse(((TextArea) scene.lookup("#executionOutputArea")).getText().isBlank());
        });
    }

    @Test void aBlockAddedWithAnotherSelectedIsConnectedToIt() throws Exception {
        check((designer, scene) -> {
            ProcessDefinition.Node hash = node(designer, "HASH");
            designer.selectedNodeIds.clear();
            designer.select(hash);
            ProcessDefinition.Node encode = add(designer, "addBlock", "BASE64_ENCODE", 60, 80);
            ProcessDefinition.Node shown = add(designer, "addBlock", "CONSOLE_OUTPUT", 60, 80);
            assertTrue(linked(designer, hash, encode));
            assertTrue(linked(designer, encode, shown));
            assertTrue(shown.x > encode.x);
            add(designer, "addBlock", "HASH", 60, 80);
            assertEquals(4, designer.connections.size(), "nothing follows an output");
        });
    }

    @Test void aSettingIsAppliedAsItIsChangedAndTheInspectorSaysWhatFlows() throws Exception {
        check((designer, scene) -> {
            designer.selectedNodeIds.clear();
            ProcessDefinition.Node output = node(designer, "CONSOLE_OUTPUT");
            designer.select(output);
            String before = ((Label) scene.lookup("#outputContractLabel")).getText();
            assertEquals(((Label) scene.lookup("#inputContractLabel")).getText().split(": ")[1], before.split(": ")[1]);
            @SuppressWarnings("unchecked") ComboBox<String> format = (ComboBox<String>) designer.getInspectorControl("outputFormat");
            format.setValue("BASE64");
            assertEquals("BASE64", output.configuration.get("outputFormat"));
            String after = ((Label) scene.lookup("#outputContractLabel")).getText();
            assertTrue(after.toUpperCase().endsWith("BASE64"), after);
            assertNull(scene.lookup("#saveNodeSettingsButton"));
            designer.handleUndo();
            assertEquals("AUTO", node(designer, "CONSOLE_OUTPUT").configuration.get("outputFormat"));
        });
    }

    @Test void whatIsTypedIsOneStepToUndo() throws Exception {
        check((designer, scene) -> {
            ProcessDefinition.Node input = node(designer, "CONSOLE_INPUT");
            designer.selectedNodeIds.clear();
            designer.select(input);
            TextArea value = (TextArea) designer.getInspectorControl("value");
            value.setText("a");
            value.setText("ab");
            ((TextField) scene.lookup("#nodeNameField")).setText("My text");
            assertEquals("ab", input.configuration.get("value"));
            assertEquals("My text", input.label);
            designer.handleUndo();
            ProcessDefinition.Node undone = node(designer, "CONSOLE_INPUT");
            assertEquals("", undone.configuration.getOrDefault("value", ""));
            assertNotEquals("My text", undone.label);
            designer.handleRedo();
            assertEquals("ab", node(designer, "CONSOLE_INPUT").configuration.get("value"));
        });
    }

    @Test void onlyAConnectionUnderThePointerTakesTheBlock() throws Exception {
        check((designer, scene) -> {
            var canvas = (javafx.scene.layout.Pane) scene.lookup("#workflowCanvas");
            ProcessCanvasRenderer renderer = new ProcessCanvasRenderer();
            ProcessDefinition.Node hash = node(designer, "HASH");
            var link = renderer.connectionAt(canvas, hash.x + 190, hash.y + 40);
            assertNotNull(link);
            assertEquals(hash.id, link.from);
            assertNull(renderer.connectionAt(canvas, hash.x + 190, hash.y + 300));
            renderer.markDropTarget(canvas, link, null);
            assertEquals(1, canvas.getChildren().stream().filter(CubicCurve.class::isInstance)
                    .filter(curve -> curve.getStyleClass().contains("active")).count());
        });
    }
}
