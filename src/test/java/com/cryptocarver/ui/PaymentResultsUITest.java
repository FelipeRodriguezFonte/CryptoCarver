package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a payments operation returns is on top of its report, and not in a field of the page. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class PaymentResultsUITest {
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
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            stage = new Stage();
            stage.setScene(new Scene(root, 1400, 868));
            stage.show();
            return null;
        });
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            stage.close();
            return null;
        });
        AppSettings.resetInstanceForTesting();
    }

    @Test
    void theDerivedKeyGoesAboveTheRestOfTheReport() throws Exception {
        open("DUKPT TDES / AES");
        example();
        run();
        fx(() -> {
            assertEquals("042666B49184CF5C68DE9628D0397B36", card().mainValue());
            assertTrue(card().returnedValue());
            field("dukptBdkField").clear();
            return null;
        });
        run();
        // With the KSN alone there is no key, and that of before is not it.
        fx(() -> {
            assertNull(card().mainValue());
            assertFalse(card().getOutput().getText().contains("042666B4"));
            return null;
        });
    }

    @Test
    void theComposedFrameIsTheResultAndTheOtherTabKeepsItsOwn() throws Exception {
        open("payShield Host Command Bank");
        fx(() -> { field("hsmHostCapturedFrameArea").setText("captured"); field("hsmHostBodyField").setText("0011"); return null; });
        run();
        assertEquals("0000NC0011", fx(() -> card().mainValue()));
        fx(() -> { ((CheckBox) node("hsmHostTcpPrefixCheck")).setSelected(true); return null; });
        run();
        fx(() -> {
            assertEquals("000A" + "303030304E4330303131", card().mainValue());
            assertEquals("captured", field("hsmHostCapturedFrameArea").getText());
            return null;
        });
        fx(() -> { ((PageTabs) ShownNodes.first(node("contentContainer"), PageTabs.class::isInstance)).getSelectionModel().select(1); return null; });
        settle();
        example();
        run();
        fx(() -> {
            assertNull(card().mainValue());
            assertTrue(card().getOutput().getText().startsWith("Type: "), card().getOutput().getText());
            return null;
        });
    }

    /** The bytes of a header give its length: nothing else has to be told to compose. */
    @Test
    void theHeaderIsAsLongAsItIsWritten() throws Exception {
        open("payShield Host Command Bank");
        fx(() -> { field("hsmHostHeaderField").setText("AB"); return null; });
        run();
        assertEquals("ABNC", fx(() -> card().mainValue()));
    }

    // ------------------------------------------------------------------------------------------------

    private ResultCard card() { return ResultCard.findShown(node("contentContainer")); }

    private void open(String page) throws Exception {
        fx(() -> { controller.navigateToModule(page); return null; });
        settle();
    }

    private void settle() throws Exception {
        for (int turn = 0; turn < 3; turn++) fx(() -> { root.applyCss(); root.layout(); return null; });
    }

    /** Some of the material of the examples is made aside. */
    private void example() throws Exception {
        Button example = (Button) fx(() -> node("examplePageButton"));
        fx(() -> { example.fire(); return null; });
        for (int wait = 0; wait < 600 && fx(example::isDisabled); wait++) Thread.sleep(50);
        assertFalse(fx(example::isDisabled));
        settle();
    }

    private void clear() throws Exception {
        fx(() -> {
            Button own = (Button) ShownNodes.first(node("pageToolsDock"), node -> node.getStyleClass().contains(PageTools.CLEARS_STYLE_CLASS));
            (own == null ? (Button) node("clearPageButton") : own).fire();
            return null;
        });
        settle();
    }

    private void undo() throws Exception {
        fx(() -> {
            Node notice = notice();
            assertTrue(notice != null, "Nothing is offered");
            ((Button) ((HBox) notice).getChildren().get(1)).fire();
            return null;
        });
        settle();
    }

    private void run() throws Exception {
        fx(() -> { MainAction.find(node("cipherActionDock"), node("contentContainer")).orElseThrow().fire(); return null; });
        for (int wait = 0; wait < 100 && fx(this::result).isBlank(); wait++) Thread.sleep(20);
        settle();
    }

    private String result() {
        ResultCard card = ResultCard.findShown(node("contentContainer"));
        return card == null ? "" : card.getOutput().getText();
    }

    /** The notice that leaves fades out first, and is not one that can still be used. */
    private Node notice() {
        List<Node> notices = new ArrayList<>(root.getScene().getRoot().lookupAll(".cc-toast"));
        return notices.isEmpty() || !offered() ? null : notices.get(notices.size() - 1);
    }

    private boolean offered() {
        try {
            return ((PageUndoOffer) value(controller, "pageUndo")).isOpen();
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    private Node node(String id) {
        Node found = root.lookup("#" + id);
        if (found != null) return found;
        Node[] inside = {null};
        MainAction.visit(root, node -> { if (id.equals(node.getId())) inside[0] = node; });
        return inside[0];
    }

    private TextInputControl field(String id) { return (TextInputControl) node(id); }

    @SuppressWarnings("unchecked")
    private <T> ComboBox<T> list(String id) { return (ComboBox<T>) node(id); }

    private static Object value(Object holder, String name) throws ReflectiveOperationException {
        Field field = holder.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(holder);
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        CompletableFuture<T> answer = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                answer.complete(action.call());
            } catch (Throwable thrown) {
                answer.completeExceptionally(thrown);
            }
        });
        try {
            return answer.get(30, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException failed) {
            if (failed.getCause() instanceof AssertionError wrong) throw wrong;
            throw failed;
        }
    }
}
