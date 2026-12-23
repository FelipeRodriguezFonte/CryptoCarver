package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every module shows one operation at a time and none of them is left out of reach. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ModulePagesUITest {
    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); latch.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
    }

    @BeforeEach
    void openShellInSpanish() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            Scene scene = new Scene(root, 1500, 900);
            scene.getStylesheets().addAll(getClass().getResource("/css/styles.css").toExternalForm(),
                    getClass().getResource("/css/theme-dark.css").toExternalForm());
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
        });
        fx(() -> { });
    }

    @AfterEach
    void restoreSettings() throws Exception {
        fx(() -> I18nService.getInstance().setPreference(LanguagePreference.EN));
        AppSettings.resetInstanceForTesting();
    }

    /**
     * A pane without a header can only be reached by name. This walks the whole tree and every tab
     * and fails for any pane that neither of them leads to.
     */
    @Test
    void everyPaneIsReachedFromTheTreeOrFromATab() throws Exception {
        Set<TitledPane> reached = new HashSet<>();
        Set<Accordion> modules = new HashSet<>();
        List<String> problems = new ArrayList<>();
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            open(operation.getTitle());
            fx(() -> collect(operation.getTitle(), modules, reached, problems));
            List<ToggleButton> tabs = new ArrayList<>();
            fx(() -> walk(root, node -> {
                if (node instanceof ToggleButton tab && tab.getStyleClass().contains("operation-tab")) tabs.add(tab);
            }));
            for (ToggleButton tab : tabs) {
                fx(tab::fire);
                fx(() -> { });
                fx(() -> {
                    assertTrue(tab.isSelected(), tab.getText());
                    collect(operation.getTitle() + " > " + tab.getText(), modules, reached, problems);
                });
            }
        }
        fx(() -> {
            for (Accordion module : modules) for (TitledPane pane : module.getPanes()) {
                if (!reached.contains(pane)) problems.add("Nothing leads to " + pane.getText());
            }
        });
        assertTrue(modules.size() > 20, "modules seen: " + modules.size());
        assertEquals(List.of(), problems);
    }

    private void collect(String where, Set<Accordion> modules, Set<TitledPane> reached, List<String> problems) {
        walk(root, node -> {
            if (!(node instanceof Accordion module)) return;
            if (!module.getStyleClass().contains(OperationPages.STYLE_CLASS)) {
                problems.add(where + ": still folded headers");
                return;
            }
            modules.add(module);
            List<TitledPane> shown = module.getPanes().stream().filter(Node::isVisible).toList();
            if (shown.size() != 1 || !shown.get(0).isExpanded()) {
                problems.add(where + ": shows " + shown.stream().map(TitledPane::getText).toList());
            }
            reached.addAll(shown);
        });
    }

    /** A tab nobody had opened was measured as in a narrow window, and the page scrolled through the blank. */
    @Test
    void pageWithTabsIsAsTallAsTheOpenOne() throws Exception {
        for (String title : List.of("TR-31 Key Blocks", "RSA Key Exchange", "TR-34 Key Distribution",
                "Key Sharing (XOR Split/Combine)")) {
            open(title);
            AtomicReference<PageTabs> tabs = new AtomicReference<>();
            fx(() -> walk(root, node -> {
                if (node instanceof PageTabs found && tabs.get() == null) tabs.set(found);
            }));
            assertNotNull(tabs.get(), title);
            for (int tab = 0; tab < 2; tab++) {
                int chosen = tab;
                fx(() -> tabs.get().getSelectionModel().select(chosen));
                for (int pass = 0; pass < 3; pass++) fx(() -> { root.applyCss(); root.layout(); });
                fx(() -> {
                    Parent content = (Parent) tabs.get().getTabs().get(chosen).getContent();
                    double end = content.getChildrenUnmodifiable().stream().filter(Node::isManaged)
                            .mapToDouble(part -> part.getBoundsInParent().getMaxY()).max().orElseThrow();
                    double bottom = tabs.get().sceneToLocal(content.localToScene(0, end)).getY();
                    double blank = tabs.get().getHeight() - bottom;
                    assertTrue(blank > -1 && blank < 4, title + " " + chosen + ": blank of " + blank);
                });
            }
        }
    }

    @Test
    void tabsAreNamedInTheLanguageAndWithoutPictograms() throws Exception {
        open("JWT (Signed)");
        fx(() -> {
            List<String> names = tabs();
            assertEquals(3, names.size(), names::toString);
            assertFalse(names.contains("Generate JWT"), names::toString);
        });
        open("EMV Operations");
        fx(() -> {
            List<String> names = tabs();
            assertEquals(9, names.size(), names::toString);
            assertTrue(names.stream().allMatch(name -> Character.isLetterOrDigit(name.codePointAt(0))), names::toString);
        });
        open("EMV TLV Inspector");
        fx(() -> assertEquals(List.of(), tabs(), "the tree already names this page"));
    }

    @Test
    void theIcsfQuestionOnlyAccompaniesItsOwnPages() throws Exception {
        open("Key Generation");
        fx(() -> assertFalse(root.lookup("#icsfOrientation").isVisible()));
        open("ICSF / CCA Batch Analysis");
        fx(() -> assertTrue(root.lookup("#icsfOrientation").isVisible()));
    }

    @Test
    void theBreadcrumbNamesThePageThatIsOpen() throws Exception {
        for (String id : List.of("op_pay_emv_tlv", "op_pay_emv_oda", "op_pay_emv_ops")) {
            OperationDescriptor operation = OperationRegistry.getInstance().getById(id).orElseThrow();
            open(operation.getTitle());
            fx(() -> assertEquals(OperationTexts.title(operation),
                    ((Label) root.lookup("#breadcrumbOperationLabel")).getText()));
        }
    }

    @Test
    void pagesShowOnlyTheSharedControlsTheyUse() throws Exception {
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            String category = operation.getCategory();
            if (!category.equals("Cipher") && !category.equals("Keys")) continue;
            open(operation.getTitle());
            fx(() -> {
                if (category.equals("Cipher")) {
                    boolean shared = Set.of("op_sym_ciphers", "op_asym_ciphers").contains(operation.getId());
                    assertEquals(shared, root.lookup("#cipherInputCard").isVisible(), operation.getId());
                } else {
                    boolean usesKcv = Set.of("op_keys_lab", "op_keys_gen", "op_keys_val").contains(operation.getId());
                    Node row = root.lookup("#kcvLengthRow");
                    assertEquals(usesKcv, row.isVisible() && row.getParent().isVisible(), operation.getId());
                }
            });
        }
    }

    @Test
    void everyPageWithAResultHasItsOwnCardWithTheSameActions() throws Exception {
        // They show a table, a list, two keys or the steps of a lesson, not one value.
        Set<String> without = new java.util.TreeSet<>();
        Set<String> own = new java.util.TreeSet<>();
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            open(operation.getTitle());
            fx(() -> {
                ResultCard card = shownCard();
                if (card == null) {
                    without.add(operation.getId());
                    return;
                }
                String page = operation.getId();
                TextArea output = card.getOutput();
                assertTrue(output.isVisible() && output.isManaged(), page);
                assertFalse(output.isEditable(), page);
                List<String> actions = card.actionRow().getChildren().stream().map(Node::getId).map(String::valueOf).toList();
                assertEquals(List.of("resultUseInButton", "resultExplainButton"), actions.subList(1, 3), page);
                // The ciphers and the workbench declare theirs, which do more than the usual ones.
                if (!actions.get(0).equals("copyResultAction")) {
                    own.add(page);
                    return;
                }
                List<String> usual = new ArrayList<>(List.of("copyResultAction", "resultUseInButton", "resultExplainButton",
                        "shelfResultAction", "expandResultAction"));
                if (card.isPublished()) usual.add("saveStepResultAction");
                assertEquals(usual, actions.subList(0, usual.size()), page);
                assertEquals(card.isPublished(), actions.contains("saveStepResultAction"), page);
            });
        }
        assertEquals(Set.of("op_asym_ciphers", "op_gen_hash", "op_keys_format_workbench", "op_sym_ciphers"), own);
        assertEquals(Set.of("op_gen_clipboard", "op_gen_process_designer", "op_hist_export", "op_hist_recent",
                "op_hist_saved", "op_jose_insp", "op_jose_jwa", "op_keys_dsa", "op_keys_ecdsa", "op_keys_eddsa",
                "op_keys_icsf_batch", "op_keys_icsf_compare", "op_keys_icsf_token", "op_keys_lab", "op_keys_rsa",
                "op_pqc_gen", "op_pqc_kem"), without);
    }

    @Test
    void theCardOnScreenFollowsTheTabsInsideAPage() throws Exception {
        open("TR-31 Key Blocks");
        fx(() -> {
            assertEquals("tr31ExportResultArea", shownCard().getOutput().getId());
            Node node = root.lookup("#tr31KbpkImportField");
            while (!(node instanceof javafx.scene.control.TabPane)) node = node.getParent();
            ((javafx.scene.control.TabPane) node).getSelectionModel().select(1);
        });
        fx(() -> {
            assertEquals("tr31ImportResultArea", shownCard().getOutput().getId());
            assertSame(shownCard().actionRow(), root.lookup("#resultUseInButton").getParent(), "the shared actions follow the card");
        });
    }

    @Test
    void theCardOnScreenFollowsTheTasksOfAModule() throws Exception {
        open("JWT (Signed)");
        for (String output : List.of("jwtDecodedPayloadArea", "detachedTokenArea", "jwtOutputArea")) {
            fx(() -> {
                Node page = root.lookup("#" + output);
                while (!OperationPages.isPage(page)) page = page.getParent();
                ((javafx.scene.control.Accordion) page.getParent()).setExpandedPane((javafx.scene.control.TitledPane) page);
            });
            fx(() -> {
                assertEquals(output, shownCard().getOutput().getId());
                assertSame(shownCard().actionRow(), root.lookup("#resultUseInButton").getParent(), output);
            });
        }
    }

    private ResultCard shownCard() { return ResultCard.findShown(root.lookup("#contentContainer")); }

    private List<String> tabs() {
        List<String> names = new ArrayList<>();
        walk(root, node -> {
            if (node instanceof ToggleButton tab && tab.getStyleClass().contains("operation-tab")) names.add(tab.getText());
        });
        return names;
    }

    private void open(String operation) throws Exception {
        fx(() -> controller.navigateToModule(operation));
        for (int turn = 0; turn < 4; turn++) fx(() -> { });
    }

    private static void walk(Node node, java.util.function.Consumer<Node> visitor) {
        if (!node.isVisible()) return;
        visitor.accept(node);
        if (node instanceof Parent parent) for (Node child : parent.getChildrenUnmodifiable()) walk(child, visitor);
    }

    private interface Action { void run() throws Exception; }

    private static void fx(Action action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try { action.run(); } catch (Throwable error) { failure.set(error); } finally { done.countDown(); }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() instanceof Error error) throw error;
        if (failure.get() instanceof Exception error) throw error;
    }
}
