package com.cryptocarver.crypto.icsf;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What TR-31 Translate can turn each token into: Tables 419-434 of the ICSF Programmer's Guide. */
class Tr31ExportTest {

    private static final Locale SPANISH = Locale.forLanguageTag("es");

    private static Tr31Export.Analysis of(byte[] token) {
        ParseResult result = IcsfTokenParser.parse(token);
        assertTrue(result.isOk(), result.error());
        return result.tr31Export();
    }

    /** An external double-length token with the given left vector; the right one only differs in its form bits. */
    private static byte[] withCv(String left, int length) {
        return IcsfTestTokens.externalDes(new byte[length], IcsfTestTokens.hex(left),
                IcsfTestTokens.hex(left), false, 0, false);
    }

    private static String codes(String left, int length) {
        return of(withCv(left, length)).code();
    }

    // =====================================================================
    // The case that started this: an exportable DATA key wanted as a PIN key
    // =====================================================================
    @Test
    void anExportableDataKeyLeavesAsDataOrMacButNeverAsAPinKey() {
        ParseResult result = IcsfTokenParser.parse(IcsfTestTokens.des("DATA", 16));

        assertTrue(result.is(SummaryKey.EXPORTABILITY, IcsfVocabulary.Exportability.YES), "it is exportable");
        Tr31Export.Analysis export = result.tr31Export();
        assertEquals("C0 D0 E3 F3 M0 M1 M3 M6", export.code());
        for (Tr31Usage pin : List.of(Tr31Usage.P0, Tr31Usage.V0, Tr31Usage.V1, Tr31Usage.V2)) {
            assertFalse(export.allows(pin), pin.name());
        }
        assertEquals(export.code(), result.code(SummaryKey.TR31_USAGES, ""));
    }

    @Test
    void theAnswerSaysWhichTypeThatUsageNeedsAndWhatIsPossibleInstead() {
        Tr31Export.Analysis export = of(IcsfTestTokens.des("DATA", 16));

        String no = IcsfMessages.resolve(export.answer(Tr31Usage.V1), SPANISH);
        assertTrue(no.startsWith("No. V1"), no);
        assertTrue(no.contains("PINGEN o PINVER"), no);
        assertTrue(no.contains("DATA de longitud doble"), no);
        assertTrue(no.contains("C0 D0 E3 F3 M0 M1 M3 M6"), no);

        String yes = IcsfMessages.resolve(export.answer(Tr31Usage.D0), SPANISH);
        assertTrue(yes.startsWith("Sí. D0"), yes);
        assertTrue(yes.contains("modo B, bloque de versión A, B, C, D"), yes);
        assertTrue(yes.contains("X'0186'"), yes);
    }

    @Test
    void theTokenThatDoesLeaveAsAPinKeyIsAPinKey() {
        assertEquals("V0 V1 V2", of(IcsfTestTokens.des("PINVER", 16)).code());
        assertEquals("V N", of(IcsfTestTokens.des("PINVER", 16)).modes(Tr31Usage.V1));
        assertEquals("C N", of(withCv("00227E0003410000", 16)).modes(Tr31Usage.V2));
        assertEquals("P0", of(IcsfTestTokens.des("IPINENC", 16)).code());
        // The calculation method in CV bits 0-3 picks the usage: IBM-PIN, VISA-PVV, INBK-PIN.
        assertEquals("V1", codes("1022420003410000", 16));
        assertEquals("V2", codes("2022420003410000", 16));
        assertEquals("NONE", codes("3022420003410000", 16));
    }

    // =====================================================================
    // DES
    // =====================================================================
    @Test
    void theLengthDecidesTheUsagesThatNeedADoubleKey() {
        assertEquals("D0 M1 M3", of(IcsfTestTokens.des("DATA", 8)).code());
        assertEquals("C0 D0 M0 M1 M3 M6", of(IcsfTestTokens.des("DATA", 24)).code());
    }

    @Test
    void aZeroControlVectorIsReadAsDefaultDataAndSaysSo() {
        Tr31Export.Analysis export = of(IcsfTestTokens.des(IcsfTestTokens.ZERO_CV_TYPE, 16));

        assertEquals("C0 D0 E3 F3 M0 M1 M3 M6", export.code());
        assertTrue(export.routes().stream().allMatch(route -> route.notes().contains(Tr31Export.Note.ZERO_CV)));
    }

    @Test
    void keyEncryptingKeysLeaveAsKeyEncryptingKeysInTheirOwnDirection() {
        Tr31Export.Analysis exporter = of(IcsfTestTokens.des("EXPORTER", 16));
        Tr31Export.Analysis importer = of(IcsfTestTokens.des("IMPORTER", 16));

        assertEquals("K0 K1 K4", exporter.code());
        assertEquals("E B", exporter.modes(Tr31Usage.K0));
        assertEquals("D B", importer.modes(Tr31Usage.K0));
        assertTrue(exporter.routes(Tr31Usage.K1).stream().noneMatch(route -> route.versions().contains("A")),
                "a version A block cannot protect a K1");
    }

