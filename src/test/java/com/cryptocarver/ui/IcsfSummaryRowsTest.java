package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.IcsfSamples;
import com.cryptocarver.crypto.icsf.IcsfTokenParser;
import com.cryptocarver.crypto.icsf.Origin;
import com.cryptocarver.crypto.icsf.ParseResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IcsfSummaryRowsTest {

    @Test
    void oneRowPerSummaryEntryThenOnePerWarning() {
        ParseResult result = IcsfTokenParser.parse(IcsfSamples.aesFixed(), Origin.INFER);
        List<IcsfTokenController.SummaryRow> rows = IcsfSummaryRows.build(result, Locale.ENGLISH);

        assertEquals(result.summary().size() + result.warnings().size(), rows.size());
        assertFalse(rows.isEmpty());
        for (IcsfTokenController.SummaryRow row : rows) {
            assertFalse(row.field().isBlank());
            assertFalse(row.value().isBlank());
        }
        int firstWarning = result.summary().size();
        for (int index = 0; index < result.warnings().size(); index++) {
            assertEquals(result.warnings().get(index).code().name(),
                    rows.get(firstWarning + index).value());
        }
    }

    @Test
    void aMissingResultYieldsNoRows() {
        assertTrue(IcsfSummaryRows.build(null, Locale.ENGLISH).isEmpty());
    }
}
