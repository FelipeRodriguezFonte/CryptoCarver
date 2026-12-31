package com.cryptocarver.ui;

import com.cryptocarver.model.process.ProcessDefinition;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurve;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** What a connection does to the value, and where each value goes, can be read on the canvas. */
@Tag("ui")
class ProcessDesignerConnectionsClearUITest {
    @FunctionalInterface interface Check { void on(ProcessDesignerController designer, Scene scene) throws Exception; }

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
                FXMLLoader loader = UiTestFxml.loader(ProcessDesignerConnectionsClearUITest.class.getResource("/fxml/process_designer.fxml"));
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

    /** As from the list of blocks, which decides what stays selected. */
    private static ProcessDefinition.Node add(ProcessDesignerController designer, String type) throws Exception {
        var add = ProcessDesignerController.class.getDeclaredMethod("addBlock", String.class, String.class, double.class, double.class);
        var next = ProcessDesignerController.class.getDeclaredMethod("nextToEdit", ProcessDefinition.Node.class);
        add.setAccessible(true);
        next.setAccessible(true);
        ProcessDefinition.Node node = (ProcessDefinition.Node) add.invoke(designer, type, type, 300, 80);
        designer.select((ProcessDefinition.Node) next.invoke(designer, node));
        designer.redraw();
        return node;
    }

    private static String port(ProcessDesignerController designer, ProcessDefinition.Node from, ProcessDefinition.Node to) {
        return designer.connections.stream().filter(link -> link.from.equals(from.id) && link.to.equals(to.id))
                .map(link -> link.targetPort).findFirst().orElse(null);
    }

    private static void assertNothingCovered(ProcessDesignerController designer) {
        for (ProcessDefinition.Node one : designer.nodes) {
            assertTrue(one.x >= 0 && one.y >= 0, one.label);
            for (ProcessDefinition.Node other : designer.nodes) {
                boolean apart = one == other || Math.abs(one.x - other.x) >= ProcessBlockGeometry.WIDTH
                        || one.y >= other.y + ProcessBlockGeometry.height(other) || other.y >= one.y + ProcessBlockGeometry.height(one);
                assertTrue(apart, one.label + " covers " + other.label);
            }
        }
    }

    @Test void aProcessIsDrawnByAddingOneBlockAfterAnother() throws Exception {
        check((designer, scene) -> {
            designer.handleClearCanvas();
            ProcessDefinition.Node text = add(designer, "CONSOLE_INPUT");
            ProcessDefinition.Node cipher = add(designer, "ENCRYPT");
            ProcessDefinition.Node key = add(designer, "AES_KEY_GENERATE");
            ProcessDefinition.Node nonce = add(designer, "RANDOM_BYTES");
            ProcessDefinition.Node output = add(designer, "CONSOLE_OUTPUT");
            assertEquals("payload", port(designer, text, cipher));
            assertEquals("key", port(designer, key, cipher));
            assertEquals("true", cipher.configuration.get("keyFromFlow"));
            assertEquals("iv", port(designer, nonce, cipher));
            assertEquals("input", port(designer, cipher, output));
            assertTrue(key.x < cipher.x && nonce.x < cipher.x);
            assertNothingCovered(designer);
            designer.handleUndo();
            designer.handleUndo();
            assertEquals(3, designer.nodes.size());
            assertEquals(2, designer.connections.size(), "each block is one step to undo");
        });
    }

    @Test void aConnectionSaysThatItConverts() throws Exception {
        check((designer, scene) -> {
            designer.handleClearCanvas();
            ProcessDefinition.Node key = add(designer, "AES_KEY_GENERATE");
            ProcessDefinition.Node check = add(designer, "KCV");
            assertEquals("key", port(designer, key, check));
            Pane canvas = (Pane) scene.lookup("#workflowCanvas");
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            Label conversion = (Label) canvas.lookup(".process-conversion");
            assertTrue(conversion.getText().toUpperCase().endsWith("HEX"), conversion.getText());
            double middle = (key.x + ProcessBlockGeometry.WIDTH + check.x) / 2;
            assertEquals(middle, conversion.getLayoutX() + conversion.getWidth() / 2, 1);

            designer.handleLoadSha256Preset();
            assertNull(canvas.lookup(".process-conversion"), "nothing is converted when it is not needed");
        });
    }

