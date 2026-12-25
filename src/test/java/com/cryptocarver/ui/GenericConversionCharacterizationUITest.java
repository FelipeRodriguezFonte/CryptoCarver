package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextInputControl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hashing and Manual Conversion in generic.fxml (formats, byte tools, EBCDIC, templates and
 * the shared toolbar contract), pinned before they move out of GenericController.
 */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class GenericConversionCharacterizationUITest {
    private static final List<String> TOOLBAR_FORMATS = List.of("Text (UTF-8)", "Hexadecimal", "Base64", "Base64URL",
            "Binary", "Decimal");
    private String previousCodePage;
    private String previousDirection;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        try {
            Platform.startup(ready::countDown);
        } catch (IllegalStateException alreadyStarted) {
            ready.countDown();
        }
        assertTrue(ready.await(10, TimeUnit.SECONDS));
    }

    @BeforeEach
    void rememberEbcdicSettings() {
        previousCodePage = AppSettings.getInstance().getEBCDICCodePage();
        previousDirection = AppSettings.getInstance().getEBCDICDirection();
    }

    @AfterEach
    void restoreEbcdicSettings() {
        AppSettings.getInstance().setEBCDICCodePage(previousCodePage);
        AppSettings.getInstance().setEBCDICDirection(previousDirection);
    }

    @Test
    void onlyShakeAsksForTheOutputLength() throws Exception {
        withPanel(panel -> {
            javafx.scene.Node length = (javafx.scene.Node) panel.node("hashOutputLengthField");
            panel.toolbar("Text (UTF-8)", "Hexadecimal");
            panel.set("hashInputArea", "abc");
            assertFalse(length.isVisible());

            panel.combo("hashAlgorithmCombo").setValue("SHAKE128");
            assertTrue(length.isVisible() && length.isManaged());
            assertEquals("32", panel.text("hashOutputLengthField"));
            panel.combo("hashAlgorithmCombo").setValue("SHAKE256");
            assertEquals("64", panel.text("hashOutputLengthField"));
            panel.set("hashOutputLengthField", "8");
            panel.controller().handleCalculateHash();
            assertEquals("483366601360A877", panel.text("hashOutputArea"));
            panel.combo("hashAlgorithmCombo").setValue("SHAKE128");
            assertEquals("8", panel.text("hashOutputLengthField"), "a length typed by the user is kept");

            panel.reporter().drain();
            panel.set("hashOutputLengthField", "0");
            panel.controller().handleCalculateHash();
            assertTrue(panel.reporter().drain().contains("Output length must be between 1 and 65536 bytes"));

            panel.invoke("handleResetHashDefaults");
            assertFalse(length.isVisible());
            panel.combo("hashAlgorithmCombo").setValue("SHAKE128");
            assertEquals("32", panel.text("hashOutputLengthField"));
        });
    }

    @Test
    void hashingInEveryAlgorithmAndFormat() throws Exception {
        List<String> transcript = new ArrayList<>();
        withPanel(panel -> {
            transcript.add("algorithms " + panel.combo("hashAlgorithmCombo").getItems());
            for (String algorithm : panel.combo("hashAlgorithmCombo").getItems()) {
                panel.combo("hashAlgorithmCombo").setValue(algorithm);
                panel.toolbar("Text (UTF-8)", "Hexadecimal");
                panel.set("hashInputArea", "abc");
                panel.controller().handleCalculateHash();
                transcript.add(panel.step(algorithm, "hashOutputArea"));
            }
            panel.combo("hashAlgorithmCombo").setValue("SHA-256");
            String[][] formats = {{"Hexadecimal", "Base64", "616263"}, {"Base64", "Base64URL", "YWJj"},
                    {"Binary", "Decimal", "01100001 01100010 01100011"}, {"Hexadecimal", "Hexadecimal", "XYZ"},
                    {"Text (UTF-8)", "Hexadecimal", ""}};
            for (String[] each : formats) {
                panel.toolbar(each[0], each[1]);
                panel.set("hashInputArea", each[2]);
                panel.controller().handleCalculateHash();
                transcript.add(panel.step(each[0] + "->" + each[1] + " '" + each[2] + "'", "hashOutputArea"));
            }
            for (String template : List.of("SHA-256 — Text UTF-8 → Hex", "SHA-512 — Text UTF-8 → Base64")) {
                panel.combo("hashTemplateCombo").setValue(template);
                panel.invoke("handleApplyHashTemplate");
                transcript.add(panel.step("template " + template + " algorithm " + panel.combo("hashAlgorithmCombo").getValue(), null));
            }
            panel.invoke("handleResetHashDefaults");
            transcript.add(panel.step("reset algorithm " + panel.combo("hashAlgorithmCombo").getValue(), null));
        });
        assertEquals("1ddf25a7d5daadbe462e884339c9a9711c7398a67584153dc1a351412931d648", digest(transcript), String.join("\n", transcript));
    }

    @Test
    void manualConversionMatrixAndByteTools() throws Exception {
        List<String> transcript = new ArrayList<>();
        withPanel(panel -> {
            transcript.add("formats " + panel.combo("manualInputFormatCombo").getItems());
            String[][] inputs = {{"Text (UTF-8)", "Hi é"}, {"Hexadecimal", "48 69"}, {"Base64", "SGk="},
                    {"Base64URL", "SGk"}, {"Binary", "0100100001101001"}, {"Decimal", "72 105"}};
            for (String[] input : inputs) {
                for (String output : panel.combo("manualOutputFormatCombo").getItems()) {
                    panel.combo("manualInputFormatCombo").setValue(input[0]);
                    panel.combo("manualOutputFormatCombo").setValue(output);
                    panel.set("manualInputArea", input[1]);
                    panel.controller().handleManualConvert();
                    transcript.add(panel.step(input[0] + "->" + output, "manualOutputArea"));
                }
            }
            panel.combo("manualInputFormatCombo").setValue("Hexadecimal");
            panel.set("manualInputArea", "ZZ");
            panel.controller().handleManualConvert();
            transcript.add(panel.step("bad hex", "manualOutputArea"));
            panel.set("manualInputArea", "");
            panel.controller().handleManualConvert();
            transcript.add(panel.step("empty", "manualOutputArea"));

            panel.combo("manualInputFormatCombo").setValue("Text (UTF-8)");
            panel.combo("manualOutputFormatCombo").setValue("Hexadecimal");
            panel.set("manualInputArea", "0000: 48 65 6C 6C 6F  Hello");
            panel.invoke("handleExtractTraceHex");
            transcript.add(panel.step("trace", "manualOutputArea"));
            panel.combo("manualInputFormatCombo").setValue("Hexadecimal");
            for (String size : panel.combo("endianWordSizeCombo").getItems()) {
                panel.combo("endianWordSizeCombo").setValue(size);
                panel.set("manualInputArea", "00112233445566778899AABBCCDDEEFF");
                panel.controller().handleConvertEndian();
                transcript.add(panel.step("endian " + size, "manualOutputArea"));
            }
            panel.set("bitShiftBitsField", "4");
            panel.set("manualInputArea", "0F F0");
            panel.controller().handleShiftLeft();
            transcript.add(panel.step("shift left", "manualOutputArea"));
            panel.controller().handleShiftRight();
            transcript.add(panel.step("shift right", "manualOutputArea"));
            panel.combo("manualInputFormatCombo").setValue("Text (UTF-8)");
            for (String format : panel.combo("compressionFormatCombo").getItems()) {
                panel.combo("compressionFormatCombo").setValue(format);
                panel.combo("manualOutputFormatCombo").setValue("Hexadecimal");
                panel.set("manualInputArea", "compress me compress me compress me");
                panel.controller().handleCompressData();
                String compressed = panel.text("manualOutputArea");
                transcript.add(panel.step("compress " + format, "manualOutputArea"));
                panel.combo("manualInputFormatCombo").setValue("Hexadecimal");
                panel.combo("manualOutputFormatCombo").setValue("Text (UTF-8)");
                panel.set("manualInputArea", compressed);
                panel.controller().handleDecompressData();
                transcript.add(panel.step("decompress " + format, "manualOutputArea"));
                panel.combo("manualInputFormatCombo").setValue("Text (UTF-8)");
            }
        });
        assertEquals("e8b39d32815b16db43ca3e12d8553ffc81f8b9878417cf6a1d6df3310cf427f6", digest(transcript), String.join("\n", transcript));
    }

    @Test
    void ebcdicTemplatesAndToolbarContract() throws Exception {
        List<String> transcript = new ArrayList<>();
        withPanel(panel -> {
            CheckBox ebcdic = (CheckBox) panel.node("ebcdicConversionCheck");
            transcript.add("ebcdic disabled " + panel.combo("ebcdicCodePageCombo").isDisable() + " pages "
                    + panel.combo("ebcdicCodePageCombo").getItems().size());
            ebcdic.setSelected(true);
            panel.combo("ebcdicCodePageCombo").setValue("IBM037 — US/Canada");
            panel.combo("ebcdicDirectionCombo").setValue("Encode UTF-8 → EBCDIC");
            panel.combo("manualInputFormatCombo").setValue("Text (UTF-8)");
            panel.combo("manualOutputFormatCombo").setValue("Hexadecimal");
            panel.set("manualInputArea", "HELLO 123");
            panel.controller().handleManualConvert();
            String encoded = panel.text("manualOutputArea");
            transcript.add(panel.step("ebcdic encode", "manualOutputArea"));
            panel.combo("manualOutputFormatCombo").setValue("Text (UTF-8)");
            panel.controller().handleManualConvert();
            transcript.add(panel.step("ebcdic encode to text", "manualOutputArea"));
            panel.combo("ebcdicDirectionCombo").setValue("Decode EBCDIC → UTF-8");
            panel.combo("manualInputFormatCombo").setValue("Hexadecimal");
            panel.set("manualInputArea", encoded);
            panel.controller().handleManualConvert();
            transcript.add(panel.step("ebcdic decode", "manualOutputArea"));
            ebcdic.setSelected(false);

            for (String template : List.of("Convert Text UTF-8 → Base64", "Convert Hex → Text UTF-8")) {
                panel.combo("manualTemplateCombo").setValue(template);
                panel.invoke("handleApplyManualTemplate");
                transcript.add(panel.step("template " + template + " " + panel.combo("manualInputFormatCombo").getValue()
                        + "->" + panel.combo("manualOutputFormatCombo").getValue(), null));
            }
            panel.set("manualInputArea", "x");
            panel.invoke("handleResetManualDefaults");
            transcript.add(panel.step("reset " + panel.combo("manualInputFormatCombo").getValue() + "->"
                    + panel.combo("manualOutputFormatCombo").getValue() + " input '" + panel.text("manualInputArea") + "'", null));

            panel.controller().setActiveFormatContractOperation("Manual Conversion");
            panel.toolbar("Base64", "Binary");
            transcript.add("toolbar->manual " + panel.combo("manualInputFormatCombo").getValue() + "->"
                    + panel.combo("manualOutputFormatCombo").getValue());
            panel.combo("manualInputFormatCombo").setValue("Decimal");
            transcript.add("manual->toolbar " + panel.input.getValue() + "->" + panel.output.getValue());
            panel.toolbar("Hexadecimal", "Hexadecimal");
            panel.controller().setActiveFormatContractOperation("Hashing");
            panel.toolbar("Base64", "Decimal");
            transcript.add("inactive contract keeps manual " + panel.combo("manualInputFormatCombo").getValue());

            panel.controller().fillManualConversionInput("AQID", com.cryptocarver.model.ClipboardEntry.Format.BASE64);
            transcript.add("fill " + panel.text("manualInputArea") + " " + panel.combo("manualInputFormatCombo").getValue());
            panel.controller().fillHashInput("616263", com.cryptocarver.model.ClipboardEntry.Format.HEX);
            transcript.add("fill hash " + panel.text("hashInputArea") + "\n" + panel.reporter().drain());
        });
        assertEquals("99bac82c5e4186476a02c2ee8091411198f9c9e90239e606c364983b58059f59", digest(transcript), String.join("\n", transcript));
    }

    @Test
    void base94RoundTripsThroughManualConversion() throws Exception {
        withPanel(panel -> {
            panel.combo("manualInputFormatCombo").setValue("Text (UTF-8)");
            panel.combo("manualOutputFormatCombo").setValue("Base94");
            panel.set("manualInputArea", "Hi there");
            panel.controller().handleManualConvert();
            String encoded = panel.text("manualOutputArea");
            panel.combo("manualInputFormatCombo").setValue("Base94");
            panel.combo("manualOutputFormatCombo").setValue("Text (UTF-8)");
            panel.set("manualInputArea", encoded);
            panel.controller().handleManualConvert();
            assertEquals("Hi there", panel.text("manualOutputArea"), panel.reporter().drain());
        });
    }

    /** What ten buttons of their own used to do, with the values they gave. */
    @Test
    void encodingsAndPackedNumbersAreFormatsOfTheSelectors() throws Exception {
        withPanel(panel -> {
            String text = "Text (UTF-8)", hex = "Hexadecimal";
            String[][] cases = {{text, "hello?>", "Base64URL", "aGVsbG8_Pg"}, {text, "hello", "Base32", "NBSWY3DP"},
                    {text, "A", "Base32", "IE======"}, {text, "a b&c=d/é", "URL", "a+b%26c%3Dd%2F%C3%A9"},
                    {"BCD", "012345", hex, "012345"}, {"COMP-3", "-123", hex, "123D"}, {"COMP-3", "-12345", hex, "12345D"}};
            for (String[] each : cases) {
                assertEquals(each[3], panel.convert(each[0], each[1], each[2]), String.join(" ", each));
                assertEquals(each[1], panel.convert(each[2], each[3], each[0]), String.join(" ", each));
            }
            assertEquals("012345", panel.convert("BCD", "12345", hex), "an odd number of digits gets a leading zero");
            assertEquals("FF00", panel.convert("URL", "%FF%00", hex), "any byte can be escaped");
            assertEquals("%FF%00", panel.convert(hex, "FF00", "URL"));

            panel.reporter().drain();
            String[][] wrong = {{"Base32", "!!", text}, {"URL", "%2", text}, {"BCD", "12A", hex}, {"COMP-3", "1.5", hex},
                    {hex, "1A", "BCD"}, {hex, "1234", "COMP-3"}};
            for (String[] each : wrong) {
                assertEquals("", panel.convert(each[0], each[1], each[2]), String.join(" ", each));
                assertTrue(panel.reporter().drain().startsWith("error "), String.join(" ", each));
            }
        });
    }

    @Test
    void swapGoesBackTheWayItCame() throws Exception {
        withPanel(panel -> {
            panel.convert("Text (UTF-8)", "AB", "Hexadecimal");
            panel.controller().handleSwapManualFormats();
            assertEquals("4142", panel.text("manualInputArea"));
            assertEquals("Hexadecimal", panel.combo("manualInputFormatCombo").getValue());
            assertEquals("Text (UTF-8)", panel.combo("manualOutputFormatCombo").getValue());
            panel.controller().handleManualConvert();
            assertEquals("AB", panel.text("manualOutputArea"));

            // Right after typing, before the live result has caught up.
            panel.set("manualInputArea", "4344");
            panel.controller().handleSwapManualFormats();
            assertEquals("CD", panel.text("manualInputArea"));
            panel.controller().handleSwapManualFormats();

            // The shift always writes hexadecimal, whatever the selector says.
            panel.set("manualInputArea", "12");
            panel.controller().handleShiftLeft();
            panel.controller().handleSwapManualFormats();
            assertEquals("24", panel.text("manualInputArea"));
            assertEquals("Hexadecimal", panel.combo("manualInputFormatCombo").getValue());

            ((CheckBox) panel.node("ebcdicConversionCheck")).setSelected(true);
            panel.combo("ebcdicDirectionCombo").setValue("Decode EBCDIC → UTF-8");
            assertEquals("AB", panel.convert("Hexadecimal", "C1C2", "Text (UTF-8)"));
            panel.controller().handleSwapManualFormats();
            panel.controller().handleManualConvert();
            assertEquals("C1C2", panel.text("manualOutputArea"), "the direction is reversed too");
        });
    }

    @Test
    void textThatLostBytesIsNotUsedAsInput() throws Exception {
        withPanel(panel -> {
            assertEquals("A\uFFFD", panel.convert("Hexadecimal", "41FF", "Text (UTF-8)"));
            panel.reporter().drain();
            panel.controller().handleSwapManualFormats();
            assertTrue(panel.reporter().drain().startsWith("error Format Error"));
            assertEquals("41FF", panel.text("manualInputArea"));
            assertEquals("A\uFFFD", panel.convert("Hexadecimal", "41EFBFBD", "Text (UTF-8)"), "the sign itself is text");
            panel.controller().handleSwapManualFormats();
            assertEquals("A\uFFFD", panel.text("manualInputArea"));
        });
    }

    @Test
    void ebcdicChoicesOnlyShowWhenTheyAreUsed() throws Exception {
        withPanel(panel -> {
            for (String id : List.of("ebcdicDirectionCombo", "ebcdicCodePageCombo")) {
                assertFalse(panel.combo(id).getParent().isVisible() || panel.combo(id).getParent().isManaged(), id);
            }
            ((CheckBox) panel.node("ebcdicConversionCheck")).setSelected(true);
            for (String id : List.of("ebcdicDirectionCombo", "ebcdicCodePageCombo")) {
                assertTrue(panel.combo(id).getParent().isVisible() && panel.combo(id).getParent().isManaged()
                        && !panel.combo(id).isDisabled(), id);
            }
            panel.invoke("handleResetManualDefaults");
            assertFalse(panel.combo("ebcdicCodePageCombo").getParent().isVisible(), "the page goes back to how it opens");
        });
    }

    private static String digest(List<String> transcript) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", transcript).getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }

    private void withPanel(Consumer<Panel> body) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = UiTestFxml.loader("/fxml/generic.fxml");
                loader.load();
                GenericController controller = loader.getController();
                ComboBox<String> input = new ComboBox<>();
                input.getItems().setAll(TOOLBAR_FORMATS);
                ComboBox<String> output = new ComboBox<>();
                output.getItems().setAll(TOOLBAR_FORMATS);
                Recorder reporter = new Recorder(input, output);
                controller.setStatusReporter(reporter);
                controller.setFormatControls(input, output);
                body.accept(new Panel(loader, controller, reporter, input, output));
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS), "FX thread did not complete");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private record Panel(FXMLLoader loader, GenericController controller, Recorder reporter,
                         ComboBox<String> input, ComboBox<String> output) {
        Object node(String id) { return loader.getNamespace().get(id); }
        @SuppressWarnings("unchecked")
        ComboBox<String> combo(String id) { return (ComboBox<String>) node(id); }
        void set(String id, String value) { ((TextInputControl) node(id)).setText(value); }
        String text(String id) { return ((TextInputControl) node(id)).getText(); }

        String convert(String from, String value, String to) {
            combo("manualInputFormatCombo").setValue(from);
            combo("manualOutputFormatCombo").setValue(to);
            set("manualInputArea", value);
            controller.handleManualConvert();
            return text("manualOutputArea");
        }

        void toolbar(String in, String out) {
            input.setValue(in);
            output.setValue(out);
        }

        void invoke(String handler) {
            try {
                Method method = GenericController.class.getDeclaredMethod(handler);
                method.setAccessible(true);
                method.invoke(controller);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }

        String step(String name, String resultField) {
            return "## " + name + (resultField == null ? "" : "\n" + text(resultField)) + "\n" + reporter.drain();
        }
    }

    private static final class Recorder implements StatusReporter {
        private final ComboBox<String> input;
        private final ComboBox<String> output;
        private final List<String> lines = new ArrayList<>();

        Recorder(ComboBox<String> input, ComboBox<String> output) {
            this.input = input;
            this.output = output;
        }

        String drain() {
            String text = String.join("\n", lines);
            lines.clear();
            return text;
        }

        @Override
        public void updateStatus(String message) {
            lines.add("status " + message);
        }

        @Override
        public void updateInspector(String operation, byte[] input, byte[] output, List<OperationDetail> details) {
        }

        @Override
        public void showError(String title, String message) {
            lines.add("error " + title + ": " + message);
        }

        @Override
        public void setInputFormat(String format) {
            lines.add("input format " + format);
            input.setValue(format);
        }

        @Override
        public void setOutputFormat(String format) {
            lines.add("output format " + format);
            output.setValue(format);
        }

        @Override
        public void publish(OperationResult result) {
            List<String> details = result.getDetails().stream()
                    .map(detail -> detail.name() + "=" + detail.value())
                    .toList();
            lines.add("publish " + result.getOperation() + "|" + result.getStatusMessage() + "|"
                    + String.join(",", details) + "|in=" + (result.getInput() == null ? 0 : result.getInput().length)
                    + "|out=" + (result.getOutput() == null ? 0 : result.getOutput().length));
        }
    }
}
