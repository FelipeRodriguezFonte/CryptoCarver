package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardShelfManager;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.SessionExport;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** The Shelf beside the page: saving a whole operation and filling the fields of another with it. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ShelfPanelUITest {
    private static final String KEY = "000102030405060708090A0B0C0D0E0F101112131415161718191A1B1C1D1E1F";
    private static final String NONCE = "00010203040506070809CAFE";

    private ModernMainController controller;
    private Parent root;
    private Stage stage;

    @BeforeEach
    void open() throws Exception {
        try { javafx.application.Platform.startup(() -> { }); } catch (IllegalStateException running) { /* another test started it */ }
        fx(() -> {
            javafx.application.Platform.setImplicitExit(false);
            ClipboardShelfManager.getInstance().clear();
            var loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            stage = new Stage();
            stage.setScene(new Scene(root, 1400, 900));
            stage.show();
            controller.navigateTo("Symmetric Ciphers");
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        fx(() -> { ClipboardShelfManager.getInstance().clear(); stage.close(); return null; });
    }

    @Test
    void anOperationIsSavedWholeAndFillsTheFieldsOfAnotherWithoutLeavingIt() throws Exception {
        encrypt();
        fx(() -> { controller.addCurrentResultToShelf(); return null; });
        List<ClipboardEntry> saved = ClipboardShelfManager.getInstance().getEntries();
        assertTrue(saved.stream().map(ClipboardEntry::getLabel).toList().containsAll(List.of("Key", "IV / Nonce", "Ciphertext", "Authentication tag")), saved.toString());
        assertEquals(1, saved.stream().map(ClipboardEntry::getGroup).distinct().count(), "All of it is one operation");

        fx(() -> {
            field("symmetricKeyField").clear();
            field("ivField").clear();
            if (root.lookup("#shelfPanelRows") == null || !root.lookup("#inspectorPanel").isVisible()) controller.handleToggleShelfPanel();
            return null;
        });
        put("symmetricKeyField", "Key");
        assertEquals(KEY, fx(() -> field("symmetricKeyField").getText()));
        put("ivField", "IV / Nonce");
        assertEquals(NONCE, fx(() -> field("ivField").getText()));
    }

    /** Stretched over the window, a notice nobody sees the size of would take every click for eight seconds. */
    @Test
    void theNoticeWithTheUndoLeavesTheRestOfTheWindowFree() throws Exception {
        fx(() -> { save("Session Key", KEY); ToastService.show(root, "Saved", () -> { }); return null; });
        fx(() -> {
            stage.getScene().getStylesheets().add(ToastService.class.getResource("/css/styles.css").toExternalForm());
            root.applyCss();
            root.layout();
            javafx.scene.layout.Region notice = (javafx.scene.layout.Region) root.lookup(".cc-toast");
            assertTrue(notice.getHeight() < 60 && notice.getWidth() < 300, notice.getWidth() + " x " + notice.getHeight());
            assertTrue(notice.getBoundsInParent().getMinY() > 780, "It goes at the foot of the window");
            assertNotNull(notice.getBackground(), "Without a background it cannot be read over the page");
            return null;
        });
    }

    @Test
    void theChosenFieldIsForgottenWithItsPage() throws Exception {
        fx(() -> {
            if (root.lookup("#shelfPanelRows") == null || !root.lookup("#inspectorPanel").isVisible()) controller.handleToggleShelfPanel();
            field("ivField").requestFocus();
            return null;
        });
        until(() -> target().contains("IV"));
        fx(() -> { controller.navigateTo("Recent Operations"); return null; });
        until(() -> !target().contains("IV"));
    }

    private String target() { return ((javafx.scene.control.Label) root.lookup("#shelfPanelTarget")).getText(); }

    @Test
    void onlyKeysOfTheSizeThatTheAlgorithmAsksForSuitItsField() throws Exception {
        fx(() -> {
            save("KBPK", "0123456789ABCDEFFEDCBA9876543210");
            save("Session Key", KEY);
            if (root.lookup("#shelfPanelRows") == null || !root.lookup("#inspectorPanel").isVisible()) controller.handleToggleShelfPanel();
            field("symmetricKeyField").requestFocus();
            return null;
        });
        until(() -> !suiting().isEmpty());
        assertEquals(List.of("Session Key"), fx(() -> suiting().stream().map(row -> ((ClipboardEntry) row.getUserData()).getLabel()).toList()));
    }

    @Test
    void whatIsDeletedCanBeBroughtBackInItsPlace() throws Exception {
        ClipboardShelfManager shelf = ClipboardShelfManager.getInstance();
        fx(() -> { save("First", "0011223344556677"); save("Second", "8899AABBCCDDEEFF"); return null; });
        List<String> before = shelf.getEntries().stream().map(ClipboardEntry::getLabel).toList();
        List<ClipboardEntry> removed = shelf.removeEntries(List.of(shelf.getEntries().get(1).getId()));
        assertEquals(1, shelf.getEntries().size());
        shelf.restoreEntries(removed);
        assertEquals(before, shelf.getEntries().stream().map(ClipboardEntry::getLabel).toList());
    }

    /** Whoever hides the values on the screen cannot take them out by mistake. */
    @Test
    void theExportOffersTheKeysOnlyWhenTheScreenShowsThem() throws Exception {
        AppSettings settings = AppSettings.getInstance();
        SecretVisibilityProfile before = settings.getSecretVisibilityProfile();
        try {
            for (SecretVisibilityProfile profile : SecretVisibilityProfile.values()) {
                boolean everything = profile == SecretVisibilityProfile.FULL_LAB;
                fx(() -> {
                    settings.setSecretVisibilityProfile(profile);
                    SessionExportForm form = new SessionExportForm(List.of(SessionExport.Format.JSON), AppSettings.getInstance().getSecretVisibilityProfile());
                    CheckBox keys = (CheckBox) form.lookup("#sessionExportKeys");
                    assertEquals(everything, keys.isSelected());
                    assertEquals(!everything, keys.isDisabled());
                    assertEquals(List.of(SessionExport.Format.JSON), form.formats());
                    assertEquals(new SessionExport.Scope(everything, everything), form.scope());
                    keys.setSelected(false);
                    assertEquals(new SessionExport.Scope(false, everything), form.scope());
                    return null;
                });
            }
        } finally {
            fx(() -> { settings.setSecretVisibilityProfile(before); return null; });
        }
    }

    /** Several formats at once are several files with one name, and nothing in the folder is written over. */
    @Test
    void severalFormatsAreSavedTogether(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        List<SessionExport.Format> both = List.of(SessionExport.Format.HTML, SessionExport.Format.CSV);
        fx(() -> {
            SessionExportForm form = new SessionExportForm(both, SecretVisibilityProfile.FULL_LAB);
            Label where = (Label) form.lookup("#sessionExportWhere");
            String several = where.getText();
            assertEquals(both, form.formats());
            ((CheckBox) form.lookup("#sessionExport_html")).setSelected(false);
            assertEquals(List.of(SessionExport.Format.CSV), form.formats());
            assertFalse(form.isEmpty().get());
            assertNotEquals(several, where.getText());
            ((CheckBox) form.lookup("#sessionExport_csv")).setSelected(false);
            assertTrue(form.isEmpty().get());
            return null;
        });
        java.nio.file.Files.writeString(folder.resolve("name.csv"), "mine");
        SessionExport.Scope scope = new SessionExport.Scope(true, true);
        List<java.nio.file.Path> files = SessionExportDialog.writeAll(folder, "name", both, scope, (chosen, now) -> SessionExport.of(List.of(), chosen, now));
        assertEquals(List.of("name-2.html", "name-2.csv"), files.stream().map(file -> file.getFileName().toString()).toList());
        assertEquals("mine", java.nio.file.Files.readString(folder.resolve("name.csv")));
        assertTrue(java.nio.file.Files.readString(files.get(0)).startsWith("<!"));
    }

    // ---- Steps -------------------------------------------------------------------------------

    private void encrypt() throws Exception {
        fx(() -> {
            field("symmetricKeyField").setText(KEY);
            select("symmetricAlgorithmCombo", "AES-256");
            select("cipherModeCombo", "GCM");
            field("ivField").setText(NONCE);
            ((TextArea) root.lookup("#cipherInputArea")).setText("CryptoCarver example");
            return null;
        });
        fx(() -> { MainAction.find(root.lookup("#cipherActionDock"), root.lookup("#contentContainer")).ifPresent(Button::fire); return null; });
        until(() -> ((TextInputControl) root.lookup("#cipherOutputArea")).getText().length() == 40);
    }

    private void put(String fieldId, String label) throws Exception {
        fx(() -> { field(fieldId).requestFocus(); return null; });
        until(() -> suiting().stream().anyMatch(row -> ((ClipboardEntry) row.getUserData()).getLabel().equals(label)));
        fx(() -> {
            Node row = suiting().stream().filter(one -> ((ClipboardEntry) one.getUserData()).getLabel().equals(label)).findFirst().orElseThrow();
            Button put = (Button) ((javafx.scene.layout.Pane) row).getChildren().get(0);
            put.fire();
            return null;
        });
    }

    private List<Node> suiting() {
        VBox rows = (VBox) root.lookup("#shelfPanelRows");
        return rows == null ? List.of() : new ArrayList<>(rows.getChildren()).stream().filter(row -> row.getStyleClass().contains("shelf-row-suits")).toList();
    }

    private static void save(String label, String value) {
        ClipboardShelfManager.getInstance().addEntry(new ClipboardEntry(label, value, ClipboardEntry.Format.HEX, Classification.SECRET, "Example", null));
    }

    private TextField field(String id) { return (TextField) root.lookup("#" + id); }

    @SuppressWarnings("unchecked")
    private void select(String id, String value) { ((javafx.scene.control.ComboBox<String>) root.lookup("#" + id)).setValue(value); }

    private static void until(BooleanSupplier done) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!fx(done::getAsBoolean)) {
            if (System.nanoTime() > end) fail("It did not happen in time");
            Thread.sleep(50);
        }
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        CompletableFuture<T> done = new CompletableFuture<>();
        javafx.application.Platform.runLater(() -> {
            try { done.complete(action.call()); } catch (Throwable error) { done.completeExceptionally(error); }
        });
        return done.get(30, TimeUnit.SECONDS);
    }
}
