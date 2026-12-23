package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What every page has in common: one main action, one result bar, and formats only where they count. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
@ExtendWith(UiTestLifecycleExtension.class)
class VisualSystemUITest {
    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); started.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(15, TimeUnit.SECONDS));
    }

    @BeforeEach
    void openShell() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            var loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 1500, 900));
            stage.show();
        });
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            controller.shutdown();
            ((Stage) root.getScene().getWindow()).close();
        });
    }

    @Test
    void everyPageHasAtMostOneMainActionAndNoButtonIsCut() throws Exception {
        List<String> wrong = new ArrayList<>();
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            fx(() -> {
                controller.navigateTo(operation.getNavigationPath());
                root.applyCss();
                root.layout();
                List<Button> buttons = root.lookup("#contentContainer").lookupAll(".button").stream()
                        .filter(Button.class::isInstance).map(Button.class::cast).filter(VisualSystemUITest::shown).toList();
                List<String> main = buttons.stream().filter(button -> button.getStyleClass().contains("primary-button"))
                        .map(Button::getText).toList();
                if (main.size() > 1) wrong.add(operation.getNavigationPath() + ": " + main);
                for (Button button : buttons) {
                    if (button.getLayoutBounds().getHeight() < button.minHeight(-1) - 1) wrong.add(operation.getNavigationPath() + " squeezes " + button.getText());
                    if (button.lookup(".text") instanceof javafx.scene.text.Text text && !text.getText().equals(button.getText().replace("__", "_"))) {
                        wrong.add(operation.getNavigationPath() + " cuts " + button.getText() + " to " + text.getText());
                    }
                }
            });
        }
        assertEquals(List.of(), wrong);
    }

    @Test
    void theFormatsHaveNoBarOfTheirOwnOnAnyPage() throws Exception {
        Set<String> shown = new TreeSet<>();
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            fx(() -> {
                controller.navigateTo(operation.getNavigationPath());
                if (root.lookup("#formatFlowBar").isVisible()) shown.add(operation.getNavigationPath());
            });
        }
        assertEquals(Set.of(), shown, "They are chosen beside the field they are about");
        fx(() -> {
            controller.navigateTo("Digital Signatures");
            controller.showQuickStart();
            assertFalse(root.lookup("#formatFlowBar").isVisible(), "Nothing to choose on the start page");
        });
    }

    @Test
    void theResultBarIsBelowThePageUnlessThePageHasACardForItsResult() throws Exception {
        fx(() -> {
            open("UUID Generator");
            run("genericContainerController", "handleGenerateUUID");
            Node bar = root.lookup("#resultSummaryBar");
            assertFalse(bar.isVisible());

            open("ICSF / CCA Key Token Analyzer");
            ((javafx.scene.control.MenuButton) root.lookup("#icsfTokenExamplesMenu")).getItems().get(0).fire();
            ((javafx.scene.control.ButtonBase) root.lookup("#icsfTokenRoot").lookup("#help_handleAnalyze")).fire();
            root.applyCss();
            root.layout();
            Node page = root.lookup("#mainScrollPane");
            assertTrue(bar.isVisible());
            assertTrue(bar.localToScene(0, 0).getY() >= page.localToScene(page.getBoundsInLocal()).getMaxY() - 1);
            assertEquals(com.cryptocarver.model.OperationTexts.name("ICSF / CCA Key Token Analyzer"), this.<Label>node("resultOpLabel").getText());

            open("Symmetric Ciphers");
            this.<ComboBox<String>>node("symmetricAlgorithmCombo").setValue("AES-128");
            this.<ComboBox<String>>node("cipherModeCombo").setValue("ECB");
            text("symmetricKeyField").setText("00112233445566778899AABBCCDDEEFF");
            text("cipherInputArea").setText("hola");
            run("cipherContainerController", "handleSymmetricEncrypt");
            assertFalse(bar.isVisible());
            assertTrue(this.<ResultCard>node("cipherResultCard").hasResult());
        });
    }

    // ---- Helpers -----------------------------------------------------------------------------

    private void fx(ThrowingRunnable action) throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            try {
                action.run();
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        });
    }

    /** The fields of a page can be looked up only once its folding panes have been drawn. */
    private void open(String operation) {
        controller.navigateTo(operation);
        root.applyCss();
        root.layout();
    }

    private void run(String module, String handler) throws Exception {
        Field field = ModernMainController.class.getDeclaredField(module);
        field.setAccessible(true);
        Object target = field.get(controller);
        Method method = target.getClass().getDeclaredMethod(handler);
        method.setAccessible(true);
        method.invoke(target);
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T node(String id) {
        return (T) root.lookup("#" + id);
    }

    private TextInputControl text(String id) {
        return node(id);
    }

    private static boolean shown(Node node) {
        for (Node up = node; up != null; up = up.getParent()) if (!up.isVisible()) return false;
        return true;
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
