package com.cryptocarver.crypto.icsf;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shareable profile must not echo any of the input; the local one must stay as it was. */
class IcsfBatchExportProfileTest {

    private static final String MARKER = "LBL-SECRET-MARKER-7f3a";
    private static final Pattern LONG_HEX = Pattern.compile("[0-9A-Fa-f]{16,}");

    private final List<byte[]> tokens = new ArrayList<>();

    private IcsfBatchReport report() {
        tokens.clear();
        tokens.add(IcsfTestTokens.des("IMPORTER", 16));
        tokens.add(IcsfTestTokens.des("IMPORTER", 16, 0x40, false, null));
        tokens.add(IcsfTestTokens.des(IcsfTestTokens.ZERO_CV_TYPE, 8));
        tokens.add(IcsfTestTokens.des("EXPORTER", 16, null, true, null));
        tokens.add(IcsfTestTokens.aesFixed());
        tokens.add(IcsfSamples.variableLengthCipher());
        tokens.add(IcsfSamples.desTripleK1K2K1());
        tokens.add(IcsfSamples.pkaRsa2048());
        List<String> lines = new ArrayList<>();
        for (int index = 0; index < tokens.size(); index++) {
            lines.add(MARKER + "-" + index + "|" + IcsfHex.hex(tokens.get(index)));
        }
        // A duplicate, so a finding note would name two labels, and a line that fails.
        lines.add(MARKER + "-dup|" + IcsfHex.hex(tokens.get(0)));
        lines.add(MARKER + "-bad|ZZ-NOT-HEX-SECRET-INPUT");
        return IcsfBatchAnalyzer.analyse(String.join("\n", lines), BatchInputFormat.LINE, Origin.INFER);
    }

