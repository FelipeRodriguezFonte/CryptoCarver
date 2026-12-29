package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.IcsfHex;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfSamples;
import com.cryptocarver.crypto.icsf.IcsfSection;
import com.cryptocarver.crypto.icsf.IcsfTokenParser;
import com.cryptocarver.crypto.icsf.Origin;
import com.cryptocarver.crypto.icsf.ParseResult;
import com.cryptocarver.crypto.icsf.TokenFamily;
import com.cryptocarver.crypto.icsf.Tr31Export;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IcsfDetailRowsTest {
    private static List<ReportText.Block> rows(byte[] token) {
        return IcsfDetailRows.build(IcsfTokenParser.parse(token, Origin.INFER), Origin.INFER, token, Locale.ENGLISH);
    }

    @Test
    void nothingOfTheTokenIsLeftOut() {
        for (byte[] token : List.of(IcsfSamples.aesFixed(), IcsfSamples.variableLengthCipher(),
                IcsfSamples.desTripleK1K2K1(), IcsfSamples.pkaRsa2048())) {
            ParseResult result = IcsfTokenParser.parse(token, Origin.INFER);
            List<ReportText.Block> rows = rows(token);
            assertTrue(rows.contains(new ReportText.Row("Token (hex)", IcsfHex.hex(token), ReportText.Tone.PLAIN)));
            for (IcsfSection section : result.sections()) {
                assertTrue(rows.contains(new ReportText.Heading(IcsfMessages.resolve(section.title(), Locale.ENGLISH))));
            }
            // The declared provenance and the length are two more; the TR-31 blocks have rows of their own.
            List<ReportText.Block> tr31 = IcsfDetailRows.tr31(result, Locale.ENGLISH);
            assertEquals(result.tr31Export().routes().size(), tr31.stream().filter(ReportText.Call.class::isInstance).count());
            // A PKA token has an answer to give in its tab, and no section of its own in the detail.
            assertEquals(result.tokenFamily() != TokenFamily.PKA, rows.containsAll(tr31));
            assertEquals(2 + result.sections().stream().filter(section -> !"icsf.section.tr31Export".equals(section.title().key()))
                            .mapToInt(section -> section.fields().size()).sum(),
                    rows.stream().filter(row -> row instanceof ReportText.Field && !tr31.contains(row)).count());
            assertEquals(result.sections().stream().mapToInt(section -> section.flags().size()).sum(),
                    rows.stream().filter(ReportText.Bit.class::isInstance).count());
            assertEquals(result.warnings().size(), rows.stream().filter(row -> row instanceof ReportText.Note note
                    && !tr31.contains(note) && note.tone() == ReportText.Tone.WARNING).count());
        }
    }

    @Test
    void eachFieldSaysWhereItIsAndWhatIsDeducedHasNoPlace() {
        List<String> places = rows(IcsfSamples.desTripleK1K2K1()).stream().filter(ReportText.Field.class::isInstance)
                .map(row -> ((ReportText.Field) row).place()).toList();
        assertTrue(places.containsAll(List.of("0", "8-15", "60-63", "")), places::toString);
    }

    @Test
    void whatIsNotATokenHasNoRows() {
        byte[] nothing = {0};
        assertEquals(List.of(), rows(nothing));
        assertEquals(List.of(), IcsfDetailRows.tr31(IcsfTokenParser.parse(nothing, Origin.INFER), Locale.ENGLISH));
    }

    @Test
    void whatHoldsForEveryBlockIsSaidOnce() {
        // A null control vector: every route carries the same warning.
        ParseResult result = IcsfTokenParser.parse(IcsfSamples.desTripleK1K2K1(), Origin.INFER);
        List<ReportText.Block> rows = IcsfDetailRows.tr31(result, Locale.ENGLISH);
        String warning = IcsfMessages.resolve(Tr31Export.Note.ZERO_CV.text(), Locale.ENGLISH);

        assertTrue(result.tr31Export().routes().size() > 1);
        assertEquals(1, rows.stream().filter(row -> row instanceof ReportText.Note note && note.text().equals(warning)).count());
        assertTrue(rows.stream().noneMatch(row -> row instanceof ReportText.Call call && call.detail().contains(warning)));
    }
}