    @Test void theBlocksGrowWithTheirInputsAndTheLinesReachThem() throws Exception {
        check((designer, scene) -> {
            designer.handleLoadAesGcmRoundTripPreset();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            assertNothingCovered(designer);
            Pane canvas = (Pane) scene.lookup("#workflowCanvas");
            for (var drawn : canvas.getChildren()) {
                if (!(drawn instanceof CubicCurve curve)) continue;
                ProcessDefinition.Connection link = (ProcessDefinition.Connection) curve.getUserData();
                Circle handle = canvas.lookupAll(".process-port").stream().map(Circle.class::cast)
                        .filter(circle -> circle.getUserData() instanceof ProcessCanvasRenderer.PortHandleData data
                                && data.node().id.equals(link.to) && data.port().name().equals(link.targetPort))
                        .findFirst().orElseThrow();
                assertEquals(handle.getBoundsInParent().getCenterY() + handle.getParent().getLayoutY(), curve.getEndY(), 0.6, link.targetPort);
            }
            for (var drawn : canvas.getChildren()) {
                if (!(drawn instanceof StackPane block)) continue;
                List<Label> ports = block.lookupAll(".process-port-name").stream().map(Label.class::cast).toList();
                Label name = (Label) block.lookup(".process-block-name");
                Label output = (Label) block.lookup(".process-block-output");
                for (Label port : ports) {
                    assertTrue(port.getBoundsInParent().getMinY() >= name.getBoundsInParent().getMaxY() - 1, port.getText() + " under the name");
                    assertTrue(port.getBoundsInParent().getMaxY() <= output.getBoundsInParent().getMinY() + 1, port.getText() + " over the output");
                }
            }
            designer.handleLoadAesCmacPreset();
            assertNothingCovered(designer);
            designer.handleTidyLayout();
            assertNothingCovered(designer);
        });
    }

    @Test void aBlockThatFitsOnlyOnOneSideKeepsNoTrace() throws Exception {
        check((designer, scene) -> {
            designer.handleClearCanvas();
            ProcessDefinition.Node key = add(designer, "AES_KEY_GENERATE");
            ProcessDefinition.Node cipher = add(designer, "ENCRYPT");
            var drop = ProcessDesignerController.class.getDeclaredMethod("dropBlock", String.class, String.class, double.class, double.class);
            drop.setAccessible(true);
            // It takes the key, but gives a report in text, and the cipher needs bytes.
            ProcessDefinition.Node report = (ProcessDefinition.Node) drop.invoke(designer, "KEY_MATERIAL_INSPECT", "Report",
                    (key.x + ProcessBlockGeometry.WIDTH + cipher.x) / 2,
                    (ProcessBlockGeometry.outputY(key) + ProcessBlockGeometry.inputY(cipher, "key")) / 2);
            assertEquals(1, designer.connections.size());
            assertEquals("key", port(designer, key, cipher));
            assertFalse(report.configuration.containsKey("keyFromFlow"));
        });
    }

    @Test void everyInputHasANameInBothLanguages() {
        I18nService i18n = I18nService.getInstance();
        var before = i18n.getPreference();
        try {
            for (var language : List.of(com.cryptocarver.model.LanguagePreference.ES, com.cryptocarver.model.LanguagePreference.EN)) {
                i18n.setPreference(language);
                for (var descriptor : com.cryptocarver.model.process.NodeCatalog.descriptors()) {
                    for (var port : ProcessBlockGeometry.ports(new ProcessDefinition.Node("a", descriptor.type(), "a", 0, 0))) {
                        assertTrue(i18n.getBundle().containsKey("module.process.port." + port.name()), descriptor.type() + " " + port.name());
                    }
                }
            }
            i18n.setPreference(com.cryptocarver.model.LanguagePreference.ES);
            assertEquals("Falta conectar la entrada «Datos» de Resumen",
                    ProcessPortNames.localize("Missing required connection to port 'payload' on node: Resumen"));
        } finally {
            i18n.setPreference(before);
        }
    }
}
