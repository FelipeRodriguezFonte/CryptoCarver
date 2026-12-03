package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.ExportProfile;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IcsfInventoryDiffRendererTest {

    private static final String MARKER = "INV-SECRET-MARKER-";

    private static InventoryDiff diff() {
        return IcsfInventoryComparator.compare(InventoryFixtures.before(MARKER),
                InventoryFixtures.after(MARKER));
    }

    private static String flat(String text) {
        return text.replaceAll("\\s+", " ");
    }

    private static String csv(InventoryDiff diff, ExportProfile profile) {
        byte[] bytes = IcsfInventoryDiffRenderer.toCsvBytes(diff, profile);
        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);
        return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
    }

    @Test
    void theShareableSummaryCarriesNoIdInAnyLanguageOrFormat() {
        InventoryDiff diff = diff();
        for (Locale locale : new Locale[]{Locale.ENGLISH, new Locale("es")}) {
            String text = IcsfInventoryDiffRenderer.renderText(diff, locale, ExportProfile.SHAREABLE_SUMMARY);
            assertFalse(text.contains("INV-SECRET"), "text " + locale);
            assertFalse(text.toLowerCase(Locale.ROOT).contains("marker"), "text " + locale);
        }
        String csv = csv(diff, ExportProfile.SHAREABLE_SUMMARY);
        assertFalse(csv.contains("INV-SECRET"), csv);
        assertTrue(csv.startsWith("Section;Item;Count;Profile"), csv);
        assertTrue(csv.contains("CATEGORY;ADDED;1;SHAREABLE_SUMMARY"), csv);
    }

    @Test
    void theShareableSummaryStatesItsProfileAndTheLimitOfTheComparison() {
        String text = IcsfInventoryDiffRenderer.renderText(diff(), Locale.ENGLISH,
                ExportProfile.SHAREABLE_SUMMARY);
        assertTrue(text.contains("Profile: Shareable summary"), text);
        assertTrue(text.contains("not an anonymisation"), text);
        assertTrue(flat(text).contains("does not prove that the change is legitimate"), text);
        String spanish = IcsfInventoryDiffRenderer.renderText(diff(), new Locale("es"),
                ExportProfile.SHAREABLE_SUMMARY);
        assertTrue(spanish.contains("Perfil: Resumen para compartir"), spanish);
        assertTrue(flat(spanish).contains("no prueba que el cambio sea legitimo"), spanish);
    }

    @Test
    void theLocalDetailCarriesTheIdsTheValuesAndTheMode() {
        InventoryDiff diff = diff();
        String text = IcsfInventoryDiffRenderer.renderText(diff, Locale.ENGLISH, ExportProfile.LOCAL_DETAIL);
        assertTrue(text.contains("Profile: Local detail"), text);
        assertTrue(text.contains(MARKER + "24"), text);
        assertTrue(text.contains(MARKER + "07"), text);
        assertTrue(text.contains("Key type: IMPORTER -> EXPORTER"), text);
        assertTrue(flat(text).contains("does not prove that the change is legitimate"), text);
        String csv = csv(diff, ExportProfile.LOCAL_DETAIL);
        assertTrue(csv.startsWith("Kind;Id;Priority;Column;Before;After;Detail;Profile"), csv);
        assertTrue(csv.contains("CHANGED;" + MARKER + "07;PRIORITY;KEY_TYPE;IMPORTER;EXPORTER;"), csv);
        assertTrue(csv.contains("LOCAL_DETAIL"));
    }

    @Test
    void bothProfilesReportTheSameCounts() {
        InventoryDiff diff = diff();
        String shareable = IcsfInventoryDiffRenderer.renderText(diff, Locale.ENGLISH,
                ExportProfile.SHAREABLE_SUMMARY);
        String local = IcsfInventoryDiffRenderer.renderText(diff, Locale.ENGLISH, ExportProfile.LOCAL_DETAIL);
        for (DiffKind kind : DiffKind.values()) {
            String line = String.format(Locale.ROOT, "  %-40s %6d",
                    IcsfInventoryDiffRenderer.kindLabel(kind, Locale.ENGLISH), diff.count(kind));
            assertTrue(shareable.contains(line), line);
            assertTrue(local.contains(line), line);
        }
        String shareableCsv = csv(diff, ExportProfile.SHAREABLE_SUMMARY);
        String localCsv = csv(diff, ExportProfile.LOCAL_DETAIL);
        for (DiffKind kind : DiffKind.values()) {
            assertTrue(shareableCsv.contains("CATEGORY;" + kind.name() + ";" + diff.count(kind) + ";"));
            long rows = localCsv.lines().filter(line -> line.startsWith(kind.name() + ";")).count();
            // CHANGED rows are one per changed field, so only the other kinds are one-to-one.
            if (kind != DiffKind.CHANGED) assertEquals(diff.count(kind), rows, kind.name());
            else assertTrue(rows >= diff.count(kind));
        }
    }
}
