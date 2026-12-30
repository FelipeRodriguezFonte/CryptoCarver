package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TabPane;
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
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The example is always asked for in the same place: the header, in every page and in every tab of it. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class PageExampleButtonUITest {
    /** What makes something out of nothing, or needs a token of the user, has nothing to show an example of. */
    private static final Set<String> WITHOUT = Set.of(
            "aux_uuid",
            "op_gen_process_designer",
            "op_gen_random",
            "op_keys_dsa",
            "op_keys_ecdsa",
            "op_keys_eddsa",
            "op_keys_gen",
            "op_keys_pkcs11 > PKCS#11 Profiles & Public Inventory",
            "op_keys_pkcs11 > PKCS#11 Token > CMS",
            "op_keys_pkcs11 > PKCS#11 Token > Certificates",
            "op_keys_pkcs11 > PKCS#11 Token > JWT",
            "op_keys_pkcs11 > PKCS#11 Token > Sign",
            "op_keys_pkcs11 > PKCS#11 Token > Wrap keys",
            "op_keys_rsa",
            "op_pqc_gen > Benchmark & Performance",
            "op_pqc_gen > PQC Key Generation",
            "op_pqc_kem > Benchmark & Performance",
            "op_pqc_kem > PQC Key Generation",
            "op_pqc_sign > Benchmark & Performance",
            "op_pqc_sign > PQC Key Generation");

    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;
    private Stage stage;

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
    void openShell() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            stage = new Stage();
            stage.setScene(new Scene(root, 1500, 900));
            stage.show();
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        fx(() -> { stage.close(); return null; });
        AppSettings.resetInstanceForTesting();
    }

    @Test
    void everyTabThatCalculatesOffersItsExampleInTheHeader() throws Exception {
        Set<String> without = new TreeSet<>();
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            fx(() -> { controller.navigateToModule(operation.getTitle()); return null; });
            int tabs = settled(() -> tabs().size());
            for (int at = 0; at < Math.max(1, tabs); at++) {
                int open = at;
                String tab = tabs == 0 ? "" : settled(() -> { ToggleButton one = tabs().get(open); one.fire(); return " > " + one.getText(); });
                int inner = settled(() -> innerTabs() == null ? 0 : innerTabs().getTabs().size());
                for (int part = 0; part < Math.max(1, inner); part++) {
                    int shown = part;
                    String name = inner == 0 ? "" : settled(() -> {
                        innerTabs().getSelectionModel().select(shown);
                        return " > " + innerTabs().getTabs().get(shown).getText();
                    });
                    if (settled(() -> calculates() && !offersExample())) without.add(operation.getId() + tab + name);
                }
            }
        }
        assertEquals(new TreeSet<>(WITHOUT), without);
    }

    /** The result of the data there was before would be read as that of the example. */
    @Test
    void theExampleTakesAwayTheResultOfOtherData() throws Exception {
        fx(() -> { controller.navigateToModule("Hashing"); return null; });
        settled(() -> { ((Button) root.lookup("#examplePageButton")).fire(); return null; });
        settled(() -> { MainAction.find(root.lookup("#cipherActionDock"), root.lookup("#contentContainer")).orElseThrow().fire(); return null; });
        for (int i = 0; i < 200 && !settled(this::hasResult); i++) Thread.sleep(25);
        assertTrue(settled(this::hasResult));
        settled(() -> { ((Button) root.lookup("#examplePageButton")).fire(); return null; });
        assertFalse(settled(this::hasResult));
    }

    private boolean hasResult() {
        ResultCard card = ResultCard.findShown(root.lookup("#contentContainer"));
        return card != null && card.hasResult();
    }

    private boolean calculates() {
        return MainAction.find(root.lookup("#cipherActionDock"), root.lookup("#contentContainer")).isPresent();
    }

    private boolean offersExample() {
        return root.lookup("#examplePageButton") instanceof Button button && button.isVisible()
                || ShownNodes.first(root.lookup("#pageToolsDock"), node -> node.getStyleClass().contains(PageTools.EXAMPLE_STYLE_CLASS)) != null;
    }

    private List<ToggleButton> tabs() {
        List<ToggleButton> tabs = new ArrayList<>();
        ShownNodes.visit(root.lookup("#contentContainer"), node -> {
            if (node instanceof ToggleButton tab && tab.getStyleClass().contains("operation-tab")) tabs.add(tab);
        });
        return tabs;
    }

    private TabPane innerTabs() {
        return (TabPane) ShownNodes.first(root.lookup("#contentContainer"), node -> node instanceof TabPane && !insideResult(node));
    }

    private static boolean insideResult(Node node) {
        for (Node one = node; one != null; one = one.getParent()) if (one instanceof ResultCard) return true;
        return false;
    }

    private static <T> T settled(Callable<T> action) throws Exception {
        fx(() -> null);
        return fx(action);
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(60, TimeUnit.SECONDS);
    }
}