    @Test
    void macVerifyAndCipherKeysKeepWhatTheyCanDo() {
        assertEquals("C0 E3 F3 M0 M1 M3 M6", of(IcsfTestTokens.des("MAC", 16)).code());
        assertEquals("V", of(withCv("0005440003410000", 16)).modes(Tr31Usage.M1));
        assertEquals("C0 M0 M1 M3 M6", codes("0005440003410000", 16));
        assertEquals("D0 E3 F3", of(IcsfTestTokens.des("CIPHER", 16)).code());
        assertEquals("E", of(withCv("0003600003410000", 16)).modes(Tr31Usage.D0));
    }

    @Test
    void theProhibitionInTheTokenIsNamedInsteadOfTheTable() {
        Tr31Export.Analysis noXport = of(IcsfTestTokens.des("MAC", 16, null, true, null));
        Tr31Export.Analysis not31 = of(withCv("00054D0003410041", 16));

        assertEquals(Tr31Export.Verdict.PROHIBITED, noXport.verdict());
        assertTrue(IcsfMessages.resolve(noXport.reason()).contains("bit 17"));
        assertEquals(Tr31Export.Verdict.PROHIBITED, not31.verdict());
        assertTrue(IcsfMessages.resolve(not31.answer(Tr31Usage.M1)).contains("NOT31XPT"));
        assertEquals("NONE", not31.code());
    }

    @Test
    void theFlagByteOfAnInternalTokenForbidsItToo() {
        byte[] token = IcsfTestTokens.des("MAC", 16);
        token[0] = 0x01;
        token[6] |= 0x01;
        IcsfTestTokens.writeTvv(token);

        assertTrue(IcsfMessages.resolve(of(token).reason()).contains("byte 6, bit 7"));
    }

    @Test
    void aHiddenLengthLeavesTheUsagesThatDependOnItInDoubt() {
        Tr31Export.Analysis export = of(IcsfTestTokens.externalDes(new byte[24],
                IcsfTestTokens.hex("00054D0003410000"), IcsfTestTokens.hex("00054D0003210000"), false, 3, false));

        assertTrue(export.routes(Tr31Usage.M0).get(0).notes().contains(Tr31Export.Note.LENGTH_UNKNOWN));
        assertFalse(export.routes(Tr31Usage.M1).get(0).notes().contains(Tr31Export.Note.LENGTH_UNKNOWN));
    }

    @Test
    void aKeyWithoutControlVectorIsNotGuessed() {
        Tr31Export.Analysis export = of(IcsfTestTokens.externalDes(new byte[16],
                IcsfTestTokens.hex("00427D0003410000"), IcsfTestTokens.hex("00427D0003210000"), true, 0, false));

        assertEquals(Tr31Export.Verdict.NOT_DETERMINABLE, export.verdict());
        assertEquals("NOT_DETERMINABLE", export.code());
    }

    // =====================================================================
    // AES, HMAC and the tokens TR-31 has nothing to do with
    // =====================================================================
    @Test
    void anAesKeyOnlyFitsInAVersionDBlock() {
        Tr31Export.Analysis cipher = of(IcsfTestTokens.variableLength(0x02, 0x0001, "C000FF00", "80000000"));

        assertEquals("D0 E3 F3", cipher.code());
        assertEquals("B", cipher.modes(Tr31Usage.D0));
        assertTrue(cipher.routes().stream().allMatch(route -> route.versions().equals("D")));
        assertEquals("K0 K1 K4", of(IcsfTestTokens.hex(IcsfTestTokens.AES_EXPTT31D_EXPORTER)).code());
        assertEquals("M7", of(IcsfTestTokens.variableLength(0x03, 0x0002, "C000F800", "80000000")).code());
    }

    @Test
    void anAesKeyThatForbidsAesWrappingHasNoBlockToGoIn() {
        Tr31Export.Analysis noAes = of(IcsfTestTokens.variableLength(0x02, 0x0001, "C000FF00", "80400000"));
        Tr31Export.Analysis noSym = of(IcsfTestTokens.variableLength(0x02, 0x0001, "C000FF00", "20000000"));

        assertTrue(IcsfMessages.resolve(noAes.reason()).contains("NOEX-AES"));
        assertTrue(IcsfMessages.resolve(noSym.reason()).contains("NOEX-SYM"));
        assertEquals("NONE", noAes.code());
    }

