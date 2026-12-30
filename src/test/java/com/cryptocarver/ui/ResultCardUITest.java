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
import javafx.scene.control.TextArea;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextInputControl;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The panel with what a page returns: the value is always ready to be reused, however it is drawn. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ResultCardUITest {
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
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 1500, 900));
            stage.show();
        });
        settle();
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            if (root != null) ((Stage) root.getScene().getWindow()).close();
        });
    }

    @Test
    void theCiphertextIsContinuousUnlessGroupingIsAskedFor() throws Exception {
        encrypt("Transferencia de prueba para cifrar", "CBC");
        fx(() -> {
            assertFalse(AppSettings.getInstance().isGroupResultBytes());
            assertFalse(grouping().isSelected());
            assertTrue(visible("cipherOutputArea").getText().matches("[0-9A-F]{96}"), visible("cipherOutputArea").getText());
            assertFalse(grouped().isVisible());
            explain().fire();
            assertEquals(List.of(), spacedSteps(), "Nothing on the card has blanks inside a value");
        });
    }

    @Test
    void groupingOnlyChangesHowTheValueIsDrawn() throws Exception {
        encrypt("Transferencia de prueba para cifrar", "CBC");
        fx(() -> {
            TextInputControl output = visible("cipherOutputArea");
            String value = output.getText();
            explain().fire();
            grouping().fire();

            assertTrue(grouped().isVisible());
            assertTrue(grouped().getText().startsWith(value.substring(0, 8) + " " + value.substring(8, 16) + " "), grouped().getText());
            assertFalse(spacedSteps().isEmpty(), "The steps follow the same choice");
            assertTrue(AppSettings.getInstance().isGroupResultBytes());

            assertEquals(value, output.getText());
            assertEquals(value, controller.shownResultText(), "What Copy, Use in and Explain take");
            grouped().selectRange(0, 17);
            assertEquals(value.substring(0, 16), grouped().selectedValue());
            assertEquals(value.substring(0, 16), output.getSelectedText());
            grouped().selectAll();
            assertEquals(value, grouped().selectedValue());
            this.<Button>node("cipherUseResultButton").fire();
            assertEquals(value, visible("cipherInputArea").getText());

            grouping().fire();
            assertFalse(grouped().isVisible());
            assertEquals(List.of(), spacedSteps());
        });
    }

    @Test
    void copyingKeepsTheSpacesOnlyWhenTheEditMenuSaysSo() throws Exception {
        encrypt("Transferencia de prueba para cifrar", "CBC");
        String[] before = new String[1];
        fx(() -> before[0] = copied());
        try { fx(() -> {
            String value = visible("cipherOutputArea").getText();
            String spaced = value.replaceAll("(.{8})(?=.)", "$1 ");
            javafx.scene.control.CheckMenuItem asShown = asShown();
            assertFalse(asShown.isSelected(), "Joined, unless it is asked for");
            controller.handleCopyOutput();
            assertEquals(value, copied());

            grouping().fire();
            controller.handleCopyOutput();
            assertEquals(value, copied());
            assertTrue(this.<javafx.scene.control.Label>node("statusLabel").getText().contains(I18nService.getInstance().text("status.outputCopiedJoined")), "Who sees spaces and does not get them is told");

            asShown.setSelected(true);
            asShown.getOnAction().handle(null);
            assertTrue(AppSettings.getInstance().isCopyResultAsShown());
            controller.handleCopyOutput();
            assertEquals(spaced, copied());
            grouped().selectRange(0, 13);
            grouped().copy();
            assertEquals(spaced.substring(0, 13), copied());
            assertEquals(value, controller.shownResultText(), "Use in, Shelf and Explain go on taking the value");

            grouping().fire();
            controller.handleCopyOutput();
            assertEquals(value, copied(), "Without spaces on screen there are none to copy");
        }); } finally {
            // Whoever runs the tests goes on having what they had copied.
            fx(() -> { if (before[0] != null) ReportView.copy(before[0]); });
        }
    }

    private javafx.scene.control.CheckMenuItem asShown() throws Exception {
        var field = ModernMainController.class.getDeclaredField("copyAsShownMenuItem");
        field.setAccessible(true);
        return (javafx.scene.control.CheckMenuItem) field.get(controller);
    }

    private static String copied() { return javafx.scene.input.Clipboard.getSystemClipboard().getString(); }

    @Test
    void groupingIsNotOfferedForWhatIsNotHexadecimal() throws Exception {
        encrypt("Transferencia de prueba para cifrar", "CBC");
        fx(() -> assertTrue(grouping().isVisible()));
        choose("outputFormatCombo", "Base64");
        run("cipherContainerController", "handleSymmetricEncrypt");
        fx(() -> assertFalse(grouping().isVisible()));
    }

    @Test
    void anAuthenticatedEncryptionGivesEachValueByItself() throws Exception {
        encrypt("hola", "GCM");
        fx(() -> {
            String ciphertext = visible("cipherOutputArea").getText();
            assertTrue(ciphertext.matches("[0-9A-F]{8}"), ciphertext);
            List<String> parts = card().lookupAll(".result-part").stream().map(node -> ((Label) node).getText()).toList();
            assertEquals(2, parts.size());
            assertTrue(parts.get(0).matches("[0-9A-F]{32}"), parts.toString());
            assertEquals(ciphertext + parts.get(0), parts.get(1));
        });
    }

    @Test
    void eachFormatIsBesideItsFieldAndGoesBackToTheBarElsewhere() throws Exception {
        for (String operation : List.of("Symmetric Ciphers", "Hashing", "Asymmetric Ciphers", "Digital Signatures", "Message Authentication Codes")) {
            page(operation, Map.of());
            fx(() -> {
                assertFalse(root.lookup("#formatFlowBar").isVisible(), operation);
                assertSame(card().formatSlot(), root.lookup("#outputFormatCombo").getParent(), operation);
                assertTrue(inside(root.lookup("#inputFormatCombo"), root.lookup("#contentContainer")), operation);
            });
        }
        page("Key Generation", Map.of());
        fx(() -> {
            javafx.scene.layout.Pane bar = node("formatFlowBar");
            assertFalse(bar.isVisible());
            List<String> ids = bar.getChildren().stream().map(Node::getId).filter(java.util.Objects::nonNull).toList();
            assertTrue(ids.indexOf("inputFormatCombo") >= 0 && ids.indexOf("inputFormatCombo") < ids.indexOf("outputFormatCombo"), ids.toString());
        });
    }

    @Test
    void theWarningIsAboutWhatWasUsed() throws Exception {
        encrypt("hola", "CBC");
        fx(() -> assertTrue(advice().contains("CBC") && advice().contains("GCM"), advice()));
        encrypt("hola", "GCM");
        fx(() -> assertTrue(advice().contains("nonce"), advice()));
        hash("hola");
        fx(() -> assertEquals("", advice()));
        choose("hashAlgorithmCombo", "MD5");
        run("genericContainerController", "handleCalculateHash");
        fx(() -> assertTrue(advice().contains("MD5"), advice()));
    }

    @Test
    void aMissingKeyOrIvIsMarkedAndFocused() throws Exception {
        page("Symmetric Ciphers", Map.of("cipherInputArea", "hola"));
        choose("symmetricAlgorithmCombo", "AES-128");
        choose("cipherModeCombo", "CBC");
        run("cipherContainerController", "handleSymmetricEncrypt");
        fx(() -> assertMarked("symmetricKeyField"));
        fx(() -> visible("symmetricKeyField").setText("00112233445566778899AABBCCDDEEFF"));
        run("cipherContainerController", "handleSymmetricEncrypt");
        fx(() -> assertMarked("ivField"));
    }

    @Test
    void aCheckAnswersYesOrNoInsteadOfLeavingTheOldValue() throws Exception {
        page("Message Authentication Codes", Map.of("authInputArea", "hola", "authMacKeyField", "00112233445566778899AABBCCDDEEFF"));
        run("authenticationContainerController", "handleGenerateMAC");
        fx(() -> {
            String mac = card().getOutput().getText();
            assertTrue(mac.matches("[0-9A-F]+"), mac);
            assertEquals("", verdict());
            macToVerify().setText(mac);
        });
        run("authenticationContainerController", "handleVerifyMAC");
        fx(() -> {
            assertEquals(I18nService.getInstance().text("resultCard.valid"), verdict());
            assertTrue(card().lookup(".result-verdict").getStyleClass().contains("passed"));
            assertEquals("", card().getOutput().getText());
            macToVerify().setText("00".repeat(macToVerify().getText().length() / 2));
        });
        run("authenticationContainerController", "handleVerifyMAC");
        fx(() -> {
            assertEquals(I18nService.getInstance().text("resultCard.invalid"), verdict());
            assertTrue(card().lookup(".result-verdict").getStyleClass().contains("failed"));
        });
    }

    @Test
    void whatIsReusedFromAReportIsTheValueInside() throws Exception {
        page("Clear PIN Blocks", Map.of("pinField", "1234", "panFieldEncode", "4123456789012345"));
        run("paymentsContainerController", "handleEncodePinBlock");
        fx(() -> {
            assertTrue(card().getOutput().getText().contains("041200A9876FEDCB"), card().getOutput().getText());
            assertEquals("041200A9876FEDCB", controller.shownResultText());
        });
        page("CVV Operations", Map.of("cvkAField", "0123456789ABCDEF", "cvkBField", "FEDCBA9876543210",
                "panFieldCvv", "4123456789012345", "expiryDateField", "2512", "serviceCodeField", "101"));
        run("paymentsContainerController", "handleGenerateCvv");
        fx(() -> assertEquals("351", controller.shownResultText()));
    }

    @Test
    void aReportIsDrawnWithItsValueAboveAndItsTextIsOneClickAway() throws Exception {
        page("Clear PIN Blocks", Map.of("pinField", "1234", "panFieldEncode", "4123456789012345"));
        run("paymentsContainerController", "handleEncodePinBlock");
        fx(() -> {
            assertEquals("041200A9876FEDCB", ((Label) card().lookup(".result-main")).getText());
            assertTrue(reportNames().contains("PAN"), reportNames().toString());
            assertFalse(reportNames().contains("PIN block"), "it is above, with its name");
            assertEquals(0, card().getOutput().getParent().isManaged() ? 1 : 0, "the text leaves its place to the drawing");
            this.<CheckBox>style(".result-as-text").setSelected(true);
            assertTrue(card().getOutput().getParent().isManaged());
            assertFalse(shown(card().lookup(".result-main")));
            assertFalse(shown(card().lookup(".report-view")));
            this.<CheckBox>style(".result-as-text").setSelected(false);
            assertTrue(shown(card().lookup(".report-view")));
        });
    }

    @Test
    void aReportAsTextOrInTheShelfIsInTheLanguageOfTheInterface() throws Exception {
        page("Clear PIN Blocks", Map.of("pinField", "1234", "panFieldEncode", "4123456789012345"));
        run("paymentsContainerController", "handleEncodePinBlock");
        com.cryptocarver.model.ClipboardShelfManager shelf = com.cryptocarver.model.ClipboardShelfManager.getInstance();
        fx(() -> {
            shelf.clear();
            javafx.scene.control.TextArea area = card().getOutput();
            String spanish = ReportText.readable(area.getText());
            assertFalse(spanish.equals(area.getText()));
            area.setContextMenu(new ResultViewerCoordinator(new ResultAreaTracker(), null, null, null, null, null, null, null, null, null,
                    null, null, null, null, null).createContextMenu(area));
            this.<CheckBox>style(".result-as-text").setSelected(true);
            javafx.scene.control.TextArea read = card().lookupAll(".text-area").stream().map(javafx.scene.control.TextArea.class::cast)
                    .filter(one -> one != area && shown(one)).findFirst().orElseThrow();
            assertEquals(spanish, read.getText());
            assertSame(area.getContextMenu(), read.getContextMenu());
            assertEquals(List.of("Abrir en el visor ampliado", "Guardar en el Shelf", "Copiar todo", "Copiar", "Seleccionar todo"),
                    read.getContextMenu().getItems().stream().map(javafx.scene.control.MenuItem::getText).filter(java.util.Objects::nonNull).toList());
            read.selectRange(0, 5);
            assertEquals(spanish.substring(0, 5), card().selectedIn(area), "What is saved or copied of it is what is seen");
        });
        page("Modular Arithmetic", Map.of("modOperandAField", "0B", "modOperandBField", "11", "modModulusField", "3D"));
        run("genericContainerController", "handleModularCalculate");
        fx(() -> {
            String written = card().getOutput().getText();
            String spanish = ReportText.readable(written);
            assertTrue(written.startsWith("Operation: ") && spanish.startsWith("Operación: "), written + spanish);
            controller.handleAddCurrentOutputToShelf();
            List<String> saved = shelf.getEntries().stream().map(com.cryptocarver.model.ClipboardEntry::getValue).toList();
            assertTrue(saved.contains(spanish) && !saved.contains(written), saved.toString());
            controller.handleAddCurrentOutputToShelf();
            assertEquals(saved.size(), shelf.getEntries().size(), "It is the same one");
        });
        page("Clipboard Shelf", Map.of());
        fx(() -> {
            javafx.scene.control.TableView<?> table = node("shelfTable");
            List<String> cells = new java.util.ArrayList<>();
            for (int row = 0; row < table.getItems().size(); row++) {
                for (var column : table.getColumns()) cells.add(String.valueOf(column.getCellData(row)));
            }
            assertTrue(cells.containsAll(List.of("Informe", "Texto", "Público", "Sensible")), cells.toString());
            shelf.clear();
        });
    }

    @Test
    void aDecryptedMessageIsNeverTakenForAReport() throws Exception {
        page("Clear PIN Blocks", Map.of());
        fx(() -> {
            String message = "Status: Valid\nName: Ana";
            ResultCard.showData(card().getOutput(), message);
            assertFalse(shown(this.style(".result-as-text")));
            assertFalse(shown(card().lookup(".report-view")));
            assertTrue(card().getOutput().getParent().isManaged());
            assertEquals(message, controller.shownResultText());
            card().getOutput().setText("Status: Valid\nName: Ana\nKey: 00");
            assertTrue(shown(card().lookup(".report-view")), "and what an operation writes after it is one again");
        });
    }

    @Test
    void whatAReportConcludesIsSaidAboveIt() throws Exception {
        page("Check Digits", Map.of("checkDigitInput", "79927398713"));
        run("genericContainerController", "handleValidateCheckDigit");
        fx(() -> assertTrue(card().getOutput().getText().contains("VALID")));
        fx(() -> {
            javafx.scene.control.TextArea area = card().getOutput();
            area.setText("CHAIN VALIDATION: ❌ INVALID\n\nMessage: Chain is empty\nPath Length: 0");
            assertEquals("✗ Validación de la cadena: no válida", verdict());
            assertTrue(card().lookup(".result-verdict").getStyleClass().contains("failed"));
            assertEquals(List.of("Mensaje", "Longitud de la ruta"), reportNames());
            I18nService.getInstance().setPreference(LanguagePreference.EN);
        });
        settle();
        fx(() -> assertEquals("✗ Chain validation: INVALID", verdict()));
    }

    @Test
    void aValueWithoutRoomBesideItsNameGoesUnderIt() throws Exception {
        fx(() -> {
            ReportView view = new ReportView();
            view.show(List.of(new ReportText.Row("BDK", "0123456789ABCDEFFEDCBA9876543210", ReportText.Tone.PLAIN)));
            new Scene(new javafx.scene.layout.Pane(view));
            view.applyCss();
            Parent row = (Parent) view.getChildren().get(0);
            for (double width : new double[] {700, 330}) {
                view.resize(width, view.prefHeight(width));
                view.layout();
                Node name = row.lookup(".report-name");
                Node value = row.lookup(".report-value").getParent();
                boolean beside = value.getLayoutX() > name.getLayoutX();
                assertEquals(width == 700, beside, "at " + width);
                if (!beside) assertTrue(value.getLayoutY() >= name.getLayoutY() + name.getLayoutBounds().getHeight());
                assertTrue(value.getBoundsInParent().getMaxY() <= row.getLayoutBounds().getHeight() + 1, "nothing is cut at " + width);
            }
        });
    }

    @Test
    void theHeaderOfAKeyBlockIsDrawnInRowsAndGoesOnBeingATableAsText() throws Exception {
        page("TR-31 Key Blocks", Map.of());
        fx(() -> {
            Node page = root.lookup("#tr31KbpkImportField");
            while (!(page instanceof javafx.scene.control.TabPane)) page = page.getParent();
            ((javafx.scene.control.TabPane) page).getSelectionModel().select(1);
            this.<TextInputControl>node("tr31KeyBlockField").setText("D0144V0TG00S0000EA3E8282521A485E04253732E0F8B4160866811DE116135C0628172FA600EA6C4C715D8B5EC1583253A58B153E30E128799DD3493CB14EE9EE171DE59D26C633");
        });
        fx(() -> this.<Button>node("help_handleTR31ParseHeader").fire());
        settle();
        fx(() -> {
            assertEquals(java.util.Set.of(), card().lookupAll(".report-view .report-layout"), "no table drawn with bars");
            assertTrue(reportNames().containsAll(List.of("Versión", "Uso de la clave", "Exportabilidad", "Datos cifrados de la clave")), reportNames()::toString);
            List<String> values = card().lookupAll(".report-view .report-value").stream().map(node -> ((Label) node).getText()).toList();
            assertTrue(values.contains("T · Triple DES"), values::toString);
            assertTrue(values.contains("799DD3493CB14EE9EE171DE59D26C633"), values::toString);
            assertTrue(card().lookupAll(".report-place").stream().anyMatch(node -> ((Label) node).getText().equals("5-6")), "where each field is");
            assertTrue(controller.shownResultText().matches("(?s).*\\n5-6 +\\| Uso de la clave +\\| V0 .*"), controller.shownResultText());
        });
    }

    @Test
    void aReportIsReadInTheNewLanguageAsSoonAsItChanges() throws Exception {
        ResultCard own = new ResultCard();
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            TextArea report = new TextArea();
            report.getStyleClass().add("result-report");
            own.setOutput(report);
            report.setText("Report\nAlgorithm: SHA-256\nLength: 32 bytes\n");
        });
        fx(() -> {
            assertEquals(List.of("Algorithm", "Length"), names(own));
            I18nService.getInstance().setPreference(LanguagePreference.ES);
        });
        fx(() -> assertEquals(List.of("Algoritmo", "Longitud"), names(own)));
    }

    @Test
    void aResultSaysWhichTabItCameFromWhenAnotherOneIsOpen() throws Exception {
        PageTabs tabs = new PageTabs();
        ResultCard own = new ResultCard();
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            own.setOutput(new TextArea());
            tabs.getTabs().addAll(new javafx.scene.control.Tab("Keys", new Label("a")), new javafx.scene.control.Tab("Message", new Label("b")));
            new javafx.scene.layout.HBox(new javafx.scene.layout.VBox(tabs), own);
            Label from = (Label) own.lookup(".result-earlier");
            tabs.getSelectionModel().select(1);
            assertFalse(from.isVisible(), "there is no result yet");
            tabs.getSelectionModel().select(0);
            own.getOutput().setText("00FF");
            tabs.getSelectionModel().select(1);
            assertTrue(from.isVisible());
            assertEquals("Result of “Keys”", from.getText());
            tabs.getSelectionModel().select(0);
            assertFalse(from.isVisible(), "it is back where it was made");
            tabs.getSelectionModel().select(1);
            own.getOutput().setText("AA");
            assertFalse(from.isVisible(), "this one was made here");
        });
    }

    private static List<String> names(Node view) {
        return view.lookupAll(".report-view .report-name").stream().map(node -> ((Label) node).getText()).toList();
    }

    private List<String> reportNames() {
        return card().lookupAll(".report-view .report-name").stream().map(node -> ((Label) node).getText()).toList();
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T style(String selector) { return (T) card().lookup(selector); }

    @Test
    void whatIsReusedIsOnScreenWhenTheOperationReturnsNoValueOfItsOwn() throws Exception {
        page("Check Digits", Map.of("checkDigitInput", "7992739871"));
        run("genericContainerController", "handleCalculateCheckDigit");
        fx(() -> assertEquals("79927398713", controller.shownResultText()));

        // This page never tells the shell what it returned.
        page("Format-Preserving Encryption", Map.of("fpeKeyField", "2B7E151628AED2A6ABF7158809CF4F3C", "fpeInputArea", "0123456789"));
        run("cipherContainerController", "handleFpeEncrypt");
        fx(() -> assertEquals("2433477484", controller.shownResultText()));

        // The inspector returns an explanation and no bytes.
        page("ASN.1 Decoder", Map.of("asn1InputArea", "3006020101020102"));
        fx(() -> this.<Button>node("help_handleParseASN1").fire());
        settle();
        fx(() -> {
            assertEquals(card().getOutput().getText(), controller.shownResultText());
            assertEquals("3006020101020102", controller.shownResultText(), "The element chosen, which is the whole structure");
        });
    }

    @Test
    void whatTheVisibilityHidesIsNotReusedFromAReportEither() throws Exception {
        for (var profile : List.of(com.cryptocarver.model.SecretVisibilityProfile.MASKED, com.cryptocarver.model.SecretVisibilityProfile.REDACTED)) {
            fx(() -> AppSettings.getInstance().setSecretVisibilityProfile(profile));
            page("Clear PIN Blocks", Map.of("pinField", "1234", "panFieldEncode", "4123456789012345"));
            run("paymentsContainerController", "handleEncodePinBlock");
            fx(() -> assertTrue(List.of("", "***MASKED***").contains(controller.shownResultText()), profile + " " + controller.shownResultText()));
        }
    }

    @Test
    void aPageWithSeveralOperationsShowsTheLastResultAndKeepsTheOthers() throws Exception {
        String key = "0123456789ABCDEFFEDCBA9876543210";
        page("PIN Utilities (Offset & PVV)", Map.of("genOffsetPvkField", key, "genOffsetPanField", "4123456789012345", "genOffsetPinField", "1234"));
        run("paymentsContainerController", "handleGenerateOffsetUtility");
        String offset = shownResult("genOffsetResultArea");
        fx(() -> assertEquals(List.of(), resultTabs(), "One result needs no tabs"));

        fx(() -> {
            // Each operation has its tab.
            for (Node node = visible("genOffsetPvkField"); node != null; node = node.getParent()) {
                if (node instanceof PageTabs tabs) { tabs.getSelectionModel().select(1); break; }
            }
        });
        page("PIN Utilities (Offset & PVV)", Map.of("genPvvPvkField", key, "genPvvPanField", "4123456789012345", "genPvvPinField", "1234", "genPvvKeyIndexField", "1"));
        run("paymentsContainerController", "handleGeneratePVVUtility");
        String pvv = shownResult("genPvvResultArea");
        assertTrue(offset.matches("\\d{4}") && pvv.matches("\\d{4}"), offset + " " + pvv);
        fx(() -> {
            assertEquals(List.of("Generar offset", "Generar PVV"), resultTabs().stream().map(javafx.scene.control.ToggleButton::getText).toList());
            assertTrue(resultTabs().get(1).isSelected());
            assertTrue(((Label) card().lookup(".input-info")).isVisible());
            resultTabs().get(0).fire();
        });
        fx(() -> {
            assertEquals("genOffsetResultArea", card().getOutput().getId());
            assertEquals(ReportText.readable(card().getOutput().getText()), controller.shownResultText(), "The PVV is not the value of what is on screen now");
            assertFalse(((Label) card().lookup(".input-info")).isVisible(), "The size is that of the PVV");
        });
    }

    @Test
    void theResultStaysInSightWhileALongFormIsScrolled() throws Exception {
        fx(() -> root.getScene().getWindow().setHeight(720));
        page("EMV Offline Data Authentication", Map.of());
        javafx.scene.control.ScrollPane scroll = node("mainScrollPane");
        fx(() -> {
            assertEquals(0, card().getTranslateY());
            scroll.setVvalue(scroll.getVmax());
        });
        settle();
        fx(() -> {
            javafx.geometry.Bounds window = scroll.localToScene(scroll.getLayoutBounds());
            javafx.geometry.Bounds shown = card().localToScene(card().getLayoutBounds());
            assertTrue(card().getTranslateY() > 0);
            assertTrue(shown.getMinY() >= window.getMinY() && shown.getMaxY() <= window.getMaxY() + 1, shown + " in " + window);
            scroll.setVvalue(0);
        });
        settle();
        fx(() -> assertEquals(0, card().getTranslateY()));
    }

    @Test
    void aTokenToCheckCanBeWrittenWhereItIsCreated() throws Exception {
        page("JWT (Signed)", Map.of());
        fx(() -> {
            javafx.scene.control.TextArea token = node("detachedTokenArea");
            assertTrue(token.isEditable());
            assertTrue(token.getPromptText().endsWith("Para verificar uno, pégalo."), token.getPromptText());
            assertFalse(this.<javafx.scene.control.TextArea>node("jwtDecodedPayloadArea").isEditable());
        });
    }

    @Test
    void aReportOfTheCheckStaysUnderItsVerdict() throws Exception {
        page("PIN Generation", Map.of("ibm3624PvkField", "0123456789ABCDEFFEDCBA9876543210", "ibm3624PanField", "4123456789012345",
                "ibm3624OffsetField", "0000", "ibm3624PinVerifyField", "0000"));
        run("paymentsContainerController", "handleVerifyIbm3624Pin");
        // Checking the same thing again leaves the same on screen.
        run("paymentsContainerController", "handleVerifyIbm3624Pin");
        fx(() -> {
            assertEquals(I18nService.getInstance().text("resultCard.report.invalid"), verdict());
            assertTrue(card().getOutput().getText().lines().count() > 3, card().getOutput().getText());
            assertTrue(card().getOutput().getParent().isVisible());
        });
    }

    /** The form of a signature is much longer than its result, which was read through a slot with an empty column below. */
    @Test
    void aSignatureTakesTheHeightOfItsPage() throws Exception {
        page("Digital Signatures", Map.of());
        fx(() -> visible("authOutputArea").setText("QVcNNL7K".repeat(43)));
        settle();
        fx(() -> {
            root.applyCss();
            root.layout();
            TextInputControl value = visible("authOutputArea");
            ResultCard card = ResultCard.findShown(root);
            javafx.scene.control.ScrollPane page = (javafx.scene.control.ScrollPane) root.lookup("#mainScrollPane");
            assertTrue(value.lookup(".text").getLayoutBounds().getHeight() + 10 < value.getHeight(), "The whole signature is in sight");
            assertTrue(card.getHeight() > card.prefHeight(card.getWidth()) + 50, "It takes what the form leaves");
            assertTrue(card.getHeight() <= page.getViewportBounds().getHeight(), "It can be read without scrolling the page");
            ResultCard.verdict((javafx.scene.control.TextArea) value, 4, true);
        });
        settle();
        fx(() -> {
            root.applyCss();
            root.layout();
            ResultCard card = ResultCard.findShown(root);
            assertEquals(card.prefHeight(card.getWidth()), card.getHeight(), 1, "A yes or a no needs no more room");
        });
    }

    @Test
    void aKeyShowsItsBeginningAndTheRestIsOneClickAway() throws Exception {
        page("RSA Key Generation", Map.of());
        press();
        for (long end = System.nanoTime() + 20_000_000_000L; System.nanoTime() < end; Thread.sleep(50)) {
            boolean[] there = {false};
            fx(() -> there[0] = card().hasResult());
            if (there[0]) break;
        }
        settle();
        fx(() -> {
            Label value = (Label) card().lookup(".result-main");
            assertTrue(value.getText().endsWith("…"), value.getText());
            assertFalse(value.getText().contains("-----END"), value.getText());
            assertTrue(controller.shownResultText().endsWith("-----END PUBLIC KEY-----"), "What is reused is the whole of it");
            javafx.scene.control.ToggleButton whole = card().lookupAll(".toggle-button").stream().map(javafx.scene.control.ToggleButton.class::cast)
                    .filter(button -> "Ver todo".equals(button.getText()) && shown(button)).findFirst().orElseThrow();
            whole.fire();
            assertTrue(value.getText().endsWith("-----END PUBLIC KEY-----"), value.getText());
            assertEquals("Ver menos", whole.getText());
        });
    }

    @Test
    void whatIsSaidOfAResultLeavesWithIt() throws Exception {
        encrypt("hola", "CBC");
        fx(() -> assertTrue(card().hasResult()));
        fx(() -> visible("symmetricKeyField").setText("00"));
        run("cipherContainerController", "handleSymmetricEncrypt");
        fx(() -> {
            assertFalse(card().hasResult());
            assertEquals("", advice());
        });
    }

    @Test
    void aResultFromBeforeAnErrorSaysSo() throws Exception {
        page("AES Key Wrap", Map.of("keyWrapKekField", "000102030405060708090A0B0C0D0E0F",
                "keyWrapDataField", "00112233445566778899AABBCCDDEEFF"));
        press();
        String[] wrapped = new String[1];
        fx(() -> {
            wrapped[0] = card().getOutput().getText();
            assertFalse(wrapped[0].isBlank());
            assertFalse(saysEarlier());
            visible("keyWrapKekField").setText("00");
        });
        press();
        fx(() -> {
            assertTrue(node("errorBanner").isVisible());
            assertEquals(wrapped[0], card().getOutput().getText());
            assertTrue(saysEarlier());
            visible("keyWrapKekField").setText("000102030405060708090A0B0C0D0E0F");
        });
        // The same value again: nothing changes in the text, and it is of this operation all the same.
        press();
        fx(() -> {
            assertEquals(wrapped[0], card().getOutput().getText());
            assertFalse(saysEarlier());
        });
    }

    // ---- Helpers -----------------------------------------------------------------------------

    private boolean saysEarlier() { return card().lookup(".result-earlier").isVisible(); }

    /** The button of the page, as the user presses it. */
    private void press() throws Exception {
        fx(() -> MainAction.find(node("mainContentArea")).orElseThrow().fire());
        settle();
    }

    private void assertMarked(String id) {
        TextInputControl field = visible(id);
        assertTrue(field.getStyleClass().contains("field-error"), id + " " + field.getStyleClass());
        assertSame(field, root.getScene().getFocusOwner());
    }

    private ResultCard card() {
        return root.lookupAll(".result-card").stream().map(ResultCard.class::cast).filter(ResultCardUITest::shown)
                .findFirst().orElseThrow();
    }

    private String shownResult(String area) throws Exception {
        String[] value = new String[1];
        fx(() -> {
            assertEquals(area, card().getOutput().getId());
            assertTrue(card().getOutput().isVisible());
            value[0] = controller.shownResultText();
        });
        return value[0];
    }

    private List<javafx.scene.control.ToggleButton> resultTabs() {
        return card().lookupAll(".result-tab").stream().filter(ResultCardUITest::shown)
                .map(javafx.scene.control.ToggleButton.class::cast).toList();
    }

    private CheckBox grouping() { return (CheckBox) card().lookup(".result-grouping"); }

    private GroupedHexArea grouped() {
        return card().lookupAll(".text-area").stream().filter(GroupedHexArea.class::isInstance)
                .map(GroupedHexArea.class::cast).findFirst().orElseThrow();
    }

    private String verdict() {
        Label verdict = (Label) card().lookup(".result-verdict");
        return verdict.isVisible() ? verdict.getText() : "";
    }

    private TextInputControl macToVerify() { return visible("authMacVerifyField"); }

    private String advice() {
        Label advice = (Label) card().lookup(".result-advice");
        return advice.isVisible() ? advice.getText() : "";
    }

    /** Hexadecimal values of the explanation that are drawn with blanks. */
    private List<String> spacedSteps() {
        return panel().lookupAll(".explanation-copyable").stream().map(node -> ((Label) node).getText())
                .filter(text -> text.matches("[0-9A-F]{2,8}(\\s[0-9A-F]{2,8})+")).toList();
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T node(String id) { return (T) root.lookup("#" + id); }

    private static boolean shown(Node node) {
        for (Node up = node; up != null; up = up.getParent()) if (!up.isVisible()) return false;
        return true;
    }

    private static boolean inside(Node node, Node container) {
        for (Node up = node; up != null; up = up.getParent()) if (up == container) return true;
        return false;
    }

    private void hash(String text) throws Exception {
        page("Hashing", Map.of("hashInputArea", text));
        choose("hashAlgorithmCombo", "SHA-256");
        run("genericContainerController", "handleCalculateHash");
    }

    private void encrypt(String text, String mode) throws Exception {
        page("Symmetric Ciphers", Map.of());
        choose("symmetricAlgorithmCombo", "AES-128");
        choose("cipherModeCombo", mode);
        page("Symmetric Ciphers", Map.of("symmetricKeyField", "00112233445566778899AABBCCDDEEFF", "cipherInputArea", text));
        if (!mode.equals("ECB")) {
            fx(() -> visible("ivField").setText("000102030405060708090A0B" + (mode.equals("GCM") ? "" : "0C0D0E0F")));
        }
        run("cipherContainerController", "handleSymmetricEncrypt");
    }

    private void page(String operation, Map<String, String> values) throws Exception {
        fx(() -> controller.navigateToModule(operation));
        settle();
        fx(() -> values.forEach((id, value) -> {
            TextInputControl field = visible(id);
            if (field == null) throw new AssertionError(operation + " has no " + id);
            field.setText(value);
        }));
    }

    @SuppressWarnings("unchecked")
    private void choose(String id, String value) throws Exception {
        fx(() -> {
            ComboBox<String> combo = (ComboBox<String>) ModuleHelpInstaller.nodesById(root).get(id).get(0);
            assertTrue(combo.getItems().contains(value), id + " " + combo.getItems());
            combo.setValue(value);
        });
        settle();
    }

    private void run(String module, String handler) throws Exception {
        fx(() -> {
            java.lang.reflect.Field field = ModernMainController.class.getDeclaredField(module);
            field.setAccessible(true);
            Object target = field.get(controller);
            java.lang.reflect.Method method = target.getClass().getDeclaredMethod(handler);
            method.setAccessible(true);
            method.invoke(target);
        });
        settle();
    }

    private Button explain() {
        return (Button) root.lookup("#resultExplainButton");
    }

    private Node panel() {
        return root.lookup("#explanationContainer");
    }

    private TextInputControl visible(String id) {
        for (Node node : ModuleHelpInstaller.nodesById(root).getOrDefault(id, List.of())) {
            boolean shown = node.getScene() != null;
            for (Node up = node; up != null && shown; up = up.getParent()) shown = up.isVisible();
            if (shown && node instanceof TextInputControl field && field.getHeight() > 0) return field;
        }
        return null;
    }

    private static void settle() throws Exception {
        for (int turn = 0; turn < 4; turn++) fx(() -> { });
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
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
