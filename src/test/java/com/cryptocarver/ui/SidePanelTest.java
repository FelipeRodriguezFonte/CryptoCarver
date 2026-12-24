package com.cryptocarver.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.HistoryCommand;
import com.cryptocarver.model.HistoryManager;
import com.cryptocarver.model.OperationTexts;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class SidePanelTest {
    private static final AtomicReference<Throwable> startupFailure = new AtomicReference<>();

    @TempDir
    Path temporaryDirectory;

    @BeforeAll
    static void startToolkit() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // Shared JavaFX toolkit already started by another test class.
        } catch (Throwable error) {
            startupFailure.set(error);
        }
        if (startupFailure.get() != null) throw new AssertionError(startupFailure.get());
    }

    @Test
    void thePanelIsOnlyTheTreeAndTheSectionHasNoSearchOfItsOwn() throws Exception {
        runOnFxThread(() -> {
            SidePanel panel = new SidePanel();
            panel.updateContent(NavigationRail.Section.GENERIC);
            assertEquals(List.of(getTree(panel)), panel.getChildren());
            assertFalse(getTree(panel).getRoot().getChildren().isEmpty());
        });
    }

    @Test
    void theOpenOperationStaysMarkedWhenTheTreeIsBuiltAgain() throws Exception {
        runOnFxThread(() -> {
            SidePanel panel = new SidePanel();
            panel.setOnItemSelected(name -> { });
            panel.updateContent(NavigationRail.Section.CIPHER);
            panel.selectOperation("Symmetric Ciphers");
            Object marked = getTree(panel).getSelectionModel().getSelectedItem();
            assertNotNull(marked);
            panel.updateContent(NavigationRail.Section.CIPHER);
            TreeItem<?> again = getTree(panel).getSelectionModel().getSelectedItem();
            assertNotNull(again, "Running an operation adds it to the recent ones and builds the tree again");
            assertEquals(marked.toString(), again.toString());
        });
    }

    @Test
    void aSectionListsOnlyItsOwnOperations() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        try {
            AppSettings.getInstance().toggleFavorite("Symmetric Ciphers");
            HistoryManager history = new HistoryManager(temporaryDirectory.resolve("history.json"));
            history.addHistoryItem(new HistoryCommand("Hashing", "", Map.of()));
            runOnFxThread(() -> {
                SidePanel panel = new SidePanel();
                panel.setHistoryManager(history);
                panel.updateContent(NavigationRail.Section.KEYS);
                assertFalse(containsLabel(getTree(panel).getRoot(), "Symmetric Ciphers"));
                assertFalse(containsLabel(getTree(panel).getRoot(), "Hashing"));
                panel.updateContent(NavigationRail.Section.HISTORY);
                assertTrue(containsLabel(getTree(panel).getRoot(), OperationTexts.name("Hashing")));
            });
        } finally {
            AppSettings.resetInstanceForTesting();
        }
    }

    @Test
    void genericToolsSectionIncludesClipboardShelfWithoutUsingSearch() throws Exception {
        runOnFxThread(() -> {
            SidePanel panel = new SidePanel();
            panel.updateContent(NavigationRail.Section.GENERIC);
            TreeView<?> tree = getTree(panel);
            assertEquals("Utilities", tree.getRoot().getValue().toString());
            assertTrue(containsLabel(tree.getRoot(), "Clipboard Shelf"),
                    "Clipboard Shelf must be directly discoverable in the generic tools section");
        });
    }

    @Test
    void symmetricKeysSidebarLinksToThalesAndAtallaPanes() throws Exception {
        runOnFxThread(() -> {
            SidePanel panel = new SidePanel();
            AtomicReference<String> selected = new AtomicReference<>();
            panel.setOnItemSelected(selected::set);
            panel.updateContent(NavigationRail.Section.KEYS);
            TreeView<?> tree = getTree(panel);
            TreeItem<?> symmetric = tree.getRoot().getChildren().get(0);

            for (String title : new String[]{"Thales Variant LMK", "Thales Key Block", "Atalla Key Block (AKB)"}) {
                TreeItem<?> item = symmetric.getChildren().stream()
                        .filter(child -> title.equals(child.getValue().toString()))
                        .findFirst().orElseThrow();
                @SuppressWarnings("rawtypes") TreeView rawTree = tree;
                rawTree.getSelectionModel().select(rawTree.getRow(item));
                assertEquals(title, selected.get());
                assertEquals(UiNavigationRegistry.Module.KEYS_SYMMETRIC,
                        UiNavigationRegistry.resolve(selected.get()).orElseThrow().module());
            }
        });
    }

    private static boolean containsLabel(TreeItem<?> item, String label) {
        if (item == null) return false;
        if (item.getValue() != null && label.equals(item.getValue().toString())) return true;
        return item.getChildren().stream().anyMatch(child -> containsLabel(child, label));
    }

    @SuppressWarnings("unchecked")
    private static TreeView<?> getTree(SidePanel panel) throws Exception {
        return getField(panel, "navigationTree");
    }

    @SuppressWarnings("unchecked")
    private static <T> T getField(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    private static void runOnFxThread(ThrowingRunnable runnable) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                runnable.run();
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                latch.countDown();
            }
        });
        if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("JavaFX operation timed out");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
