package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.*;
import com.google.gson.JsonParser;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IcsfBatchHistoryTest {
    @Test void preservesLabelsAndHistoryVisibility() {
        String hex = IcsfHex.hex(IcsfSamples.aesFixed());
        String text = "\uFEFFABCDEF\r\n" + hex + "\r\nBad\r\nZZ\r\nClave 2\r\n" + hex;
        var report = IcsfBatchAnalyzer.analyse(text, BatchInputFormat.LABEL_LINE, Origin.INFER);
        assertEquals(1, report.failed().size());
        String shared = IcsfBatchHistory.render(report, ExportProfile.SHAREABLE_SUMMARY, Locale.ENGLISH);
        var bundle = JsonParser.parseString(shared).getAsJsonObject();
        assertEquals("cryptocarver-history-export-v1", bundle.get("format").getAsString());
        var records = bundle.getAsJsonArray("records");
        assertEquals(2, records.size());
        assertEquals("ABCDEF", records.get(0).getAsJsonObject().get("label").getAsString());
        assertEquals("Clave 2", records.get(1).getAsJsonObject().get("label").getAsString());
        assertFalse(shared.contains(hex));
        assertTrue(shared.contains("Analysis report"));
        assertTrue(IcsfBatchHistory.render(report, ExportProfile.LOCAL_DETAIL, Locale.ENGLISH).contains(hex));
    }

    @Test void pairsHostRowsAndIsolatesIncompleteBlocks() {
        var entries = BatchReader.read("A\n12\n34\nB\n56\n78\n\nC\n12", BatchInputFormat.LABEL_TWO_ROW);
        assertEquals(3, entries.size());
        assertEquals("1324", entries.get(0).hex());
        assertEquals("B", entries.get(1).label());
        assertEquals("5768", entries.get(1).hex());
        assertTrue(entries.get(2).failedToRead());
    }
}
