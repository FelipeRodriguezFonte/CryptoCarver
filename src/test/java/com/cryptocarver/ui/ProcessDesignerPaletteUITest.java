package com.cryptocarver.ui;

import com.cryptocarver.model.process.NodeCatalog;
import com.cryptocarver.model.process.ProcessDefinition;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
public class ProcessDesignerPaletteUITest {

    private static boolean jfxIsSetup;

    @BeforeAll
    static void initJFX() {
        if (!jfxIsSetup) {
            try {
                CountDownLatch latch = new CountDownLatch(1);
                Platform.startup(() -> {
                    Platform.setImplicitExit(false);
                    latch.countDown();
                });
                try {
                    latch.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {}
            } catch (Throwable ignored) {
                try {
                    Platform.setImplicitExit(false);
                } catch (Throwable ignored2) {}
            }
            jfxIsSetup = true;
        }
    }

    private void runAndWait(Runnable action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        if (!latch.await(10, TimeUnit.SECONDS)) {
            fail("UI test timed out waiting for FX thread");
        }
        if (error[0] != null) {
            if (error[0] instanceof Exception e) throw e;
            throw new RuntimeException(error[0]);
        }
    }

    @Test
    void testPaletteSearchAndDoubleClickAdd() throws Exception {
        runAndWait(() -> {
            try {
                FXMLLoader loader = UiTestFxml.loader(getClass().getResource("/fxml/process_designer.fxml"));
                TitledPane root = loader.load();
                ProcessDesignerController controller = loader.getController();

                Scene scene = new Scene(root, 1000, 700);
                Stage stage = new Stage();
                stage.setScene(scene);
                stage.show();
                root.applyCss();
                root.layout();

                VBox paletteContainer = (VBox) scene.lookup("#paletteItemsContainer");
                assertNotNull(paletteContainer, "paletteItemsContainer must be present in FXML");

                // Count items (excluding category headers)
                List<Node> itemNodes = paletteContainer.getChildren().stream()
                        .filter(n -> n instanceof javafx.scene.layout.HBox)
                        .toList();

                assertEquals(NodeCatalog.categories().stream().mapToInt(category -> ProcessPaletteCoordinator.offered(category).size()).sum(),
                        itemNodes.size(), "the palette has a card for each block of the catalogue");

                // Test palette filtering
                TextField searchField = (TextField) scene.lookup("#paletteSearchField");
                assertNotNull(searchField, "paletteSearchField must be present");

                searchField.setText("Hash");
                List<Node> filtered = paletteContainer.getChildren().stream()
                        .filter(n -> n instanceof javafx.scene.layout.HBox)
                        .toList();
                assertTrue(filtered.size() >= 1, "Searching 'Hash' must return at least 1 result");
                assertTrue(filtered.size() < itemNodes.size(), "Filtering must reduce item count");

                // Clear filter and test double-click addition
                searchField.setText("");
                controller.handleClearCanvas();
                assertEquals(0, controller.toDefinition().nodes.size());

                Node firstItem = paletteContainer.getChildren().stream()
                        .filter(n -> n instanceof javafx.scene.layout.HBox)
                        .findFirst()
                        .orElse(null);
                assertNotNull(firstItem);

                MouseEvent dblClick = new MouseEvent(
                        MouseEvent.MOUSE_CLICKED,
                        0, 0, 10, 10,
                        MouseButton.PRIMARY, 2,
                        false, false, false, false,
                        true, false, false, false, false, false, null
                );
                firstItem.fireEvent(dblClick);

                ProcessDefinition def = controller.toDefinition();
                assertEquals(1, def.nodes.size(), "Double click on palette item must add node to canvas");

                stage.close();
            } catch (Exception e) {
                fail("Palette UI test failed: " + e.getMessage());
            }
        });
    }

    /** One stop of the Tab key, and the arrows inside. */
    @Test
    void theKeyboardGoesThroughTheListAndAddsBlocks() throws Exception {
        runAndWait(() -> {
            Stage stage = new Stage();
            try {
                FXMLLoader loader = UiTestFxml.loader(getClass().getResource("/fxml/process_designer.fxml"));
                TitledPane root = loader.load();
                ProcessDesignerController controller = loader.getController();
                Scene scene = new Scene(root, 1000, 700);
                stage.setScene(scene);
                stage.show();
                root.applyCss();
                root.layout();
                controller.handleClearCanvas();
                TextField search = (TextField) scene.lookup("#paletteSearchField");
                VBox palette = (VBox) scene.lookup("#paletteItemsContainer");
                List<Node> blocks = palette.getChildren().stream().filter(javafx.scene.layout.HBox.class::isInstance).toList();

                assertEquals(List.of(0), java.util.stream.IntStream.range(0, blocks.size()).filter(at -> blocks.get(at).isFocusTraversable()).boxed().toList(), () -> "" + scene.getFocusOwner());
                search.requestFocus();
                press(search, KeyCode.DOWN);
                assertSame(blocks.get(0), scene.getFocusOwner());
                press(blocks.get(0), KeyCode.DOWN);
                assertSame(blocks.get(1), scene.getFocusOwner());
                assertEquals(List.of(blocks.get(1)), blocks.stream().filter(Node::isFocusTraversable).toList());

                press(blocks.get(1), KeyCode.ENTER);
                press(blocks.get(1), KeyCode.SPACE);
                assertEquals(2, controller.toDefinition().nodes.size());
                assertSame(blocks.get(1), scene.getFocusOwner(), "it stays in the list, to add more");

                press(blocks.get(1), KeyCode.END);
                Node last = blocks.get(blocks.size() - 1);
                assertSame(last, scene.getFocusOwner());
                root.layout();
                javafx.scene.control.ScrollPane list = null;
                for (Node up = palette; up != null && list == null; up = up.getParent()) if (up instanceof javafx.scene.control.ScrollPane pane) list = pane;
                assertNotNull(list);
                assertEquals(1, list.getVvalue(), 0.02, "the last one is on screen");
                press(last, KeyCode.DOWN);
                assertSame(last, scene.getFocusOwner());
                press(last, KeyCode.HOME);
                assertSame(blocks.get(0), scene.getFocusOwner());
                assertEquals(0, list.getVvalue(), 0.001);
                press(blocks.get(0), KeyCode.UP);
                assertSame(search, scene.getFocusOwner());

                blocks.get(2).executeAccessibleAction(AccessibleAction.FIRE);
                assertEquals(3, controller.toDefinition().nodes.size());
                assertEquals(AccessibleRole.BUTTON, blocks.get(2).getAccessibleRole());
                assertFalse(blocks.get(2).getAccessibleText().isBlank());
            } catch (java.io.IOException failed) {
                throw new java.io.UncheckedIOException(failed);
            } finally {
                stage.close();
            }
        });
    }

    private static void press(Node node, KeyCode code) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    /** What goes in and comes out of the chosen block is information, not decoration. */
    @Test
    void whatABlockTakesAndReturnsCanBeReadInEveryLightTheme() throws Exception {
        runAndWait(() -> {
            Stage stage = new Stage();
            try {
                FXMLLoader loader = UiTestFxml.loader(getClass().getResource("/fxml/process_designer.fxml"));
                TitledPane root = loader.load();
                Scene scene = new Scene(root, 1000, 700);
                stage.setScene(scene);
                stage.show();
                for (String theme : List.of("", "theme-light", "theme-sky", "theme-latte", "theme-dawn", "theme-aubergine", "theme-dark")) {
                    scene.getStylesheets().setAll(getClass().getResource("/css/styles.css").toExternalForm());
                    if (!theme.isEmpty()) scene.getStylesheets().add(getClass().getResource("/css/" + theme + ".css").toExternalForm());
                    for (String id : List.of("#inputContractLabel", "#outputContractLabel")) {
                        javafx.scene.control.Label label = (javafx.scene.control.Label) scene.lookup(id);
                        label.setVisible(true);
                        label.setManaged(true);
                        label.setText("Hexadecimal");
                        root.applyCss();
                        root.layout();
                        double contrast = contrast((Color) label.getTextFill(), behind(label));
                        assertTrue(contrast >= 4.5, theme + " " + id + " " + contrast);
                    }
                }
            } catch (java.io.IOException failed) {
                throw new java.io.UncheckedIOException(failed);
            } finally {
                stage.close();
            }
        });
    }

    private static Color behind(Node node) {
        for (Node up = node.getParent(); up != null; up = up.getParent()) {
            if (!(up instanceof javafx.scene.layout.Region region) || region.getBackground() == null) continue;
            var fills = region.getBackground().getFills();
            if (!fills.isEmpty() && fills.get(fills.size() - 1).getFill() instanceof Color color && color.isOpaque()) return color;
        }
        return Color.WHITE;
    }

    private static double contrast(Color one, Color other) {
        double a = luminance(one), b = luminance(other);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(Color color) {
        return 0.2126 * linear(color.getRed()) + 0.7152 * linear(color.getGreen()) + 0.0722 * linear(color.getBlue());
    }

    private static double linear(double part) { return part <= 0.04045 ? part / 12.92 : Math.pow((part + 0.055) / 1.055, 2.4); }
}
