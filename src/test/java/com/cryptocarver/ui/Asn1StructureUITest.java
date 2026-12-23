package com.cryptocarver.ui;

import com.cryptocarver.asn1.ASN1Parser;
import com.cryptocarver.asn1.ASN1TreeNode;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeTableView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** The structure of some ASN.1 data: what it is made of, how to find something in it, and one element at a time. */
@Tag("ui")
class Asn1StructureUITest {
    /** SEQUENCE { INTEGER 42, UTF8String "Hello", OID sha256WithRSAEncryption, SEQUENCE { INTEGER 2^64 } } */
    private static final String DATA = "302202012A0C0548656C6C6F06092A864886F70D01010B300B0209010000000000000000".toUpperCase();

    private Parent page;
    private final List<UserFacingError> errors = new ArrayList<>();

    @BeforeAll
    static void startToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); latch.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
    }

    @BeforeEach
    void open() throws Exception {
        fx(() -> {
            var loader = UiTestFxml.loader(getClass().getResource("/fxml/asn1.fxml"));
            page = loader.load();
            new Scene(page, 1200, 900);
            ((ASN1Controller) loader.getController()).init(new StatusReporter() {
                @Override public void updateStatus(String message) { }
                @Override public void showError(String title, String message) { fail(title + " " + message); }
                @Override public void showError(UserFacingError error) { errors.add(error); }
                @Override public void showInfo(String title, String message) { }
                @Override public void addToHistory(String operation, List<com.cryptocarver.model.OperationDetail> details) { }
                @Override public void updateInspector(String operation, byte[] input, byte[] output,
                                                      List<com.cryptocarver.model.OperationDetail> details) { }
                @Override public void publish(com.cryptocarver.model.OperationResult result) { }
            });
            page.applyCss();
            page.layout();
        });
    }

    @Test
    void showsEveryElementAndTheChosenOneWhole() throws Exception {
        parse(DATA);
        fx(() -> {
            assertEquals(6, tree().getExpandedItemCount());
            assertEquals(DATA, details().getText(), "First the whole structure");
            choose(2);
            assertEquals("Hello", details().getText(), "A text is read, and copied, without quotes");
            assertTrue(texts().contains("48656C6C6F"), "Its content " + texts());
            assertTrue(texts().contains("0C0548656C6C6F"), "And how it is encoded " + texts());
            choose(1);
            assertEquals("42", details().getText());
            choose(3);
            assertEquals("1.2.840.113549.1.1.11", details().getText());
            assertTrue(texts().contains("sha256WithRSAEncryption"), texts().toString());
            choose(5);
            assertEquals("18446744073709551616", details().getText(), "Numbers are not cut either");
        });
    }

    @Test
    void searchingLeavesWhatMatchesAndWhatItIsInsideOf() throws Exception {
        parse(DATA);
        fx(() -> {
            for (String words : List.of("hello", "rsa", "0C 05 48", "18446744")) {
                this.<TextField>node("asn1SearchField").setText(words);
                assertTrue(Asn1ElementText.matches(tree().getSelectionModel().getSelectedItem().getValue(), words), words);
            }
            assertEquals(3, tree().getExpandedItemCount(), "The number, its sequence and the structure");
            this.<TextField>node("asn1SearchField").setText("nothing like this");
            assertEquals(0, tree().getExpandedItemCount());
            this.<TextField>node("asn1SearchField").clear();
            assertEquals(6, tree().getExpandedItemCount());
        });
    }

    @Test
    void validBerIsNotAnAlarmAndItsCanonicalFormTakesThePlaceOfTheElement() throws Exception {
        parse("30810302012A");
        fx(() -> {
            assertTrue(this.<Label>node("asn1StatusLabel").getText().endsWith(I18nService.getInstance().text("module.asn1.form.ber")));
            assertTrue(errors.isEmpty(), errors.toString());
            this.<Button>node("help_handleCanonicalizeASN1Der").fire();
            assertEquals("300302012A", this.<TextArea>node("asn1CanonicalArea").getText());
            assertFalse(this.<Button>node("asn1EditButton").isVisible(), "It is not an element to edit");
            choose(1);
            assertEquals("42", details().getText());
            assertTrue(this.<TextArea>node("asn1CanonicalArea").getText().isEmpty());
            assertTrue(this.<Button>node("asn1EditButton").isVisible());
        });
    }

    @Test
    void aFormatThatDoesNotMatchTheTextIsCorrectedAndWhatIsNotAsn1LeavesNothingBehind() throws Exception {
        parse(DATA);
        parse("-----BEGIN DATA-----\nMAMCASo=\n-----END DATA-----");
        fx(() -> {
            assertEquals("Base64 (PEM)", this.<ComboBox<String>>node("asn1InputFormatCombo").getValue());
            assertEquals("300302012A", details().getText());
            this.<ComboBox<String>>node("asn1InputFormatCombo").setValue("Hexadecimal");
        });
        parse("30ZZ");
        fx(() -> {
            assertEquals(1, errors.size());
            assertEquals("asn1InputArea", errors.get(0).fieldKey());
            assertEquals("", details().getText());
            assertNull(tree().getRoot());
        });
    }

    @Test
    void theElementsOfACertificateHaveTheirOwnNames() throws Exception {
        var keys = java.security.KeyPairGenerator.getInstance("RSA");
        keys.initialize(2048);
        var pair = keys.generateKeyPair();
        var name = new org.bouncycastle.asn1.x500.X500Name("CN=Invented");
        var from = java.util.Date.from(java.time.Instant.parse("2026-01-01T00:00:00Z"));
        byte[] certificate = new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(name, java.math.BigInteger.TEN, from,
                java.util.Date.from(java.time.Instant.parse("2027-01-01T00:00:00Z")), name, pair.getPublic())
                .build(new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withRSA").build(pair.getPrivate())).getEncoded();
        ASN1TreeNode fields = ASN1Parser.parse(certificate).getChildren().get(0);
        assertEquals(List.of("version", "serialNumber", "signature", "issuer", "validity", "subject", "subjectPublicKeyInfo"),
                fields.getChildren().stream().map(Asn1ElementText::shortName).toList());
        assertEquals("INTEGER", Asn1ElementText.type(fields.getChildren().get(1)));
        assertEquals("[0] EXPLICIT", Asn1ElementText.type(fields.getChildren().get(0)));
    }

    private interface Action { void run() throws Exception; }

    private static void fx(Action action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable thrown) {
                failure.set(thrown);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get().getMessage(), failure.get());
    }

    // ---- The page ----------------------------------------------------------------------------

    private void parse(String data) throws Exception {
        fx(() -> {
            this.<TextArea>node("asn1InputArea").setText(data);
            this.<Button>node("help_handleParseASN1").fire();
            page.applyCss();
            page.layout();
        });
    }

    private void choose(int row) { tree().getSelectionModel().select(row); }

    private TreeTableView<ASN1TreeNode> tree() { return node("asn1TreeView"); }

    private TextArea details() { return node("asn1DetailsArea"); }

    /** What the card says besides the value. */
    private List<String> texts() {
        page.applyCss();
        page.layout();
        return this.<ResultCard>node("asn1ElementCard").lookupAll(".result-part").stream().map(text -> ((Label) text).getText()).toList();
    }

    @SuppressWarnings("unchecked")
    private <T> T node(String id) {
        T found = (T) page.lookup("#" + id);
        assertNotNull(found, id);
        return found;
    }
}