    @Test
    void localLabelsAreCompleteAndSelectedCsvContainsOnlyInventoryRows() {
        var batch = report();
        String text = IcsfBatchRenderer.labeledSummary(batch, Locale.ENGLISH);
        assertTrue(text.startsWith("Local summary with labels"));
        assertTrue(text.contains(MARKER + "-bad"));
        assertFalse(text.contains("ZZ-NOT-HEX-SECRET-INPUT"));
        assertFalse(text.contains(IcsfHex.hex(tokens.get(0))));
        var columns = List.of(InventoryColumn.LABEL, InventoryColumn.STATUS);
        var profile = ExportProfile.SHAREABLE_SUMMARY;
        String csv = new String(IcsfBatchRenderer.inventoryCsv(batch, profile, true, columns, false),
                StandardCharsets.UTF_8);
        var lines = csv.lines().toList();
        assertEquals(batch.items().size() + 1, lines.size());
        assertEquals("\uFEFFLabel;Status", lines.get(0));
        assertEquals(MARKER + "-0;OK", lines.get(1));
        assertEquals(MARKER + "-bad;ERROR", lines.get(lines.size() - 1));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> IcsfBatchRenderer.inventoryCsv(batch, profile, false, columns, false));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> IcsfBatchRenderer.inventoryCsv(batch, profile, true, columns, true));
    }

    private static String compact(String text) {
        return text.replaceAll("\\s", "").toLowerCase(Locale.ROOT);
    }

    private void assertNoEcho(String output, String where) {
        String flat = compact(output);
        String lower = output.toLowerCase(Locale.ROOT);
        for (byte[] token : tokens) {
            assertFalse(lower.contains(IcsfHex.hex(token).toLowerCase(Locale.ROOT)), where + ": token hex");
            assertFalse(flat.contains(compact(IcsfHex.hex(token))), where + ": token hex without spaces");
            // Every 8-byte window of the token that carries entropy: CV, TVV and the like.
            for (int offset = 0; offset + 8 <= token.length; offset += 4) {
                byte[] window = Arrays.copyOfRange(token, offset, offset + 8);
                boolean zero = true;
                for (byte b : window) if (b != 0) zero = false;
                if (zero) continue;
                assertFalse(flat.contains(compact(IcsfHex.hex(window))),
                        where + ": 8-byte window at " + offset);
            }
            if (token.length >= 64 && token[0] == 0x02) {
                assertFalse(flat.contains(compact(IcsfHex.hex(Arrays.copyOfRange(token, 32, 48)))),
                        where + ": control vector");
                assertFalse(flat.contains(compact(IcsfHex.hex(Arrays.copyOfRange(token, 60, 64)))),
                        where + ": TVV");
            }
        }
        assertFalse(lower.contains(MARKER.toLowerCase(Locale.ROOT)), where + ": label marker");
        assertFalse(lower.contains("not-hex-secret-input"), where + ": failing input");
        assertFalse(LONG_HEX.matcher(output).find(), where + ": any long hexadecimal run");
    }

    @Test
    void theShareableTextAndCsvEchoNothingOfTheInput() {
        IcsfBatchReport report = report();

        String text = IcsfBatchRenderer.renderFull(report, true, Locale.ENGLISH,
                ExportProfile.SHAREABLE_SUMMARY);
        String csv = new String(IcsfBatchRenderer.toCsvBytes(report, ExportProfile.SHAREABLE_SUMMARY),
                StandardCharsets.UTF_8);
        assertNoEcho(text, "txt");
        assertNoEcho(csv, "csv");
        assertNoEcho(IcsfBatchRenderer.renderFull(report, true, new Locale("es"),
                ExportProfile.SHAREABLE_SUMMARY), "txt es");

        assertTrue(text.startsWith("Profile: Shareable summary"), text);
        assertTrue(text.contains("not an anonymisation"));
        assertFalse(text.contains("FULL PER-TOKEN DETAIL"), "no per-token detail in the shareable profile");
    }

    @Test
    void theShareableCsvKeepsOnlyTheApprovedColumns() {
        IcsfBatchReport report = report();
        String csv = new String(IcsfBatchRenderer.toCsvBytes(report, ExportProfile.SHAREABLE_SUMMARY),
                StandardCharsets.UTF_8);
        String header = csv.substring(1, csv.indexOf('\n')); // skip the BOM
        assertEquals("#;Status;Family;Scope;Algorithm;Key type;Stored length;Effective strength;Reliability;"
                + "Material;Wrapping;Exportable;TR-31 usages;Warnings;Findings;Profile", header);
        assertEquals(report.items().size() + 1, csv.split("\n").length,
                "one line per token plus the header");
    }

    @Test
    void statisticsAndFindingCountsMatchTheLocalDetail() {
        IcsfBatchReport report = report();
        String shareable = IcsfBatchRenderer.renderFull(report, false, Locale.ENGLISH,
                ExportProfile.SHAREABLE_SUMMARY);
        String local = IcsfBatchRenderer.renderFull(report, false, Locale.ENGLISH,
                ExportProfile.LOCAL_DETAIL);

        // The only difference allowed in these sections is the finding notes, which name labels.
        assertEquals(section(local), section(shareable));
        assertTrue(local.startsWith("Profile: Local detail"));
        assertFalse(report.findings().isEmpty());
        for (IcsfBatchReport.AggregatedFinding finding : report.findings()) {
            assertTrue(shareable.contains(finding.code().code()));
            assertTrue(shareable.contains(finding.count() + " token(s)"));
            for (int index : finding.tokens()) assertTrue(shareable.contains("#" + index));
        }
    }

    /** Statistics and findings, without the per-finding notes that only the local profile carries. */
    private static String section(String text) {
        String body = text.substring(text.indexOf("1.  STATISTICS"), text.indexOf("3.  INVENTORY"));
        return body.replaceAll("(?m)^ {10}- .*\\R", "");
    }

    @Test
    void theExistingEntryPointsAreUnchanged() {
        IcsfBatchReport analysed = report();
        // The same report stamped long ago: no token card may show the clock at render time.
        IcsfBatchReport report = new IcsfBatchReport(analysed.items(), analysed.requestedFormat(),
                analysed.origin(), "2001-02-03 04:05:06", analysed.statistics(), analysed.findings());

        String legacy = IcsfBatchRenderer.renderFull(report, true, Locale.ENGLISH);
        String local = IcsfBatchRenderer.renderFull(report, true, Locale.ENGLISH, ExportProfile.LOCAL_DETAIL);
        // The profile call only adds its header on top of the unchanged legacy output.
        assertTrue(local.endsWith(legacy));
        assertEquals(local.length() - legacy.length(),
                ("Profile: Local detail — contains full tokens" + System.lineSeparator()
                        + System.lineSeparator()).length());
        assertFalse(legacy.startsWith("Profile:"));
        // Every token card carries the batch's own time, not the clock at render time, so
        // rendering the same report twice gives the same text however long it takes.
        var stamps = legacy.lines().filter(line -> line.strip().startsWith("Generated: ")).toList();
        assertTrue(stamps.size() > 1, "the summary and the token cards are stamped");
        for (String stamp : stamps) assertEquals("Generated: 2001-02-03 04:05:06", stamp.strip());
        assertTrue(legacy.contains(MARKER), "the legacy report still carries the labels");
        assertTrue(new String(IcsfBatchRenderer.toCsvBytes(report), StandardCharsets.UTF_8)
                .contains(IcsfHex.hex(tokens.get(0))), "the legacy CSV still carries the tokens");

        assertArrayEquals(IcsfBatchRenderer.toCsvBytes(report),
                IcsfBatchRenderer.toCsvBytes(report, ExportProfile.LOCAL_DETAIL));
        assertTrue(new String(IcsfBatchRenderer.toCsvBytes(report), StandardCharsets.UTF_8)
                .contains("Token (hex)"));
    }
}
