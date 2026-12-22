package com.cryptocarver.ui;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TitledPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Navigating to a pane Keys includes rather than owns must put it in front of the user.
 *
 * <p>PKCS#11 Profiles and the two ICSF / CCA panes are siblings that follow the symmetric
 * accordion. Expanding one of them moved nothing else, so with a tall accordion pane open
 * above them they sat below the fold and the scroll pane never followed: the pane reported
 * itself expanded while the screen did not change. These tests pin both halves of the fix —
 * the accordion yields, and the viewport travels to the pane.</p>
 */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class IcsfNavigationUITest {

    /** How much of the pane must be on screen for a user to see that navigation did something. */
    private static final double MIN_VISIBLE_HEIGHT = 100.0;

    @BeforeAll
    static void startToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyRunning) {
            latch.countDown();
        }
        Platform.setImplicitExit(false);
        assertTrue(latch.await(15, TimeUnit.SECONDS), "JavaFX toolkit failed to start");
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
        assertTrue(latch.await(30, TimeUnit.SECONDS), "FX action timed out");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    /** The reveal is deferred with Platform.runLater, so the queue has to turn over twice. */
    private static void settle() throws Exception {
        onFxThread(() -> { });
        onFxThread(() -> { });
    }

    private static Node findById(Parent root, String id) {
        java.util.Deque<Node> queue = new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            Node node = queue.poll();
            if (id.equals(node.getId())) return node;
            if (node instanceof Parent parent) queue.addAll(parent.getChildrenUnmodifiable());
        }
        return null;
    }

    private static TitledPane pane(Parent root, String id) {
        Node node = findById(root, id);
        assertTrue(node instanceof TitledPane, "expected a TitledPane with id " + id);
        return (TitledPane) node;
    }

    private static Accordion symmetricAccordion(Parent root) {
        Node container = findById(root, "symmetricKeysContainer");
        assertTrue(container instanceof Parent, "symmetricKeysContainer not found");
        for (Node child : ((Parent) container).getChildrenUnmodifiable()) {
            if (child instanceof Accordion accordion) return accordion;
        }
        return null;
    }

    private static ScrollPane mainScrollPane(ModernMainController controller) throws Exception {
        java.lang.reflect.Field field = ModernMainController.class.getDeclaredField("mainScrollPane");
        field.setAccessible(true);
        return (ScrollPane) field.get(controller);
    }

    /** Height of the pane that actually falls inside the scroll pane's viewport. */
    private static double visibleHeight(ScrollPane scrollPane, TitledPane pane) {
        Bounds viewport = scrollPane.localToScene(scrollPane.getBoundsInLocal());
        Bounds paneBounds = pane.localToScene(pane.getBoundsInLocal());
        if (viewport == null || paneBounds == null) return 0;
        double top = Math.max(viewport.getMinY(), paneBounds.getMinY());
        double bottom = Math.min(viewport.getMaxY(), paneBounds.getMaxY());
        return Math.max(0, bottom - top);
    }

    /** A shown main view with Key Generation open, which is how a user reaches Keys. */
    private static Fixture openKeysWithATallPaneExpanded() throws Exception {
        Fixture fixture = new Fixture();
        onFxThread(() -> {
            FXMLLoader loader = UiTestFxml.loader(IcsfNavigationUITest.class.getResource("/fxml/main-view-modern.fxml"));
            Parent root = loader.load();
            ModernMainController controller = loader.getController();
            Scene scene = new Scene(root, 1400, 900);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
            root.applyCss();
            root.layout();
            controller.navigateToModule("Key Generation");
            root.applyCss();
            root.layout();
            fixture.root = root;
            fixture.controller = controller;
            fixture.stage = stage;
        });
        settle();
        onFxThread(() -> assertNotNull(symmetricAccordion(fixture.root).getExpandedPane(),
                "precondition: Key Generation must be open above the included panes"));
        return fixture;
    }

    private static class Fixture {
        Parent root;
        ModernMainController controller;
        Stage stage;

        void navigate(String operation) throws Exception {
            onFxThread(() -> {
                controller.navigateToModule(operation);
                root.applyCss();
                root.layout();
            });
            settle();
            onFxThread(() -> {
                root.applyCss();
                root.layout();
            });
        }

        void close() throws Exception {
            onFxThread(() -> stage.close());
        }
    }

    @Test
    void symmetricSidebarDestinationsOpenTheRequestedKeyBlockPanes() throws Exception {
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            for (String operation : new String[]{
                    "Thales Variant LMK", "Thales Key Block", "Atalla Key Block (AKB)"}) {
                fixture.navigate(operation);
                onFxThread(() -> {
                    TitledPane expanded = symmetricAccordion(fixture.root).getExpandedPane();
                    assertNotNull(expanded, operation + " did not open a symmetric pane");
                    assertTrue(ModulePaneMatcher.matches(expanded, operation, ModuleTextCatalog.keys()),
                            operation + " opened " + expanded.getText());
                });
            }
        } finally {
            fixture.close();
        }
    }

    @Test
    void navigatingToTheIcsfTokenPaneBringsItIntoView() throws Exception {
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            fixture.navigate("ICSF / CCA Key Token Analyzer");
            onFxThread(() -> {
                TitledPane icsf = pane(fixture.root, "icsfTokenPane");
                assertTrue(icsf.isExpanded(), "navigation did not expand the ICSF token pane");
                assertSame(icsf, symmetricAccordion(fixture.root).getExpandedPane(),
                        "another page stayed open and kept pushing the ICSF pane down");
                double visible = visibleHeight(mainScrollPane(fixture.controller), icsf);
                assertTrue(visible >= MIN_VISIBLE_HEIGHT,
                        "the ICSF token pane was expanded but only " + visible
                                + "px of it reached the viewport, so navigating there shows nothing");
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void navigatingToTheIcsfBatchPaneOpensTheBatchPaneAndNotTheTokenOne() throws Exception {
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            fixture.navigate("ICSF / CCA Batch Analysis");
            onFxThread(() -> {
                TitledPane batch = pane(fixture.root, "icsfBatchPane");
                TitledPane token = pane(fixture.root, "icsfTokenPane");
                assertTrue(batch.isExpanded(), "navigation did not expand the ICSF batch pane");
                assertFalse(token.isExpanded(), "the token pane opened alongside the batch one");
                double visible = visibleHeight(mainScrollPane(fixture.controller), batch);
                assertTrue(visible >= MIN_VISIBLE_HEIGHT,
                        "only " + visible + "px of the ICSF batch pane reached the viewport");
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void navigatingToTheInventoryComparisonPaneOpensItAndNotTheBatchOne() throws Exception {
        // The pane name contains "ICSF" like the others, and must not fall into any of them.
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            fixture.navigate("ICSF / CCA Inventory Comparison");
            onFxThread(() -> {
                TitledPane compare = pane(fixture.root, "icsfComparePane");
                assertTrue(compare.isExpanded(), "navigation did not expand the comparison pane");
                assertFalse(pane(fixture.root, "icsfTokenPane").isExpanded());
                assertFalse(pane(fixture.root, "icsfBatchPane").isExpanded());
                assertFalse(pane(fixture.root, "icsfKeyWrapPane").isExpanded());
                assertTrue(headerButton(fixture.root, "icsfOrientCompareToggle").isSelected());
                double visible = visibleHeight(mainScrollPane(fixture.controller), compare);
                assertTrue(visible >= MIN_VISIBLE_HEIGHT,
                        "only " + visible + "px of the comparison pane reached the viewport");
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void theInventoryComparisonPaneIsFoundBySearch() throws Exception {
        com.cryptocarver.model.OperationRegistry registry = com.cryptocarver.model.OperationRegistry.getInstance();
        assertTrue(registry.search("ICSF / CCA Inventory Comparison").stream()
                .anyMatch(operation -> "op_keys_icsf_compare".equals(operation.getId())));
        for (String keyword : new String[]{"diff", "migration", "CCA Inventory"}) {
            assertTrue(registry.search(keyword).stream()
                    .anyMatch(operation -> "op_keys_icsf_compare".equals(operation.getId())), keyword);
        }
    }

    @Test
    void navigatingToTheKeyWrapPaneOpensItAndNotTheAnalyser() throws Exception {
        // "ICSF / CCA Key Export / Import" also contains "ICSF", so a bare contains-check
        // would hand it to the token analyser instead.
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            fixture.navigate("ICSF / CCA Key Export / Import");
            onFxThread(() -> {
                TitledPane keyWrap = pane(fixture.root, "icsfKeyWrapPane");
                assertTrue(keyWrap.isExpanded(), "navigation did not expand the key wrap pane");
                assertFalse(pane(fixture.root, "icsfTokenPane").isExpanded(),
                        "the token analyser claimed the key wrap route");
                assertFalse(pane(fixture.root, "icsfBatchPane").isExpanded(),
                        "the batch pane claimed the key wrap route");
                double visible = visibleHeight(mainScrollPane(fixture.controller), keyWrap);
                assertTrue(visible >= MIN_VISIBLE_HEIGHT,
                        "only " + visible + "px of the key wrap pane reached the viewport");
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void navigatingBackToAnAccordionPaneClosesTheIncludedPane() throws Exception {
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            fixture.navigate("ICSF / CCA Key Token Analyzer");
            fixture.navigate("Key Generation");
            onFxThread(() -> {
                assertFalse(pane(fixture.root, "icsfTokenPane").isExpanded(),
                        "the ICSF pane stayed open after navigating back to the accordion");
                assertNotNull(symmetricAccordion(fixture.root).getExpandedPane(),
                        "Key Generation did not reopen");
            });
        } finally {
            fixture.close();
        }
    }

    private static final String[][] HEADER = {
            // button id, pane id
            {"icsfOrientTokenToggle", "icsfTokenPane"},
            {"icsfOrientBatchToggle", "icsfBatchPane"},
            {"icsfOrientKeyWrapToggle", "icsfKeyWrapPane"},
            {"icsfOrientCompareToggle", "icsfComparePane"}};

    private static ToggleButton headerButton(Parent root, String id) {
        Node node = findById(root, id);
        assertTrue(node instanceof ToggleButton, "expected a ToggleButton with id " + id);
        return (ToggleButton) node;
    }

    private static void press(Node node, javafx.scene.input.KeyCode code) {
        String text = code == javafx.scene.input.KeyCode.SPACE ? " " : "\r";
        javafx.event.Event.fireEvent(node, new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, text, text, code, false, false, false, false));
        javafx.event.Event.fireEvent(node, new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_RELEASED, text, text, code, false, false, false, false));
    }

    @Test
    void eachOrientationButtonOpensItsPaneAndMarksItself() throws Exception {
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            for (String[] entry : HEADER) {
                onFxThread(() -> {
                    headerButton(fixture.root, entry[0]).fire();
                    fixture.root.applyCss();
                    fixture.root.layout();
                });
                settle();
                onFxThread(() -> {
                    fixture.root.applyCss();
                    fixture.root.layout();
                    TitledPane target = pane(fixture.root, entry[1]);
                    assertTrue(target.isExpanded(), entry[0] + " did not expand " + entry[1]);
                    assertTrue(visibleHeight(mainScrollPane(fixture.controller), target) >= MIN_VISIBLE_HEIGHT,
                            entry[1] + " is not in the visible area after " + entry[0]);
                    for (String[] other : HEADER) {
                        assertTrue(headerButton(fixture.root, other[0]).isSelected() == other[0].equals(entry[0]),
                                "selected state wrong for " + other[0] + " after " + entry[0]);
                        if (!other[1].equals(entry[1])) assertFalse(pane(fixture.root, other[1]).isExpanded());
                    }
                });
            }
        } finally {
            fixture.close();
        }
    }

    @Test
    void searchNavigationMarksTheMatchingHeaderButton() throws Exception {
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            fixture.navigate("ICSF / CCA Batch Analysis");
            onFxThread(() -> {
                assertTrue(headerButton(fixture.root, "icsfOrientBatchToggle").isSelected());
                assertFalse(headerButton(fixture.root, "icsfOrientTokenToggle").isSelected());
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void headerButtonsAreKeyboardReachableInOrderAndActivateWithEnterAndSpace() throws Exception {
        Fixture fixture = openKeysWithATallPaneExpanded();
        try {
            onFxThread(() -> {
                java.util.List<Node> buttons = new java.util.ArrayList<>();
                for (String[] entry : HEADER) {
                    ToggleButton button = headerButton(fixture.root, entry[0]);
                    assertTrue(button.isFocusTraversable(), entry[0] + " is not focusable");
                    String accessible = button.getAccessibleText();
                    assertTrue(accessible != null && !accessible.isBlank(), entry[0] + " has no accessible text");
                    buttons.add(button);
                }
                // Scene-graph order is the Tab order: token, batch, key wrap, compare.
                java.util.List<Node> order = new java.util.ArrayList<>();
                java.util.Deque<Node> stack = new java.util.ArrayDeque<>();
                stack.push(fixture.root);
                while (!stack.isEmpty()) {
                    Node node = stack.pop();
                    if (buttons.contains(node)) order.add(node);
                    if (node instanceof Parent parent) {
                        var children = parent.getChildrenUnmodifiable();
                        for (int i = children.size() - 1; i >= 0; i--) stack.push(children.get(i));
                    }
                }
                assertTrue(order.equals(buttons), "header buttons are not in logical order");

                headerButton(fixture.root, "icsfOrientBatchToggle").requestFocus();
                press(headerButton(fixture.root, "icsfOrientBatchToggle"), javafx.scene.input.KeyCode.SPACE);
                assertTrue(pane(fixture.root, "icsfBatchPane").isExpanded(), "Space did not open the batch pane");
                headerButton(fixture.root, "icsfOrientKeyWrapToggle").requestFocus();
                press(headerButton(fixture.root, "icsfOrientKeyWrapToggle"), javafx.scene.input.KeyCode.SPACE);
                assertTrue(pane(fixture.root, "icsfKeyWrapPane").isExpanded(), "Space did not open the key wrap pane");
                headerButton(fixture.root, "icsfOrientTokenToggle").requestFocus();
                press(headerButton(fixture.root, "icsfOrientTokenToggle"), javafx.scene.input.KeyCode.ENTER);
                assertTrue(pane(fixture.root, "icsfTokenPane").isExpanded()
                        || headerButton(fixture.root, "icsfOrientTokenToggle").isSelected(),
                        "Enter did not activate the token button");
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void headerTextFollowsTheLanguage() throws Exception {
        Fixture fixture = openKeysWithATallPaneExpanded();
        com.cryptocarver.service.I18nService i18n = com.cryptocarver.service.I18nService.getInstance();
        try {
            onFxThread(() -> i18n.setPreference(com.cryptocarver.model.LanguagePreference.ES));
            settle();
            String es = headerButtonText(fixture, "icsfOrientTokenToggle");
            String esAccessible = headerButton(fixture.root, "icsfOrientTokenToggle").getAccessibleText();
            onFxThread(() -> i18n.setPreference(com.cryptocarver.model.LanguagePreference.EN));
            settle();
            String en = headerButtonText(fixture, "icsfOrientTokenToggle");
            assertTrue(!es.equals(en), "header text did not change with the language: " + es);
            assertTrue(en.equals("Inspect a token"), en);
            assertTrue(!esAccessible.equals(headerButton(fixture.root, "icsfOrientTokenToggle").getAccessibleText()));
        } finally {
            onFxThread(() -> i18n.setPreference(com.cryptocarver.model.LanguagePreference.EN));
            fixture.close();
        }
    }

    private static String headerButtonText(Fixture fixture, String id) throws Exception {
        AtomicReference<String> text = new AtomicReference<>();
        onFxThread(() -> text.set(headerButton(fixture.root, id).getText()));
        return text.get();
    }
}
