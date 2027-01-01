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
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Long keys and PEM are read whole, and no two buttons of a page look like they do the same. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ClearerControlsUITest {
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
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.getScene().getStylesheets().addAll(Themes.current());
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

    private static final String AES_256 = "000102030405060708090A0B0C0D0E0F101112131415161718191A1B1C1D1E1F";

    /** In the narrowest window two columns leave room for some forty characters. */
    @ParameterizedTest
    @CsvSource({"Symmetric Ciphers, symmetricKeyField", "AES Key Wrap, keyWrapKekField", "DUKPT TDES / AES, dukptBdkField",
            "Message Authentication Codes, authMacKeyField", "Key Splitting (XOR), component1Field"})
    void theWholeKeyIsOnScreen(String page, String id) throws Exception {
        fx(() -> { stage.setWidth(1100); return null; });
        open(page);
        TextField key = (TextField) fx(() -> field(id));
        fx(() -> { key.setText("00"); return null; });
        settle();
        double one = fx(key::getHeight);
        fx(() -> { key.setText(AES_256); key.end(); return null; });
        settle();
        fx(() -> {
            assertTrue(WrappedValue.linesOf(key) >= 2, () -> "In " + key.getWidth());
            assertTrue(key.getHeight() > one + 8, () -> one + " and then " + key.getHeight());
            javafx.scene.text.Text text = (javafx.scene.text.Text) key.lookupAll(".text").stream().reduce((prompt, value) -> value).orElseThrow();
            assertEquals(AES_256, text.getText());
            javafx.geometry.Bounds shown = key.sceneToLocal(text.localToScene(text.getBoundsInLocal()));
            assertTrue(shown.getMinX() >= 0 && shown.getMaxX() <= key.getWidth() && shown.getMinY() >= 0 && shown.getMaxY() <= key.getHeight(),
                    () -> shown + " in " + key.getLayoutBounds());
            assertEquals(AES_256, key.getText());
            assertEquals(AES_256.length(), key.getCaretPosition());
            key.setText("00");
            return null;
        });
        settle();
        fx(() -> {
            assertEquals(1, WrappedValue.linesOf(key));
            assertEquals(one, key.getHeight(), 1);
            return null;
        });
    }

    @Test
    void aVeryLongValueGoesBackToOneLine() throws Exception {
        open("AES Key Wrap");
        TextField data = (TextField) fx(() -> field("keyWrapDataField"));
        double one = fx(data::getHeight);
        fx(() -> { data.setText("00".repeat(1000)); return null; });
        settle();
        fx(() -> {
            assertEquals(1, WrappedValue.linesOf(data));
            assertEquals(one, data.getHeight(), 1);
            return null;
        });
    }

    /** With the size that was chosen they are broken in two, and the smallest is not for a text that has no lines to keep. */
    @Test
    void theLinesOfAPemStayWholeWhenTheyCan() throws Exception {
        fx(() -> { stage.setWidth(1400); return null; });
        open("Parse Certificate");
        fx(() -> { field("certInputArea").setText("no PEM"); return null; });
        settle();
        assertEquals("-fx-font-size: 13px;", fx(() -> field("certInputArea").getStyle()));
        example();
        settle();
        fx(() -> {
            TextInputControl area = field("certInputArea");
            double size = Double.parseDouble(area.getStyle().replaceAll("[^0-9.]", ""));
            assertTrue(size >= 11 && size <= 13, area.getStyle());
            javafx.scene.text.Text line = new javafx.scene.text.Text("0".repeat(64));
            line.setFont(javafx.scene.text.Font.font(area.getFont().getFamily(), size));
            assertTrue(line.getLayoutBounds().getWidth() <= area.getWidth() - 18, () -> line.getLayoutBounds().getWidth() + " in " + area.getWidth());
            return null;
        });
    }

    /** Beside «Clear», one was taken for the other. */
    @Test
    void theDefaultChoicesAreRestoredFromTheMenu() throws Exception {
        open("Symmetric Ciphers");
        example();
        fx(() -> {
            List<String> shown = new ArrayList<>();
            ShownNodes.visit(node("pageToolsDock"), node -> { if (node instanceof Button button) shown.add(button.getText()); });
            assertEquals(List.of("module.wallet.loadExample", "module.common.clear").stream().map(key -> I18nService.getInstance().text(key)).toList(), shown);
            return null;
        });
        MenuItem reset = fx(() -> menuItem("resetPageMenuItem"));
        fx(() -> { reset.fire(); return null; });
        settle();
        assertEquals("CBC", fx(() -> this.<String>list("cipherModeCombo").getValue()));
        undo();
        assertEquals("GCM", fx(() -> this.<String>list("cipherModeCombo").getValue()));
        // A page without choices has nothing to go back to.
        open("AES Key Wrap");
        fx(() -> { reset.fire(); return null; });
        assertEquals(I18nService.getInstance().text("page.reset.none"), fx(() -> ((javafx.scene.control.Label) node("statusLabel")).getText().replaceAll("^[^A-Za-z]*| · .*$", "")));
    }

    private MenuItem menuItem(String id) {
        return ((MenuBar) ShownNodes.first(stage.getScene().getRoot(), MenuBar.class::isInstance)).getMenus().stream()
                .flatMap(menu -> menu.getItems().stream()).filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
    }

    @Test
    void theValueOfAReportIsCopiedFromOneButton() throws Exception {
        open("AES Key Wrap");
        example();
        run();
        fx(() -> {
            String value = ResultCard.findShown(node("contentContainer")).mainValue();
            assertNotNull(value);
            List<Button> copies = new ArrayList<>();
            ShownNodes.visit(ResultCard.findShown(node("contentContainer")), node -> {
                if (node instanceof Button button && button.getText().equals(I18nService.getInstance().text("resultPanel.action.copy"))) copies.add(button);
            });
            assertEquals(1, copies.size());
            copies.get(0).fire();
            assertEquals(value, javafx.scene.input.Clipboard.getSystemClipboard().getString());
            return null;
        });
    }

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