    @Test
    void theFixedLengthAesTokenIsTurnedAwayWithTheWayOut() {
        Tr31Export.Analysis export = of(IcsfTestTokens.aesFixed());

        assertEquals(Tr31Export.Verdict.UNSUPPORTED_TOKEN, export.verdict());
        assertTrue(IcsfMessages.resolve(export.reason()).contains("REFORMAT"));
    }

    @Test
    void aPublicKeyGetsAnAnswerButNoLineOnItsCard() {
        ParseResult result = IcsfTokenParser.parse(IcsfTestTokens.pkaPublicRsa());

        assertFalse(result.summary().containsKey(SummaryKey.TR31_USAGES));
        assertTrue(IcsfMessages.resolve(result.tr31Export().answer(Tr31Usage.D0)).contains("PKA"));
    }

    // =====================================================================
    // The block it would make
    // =====================================================================
    private static String block(Tr31Export.Analysis export, Tr31Usage usage, char mode) {
        Tr31Export.Route route = export.routes(usage).stream().filter(found -> found.mode() == mode).findFirst().orElseThrow();
        String header = export.header(route);
        assertEquals(16, header.length(), header);
        return header + " / " + export.ruleArray(route) + " / " + route.otherVersions();
    }

    /** Tables 418, 419 and 633. EXP-ANY, the default, is S; it is EXP-TRST that is E. */
    @Test
    void eachRouteSaysTheHeaderItMakesAndTheKeywordsThatAskForIt() {
        assertEquals("D????D0AB00S0000 / SKEY-AES VARDRV-D ENC ENCDEC / ",
                block(of(IcsfTestTokens.variableLength(0x02, 0x0001, "C000FF00", "80000000")), Tr31Usage.D0, 'B'));
        assertEquals("D????K0TE00S0000 / SKEY-DES VARDRV-D KEK ENC-ONLY / BCA",
                block(of(IcsfTestTokens.des("EXPORTER", 16)), Tr31Usage.K0, 'E'));
        assertEquals("D????V1TV00S0000 / SKEY-DES VARDRV-D PINV3624 VER-ONLY / BCA",
                block(of(IcsfTestTokens.des("PINVER", 16)), Tr31Usage.V1, 'V'));
        assertEquals("B????V1TN00S0000 / SKEY-DES VARDRV-B PINV3624 ANY / CA",
                block(of(IcsfTestTokens.des("PINVER", 16)), Tr31Usage.V1, 'N'));
    }

    @Test
    void theAlgorithmOfADesKeyFollowsFromItsLength() {
        assertEquals('D', of(IcsfTestTokens.des("DATA", 8)).algorithm());
        assertEquals('T', of(IcsfTestTokens.des("DATA", 16)).algorithm());
        assertEquals('T', of(IcsfTestTokens.des("DATA", 24)).algorithm());
        assertEquals(Tr31Export.UNKNOWN, of(IcsfTestTokens.externalDes(new byte[24], IcsfTestTokens.hex("00054D0003410000"),
                IcsfTestTokens.hex("00054D0003210000"), false, 3, false)).algorithm(), "WRAPENH3 hides the length");
    }

    @Test
    void anHmacKeyHasToNameOneOfTheHashesItAllowsAndCarriesItInABlockOfItsOwn() {
        assertEquals("D????M7HG00S??00 / SKEYHMAC VARDRV-D HMAC GEN-ONLY SHA-1|SHA-224|SHA-256|SHA-384|SHA-512 / ",
                block(of(IcsfTestTokens.variableLength(0x03, 0x0002, "C000F800", "80000000")), Tr31Usage.M7, 'G'));
        assertTrue(block(of(IcsfTestTokens.variableLength(0x03, 0x0002, "C0002000", "80000000")), Tr31Usage.M7, 'C')
                .contains("GENVER SHA-256 /"));
    }

    @Test
    void theReportAndTheJsonCarryTheBlockToo() {
        byte[] token = IcsfTestTokens.des("EXPORTER", 16);
        ParseResult result = IcsfTokenParser.parse(token);
        String report = IcsfTokenReport.renderText(result, Origin.INFER, token, SPANISH);
        assertTrue(report.contains("Cabecera D????K0TE00S0000 - rule_array: SKEY-DES VARDRV-D KEK ENC-ONLY"), report);
        assertTrue(String.valueOf(IcsfTokenReport.toMap(result).get("tr31Export")).contains("header=D????K0TE00S0000"));
    }

    // =====================================================================
    // The batch
    // =====================================================================
    @Test
    void theBatchCountsEachUsageOverItsTokens() {
        IcsfBatchReport report = IcsfBatchAnalyzer.analyse(String.join("\n",
                IcsfTestTokens.hex(IcsfTestTokens.des("DATA", 16)),
                IcsfTestTokens.hex(IcsfTestTokens.des("PINVER", 16)),
                IcsfTestTokens.hex(IcsfTestTokens.des("MAC", 16)),
                IcsfTestTokens.hex(IcsfTestTokens.des("MAC", 16, null, true, null)),
                "NOT-HEX"), BatchInputFormat.LINE, Origin.INFER);

        assertEquals("C0 D0 E3 F3 M0 M1 M3 M6", report.rows().get(0).get(InventoryColumn.TR31_USAGES));
        assertEquals("V0 V1 V2", report.rows().get(1).get(InventoryColumn.TR31_USAGES));
        assertEquals("NONE", report.rows().get(3).get(InventoryColumn.TR31_USAGES));
        assertEquals(InventoryRow.NONE, report.rows().get(4).get(InventoryColumn.TR31_USAGES));

        assertEquals(1, count(report, Tr31Usage.V1));
        assertEquals(2, count(report, Tr31Usage.M1));
        assertEquals(0, count(report, Tr31Usage.P0));
        assertTrue(IcsfBatchRenderer.renderSummary(report).contains("V1  PIN verification, IBM 3624"));
        assertTrue(IcsfBatchRenderer.toCsv(report).contains("V0 V1 V2"));
        assertFalse(((List<?>) IcsfBatchRenderer.toMap(report).get("tr31Usages")).isEmpty());
    }

    private static int count(IcsfBatchReport report, Tr31Usage usage) {
        return report.tr31Usages().stream().filter(entry -> entry.usage() == usage)
                .mapToInt(IcsfBatchReport.Tr31Count::count).findFirst().orElse(0);
    }

    @Test
    void onlyAnExportableTokenWithNoTr31RouteRaisesTheFinding() {
        assertTrue(raises(withCv("00054D0003410041", 16)), "NOT31XPT");
        assertTrue(raises(withCv("3022420003410000", 16)), "INBK-PIN has no translation");
        assertFalse(raises(IcsfTestTokens.des("DATA", 16)), "it has other usages");
        assertFalse(raises(IcsfTestTokens.des("MAC", 16, null, true, null)), "that one is NO-EXPORTABLE");
        assertFalse(raises(IcsfTestTokens.aesFixed()), "its exportability does not apply");
    }

    private static boolean raises(byte[] token) {
        return IcsfBatchAnalyzer.analyse(IcsfTestTokens.hex(token)).items().get(0).findings().stream()
                .anyMatch(finding -> finding.code() == FindingCode.EXPORTABLE_SIN_TR31);
    }

    // =====================================================================
    // Words
    // =====================================================================
    @Test
    void everyUsageModeAndNoteReadsInBothLanguages() {
        List<IcsfText> texts = new ArrayList<>();
        for (Tr31Usage usage : Tr31Usage.values()) {
            texts.add(usage.description());
            texts.add(usage.requirement());
            assertEquals(usage, Tr31Usage.fromCode(usage.code().toLowerCase(Locale.ROOT)));
            assertEquals(usage, Tr31Usage.fromCode(usage.keyword()));
        }
        for (char mode : "BCDEGNVX".toCharArray()) texts.add(IcsfText.of("icsf.tr31.mode." + mode));
        for (Tr31Export.Note note : Tr31Export.Note.values()) texts.add(note.text());
        for (String name : List.of("algorithm", "algorithm.A", "algorithm.T", "algorithm.D", "algorithm.H", "algorithm.UNKNOWN",
                "exportability", "exportability.values", "wrapping", "wrapping.AES", "wrapping.DES", "wrapping.BOTH", "unknown", "unknown.values", "common")) {
            texts.add(IcsfText.of("icsf.tr31." + name));
        }
        texts.add(IcsfText.of("icsf.tr31.block", "D????D0AB00S0000", "ENC"));
        texts.add(IcsfText.of("icsf.tr31.modeName", "B", "x"));
        texts.add(IcsfText.of("icsf.tr31.control", "X'01D0'"));
        texts.add(IcsfText.of("icsf.tr31.otherVersions", "B (VARDRV-B)"));
        for (IcsfVocabulary.DesKeyForm form : IcsfVocabulary.DesKeyForm.values()) {
            texts.add(IcsfText.of("icsf.tr31.length." + form.name()));
        }
        for (Tr31Usage usage : Tr31Usage.values()) {
            texts.add(of(IcsfTestTokens.des("DATA", 16)).answer(usage));
            texts.add(of(IcsfTestTokens.des("DATA", 16)).shortAnswer(usage));
        }
        for (IcsfText text : texts) {
            for (Locale locale : List.of(Locale.ENGLISH, SPANISH)) {
                assertTrue(IcsfMessages.canResolve(text, locale), locale + " " + text);
                assertFalse(IcsfMessages.resolve(text, locale).contains("{"), text.toString());
            }
        }
    }
}
