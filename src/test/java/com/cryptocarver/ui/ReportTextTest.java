package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.ui.ReportText.Block;
import com.cryptocarver.ui.ReportText.Claim;
import com.cryptocarver.ui.ReportText.Heading;
import com.cryptocarver.ui.ReportText.Layout;
import com.cryptocarver.ui.ReportText.Note;
import com.cryptocarver.ui.ReportText.Row;
import com.cryptocarver.ui.ReportText.Tone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The reports are written as text and read back into headings, names and values. */
class ReportTextTest {
    @TempDir
    Path temporaryDirectory;

    @BeforeEach
    void spanish() {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        I18nService.getInstance().setPreference(LanguagePreference.ES);
    }

    @AfterEach
    void restore() {
        I18nService.getInstance().setPreference(LanguagePreference.SYSTEM);
        AppSettings.setInstanceForTesting(null);
    }

    @Test
    void rulesAndHeadingsNamesAndValuesAreToldApart() {
        assertEquals(List.of(new Heading("KEY VALIDATION RESULTS"),
                        row("Key", "0123456789ABCDEF"), row("Parity Detected", "Odd"),
                        new Heading("Modern Methods"), row("KCV (CMAC)", "37BA90E2")),
                ReportText.parse("""
                        ═══════════════
                        KEY VALIDATION RESULTS
                        ═══════════════
                        Key: 01 23 45 67 89 AB CD EF
                        Parity Detected: Odd

                        --- Modern Methods ---

                        KCV (CMAC):     37BA90E2
                        """));
    }

    @Test
    void aValueAloneOrADocumentIsNotAReport() {
        for (String text : List.of("", "B09D8E42240251BB5824B4D6C5331E5E", "{\"sub\": \"1\", \"aud\": \"api\"}", "<a>uno: dos</a>",
                "-----BEGIN CERTIFICATE-----\nMIID\n-----END CERTIFICATE-----", "una frase cualquiera", "Nombre: valor")) {
            assertEquals(List.of(), ReportText.parse(text), text);
            assertEquals(text, ReportText.readable(text));
        }
    }

    @Test
    void whatIsMarkedOrBoxedKeepsWhatTheMarkSays() {
        List<Block> blocks = ReportText.parse("""
                == Validation Steps ==
                [OK] Content: 1 signer(s)
                [NOT_EVALUATED] Trust Chain: No truststore provided
                ❌ Something is wrong
                [IPEK]
                  └─ 6AC292FAA1315B4D858AB3A3D7D5933A
                """);
        assertEquals(new Row("Content", "1 signer(s)", Tone.GOOD), blocks.get(1));
        assertEquals(row("Trust Chain", "Not evaluated: No truststore provided"), blocks.get(2));
        assertEquals(new Note("Something is wrong", Tone.BAD), blocks.get(3));
        assertEquals(row("IPEK", "6AC292FAA1315B4D858AB3A3D7D5933A"), blocks.get(4));
    }

    @Test
    void aTreeKeepsItsShape() {
        String tree = "6F — FCI (26 bytes)\n  84 — Name (14 bytes)\n    Value: 3150\n  A5 — Data (8 bytes)";
        List<Block> blocks = ReportText.parse("Objects: 3\n\nTLV TREE\n" + tree);
        assertEquals(new Layout(tree), blocks.get(blocks.size() - 1));
    }

    @Test
    void theMembersOfATokenAreNamesWithTheirValuesAndItsDatesCanBeRead() {
        List<Block> blocks = ReportText.parse("""
                [JWS Detected]
                === HEADER ===
                {
                  "alg": "HS256",
                  "key": "result"
                }

                === PAYLOAD ===
                {"sub":"1234","exp":1866483600,"act":{"sub":"x"}}
                """);
        assertEquals(List.of(new Heading("JWS Detected"), new Heading("HEADER"), new Claim("alg", "HS256"), new Claim("key", "result"),
                new Heading("PAYLOAD"), new Claim("sub", "1234"), new Claim("exp", "1866483600 (2029-02-22 19:40:00 UTC)"),
                new Claim("act", "{\"sub\":\"x\"}")), blocks);
        // They are the names of the token, not words of the program.
        assertEquals(blocks.get(3), ReportText.localize(blocks).get(3));
    }

    @Test
    void theProgramSpeaksSpanishAndTheDataStaysAsItIs() {
        List<Block> spanish = ReportText.localize(ReportText.parse("""
                KEY VALIDATION RESULTS
                Parity Detected: Odd
                Plaintext: Odd
                Signature Valid: VALID
                Cert Valid: VALID
                Valid From: Wed Dec 23 19:44:11 CET 2026
                • Dates: VALID (Wed Dec 23 19:44:11 CET 2026 to Tue Oct 19 20:44:11 CEST 2027)
                """));
        assertEquals(new Heading("Validación de la clave"), spanish.get(0));
        assertEquals(row("Paridad detectada", "Impar"), spanish.get(1));
        assertEquals("Odd", ((Row) spanish.get(2)).value());
        assertEquals(new Row("Firma", "Válida", Tone.GOOD), spanish.get(3));
        assertEquals(new Row("Certificado", "Válido", Tone.GOOD), spanish.get(4));
        assertEquals(row("Válido desde", "2026-12-23 19:44:11 CET"), spanish.get(5));
        assertEquals("Vigente (del 2026-12-23 19:44:11 CET al 2027-10-19 20:44:11 CEST)", ((Row) spanish.get(6)).value());
    }

    @Test
    void aCodeKeepsItsLetterAndItsMeaningIsTranslated() {
        List<Block> spanish = ReportText.localize(ReportText.parse("""
                Key Usage: B0 (Base Derivation Key (BDK))
                key usage: B0 — Base Derivation Key (BDK-1)
                mode of use: E — encrypt only
                algorithm: T — 3-DES
                """));
        assertEquals("B0 (Clave base de derivación (BDK))", ((Row) spanish.get(0)).value());
        assertEquals("B0 — Clave base de derivación (BDK-1)", ((Row) spanish.get(1)).value());
        assertEquals("E — solo cifrar", ((Row) spanish.get(2)).value());
        assertEquals("T — 3-DES", ((Row) spanish.get(3)).value());
    }

    @Test
    void whatIsSaidBesideAValueIsARowOfItsOwn() {
        List<Block> blocks = ReportText.parse("MAC: DA3BB9004654010D   MATCHES\nInfo (8 bytes):\ncontexto\n(hex: 636F6E746578746F)");
        assertEquals(List.of(row("MAC", "DA3BB9004654010D"), new Row("MAC", "MATCHES", Tone.GOOD),
                row("Info (8 bytes)", "contexto"), row("Info (hex)", "636F6E746578746F")), blocks);
    }

    @Test
    void namesFurtherInUnderATitleAreStillRows() {
        List<Block> blocks = ReportText.parse("Thales Variant LMK\n  scheme: U\n    part 1: XOR A6\n  result: U5178C9D3D1052B15\n");
        assertEquals(List.of(new Heading("Thales Variant LMK"), row("scheme", "U"), row("part 1", "XOR A6"),
                row("result", "U5178C9D3D1052B15")), blocks);
        assertEquals("U5178C9D3D1052B15", ReportText.main(blocks, List.of()).value());
    }

    @Test
    void aRaisedVoiceIsLoweredButAbbreviationsStay() {
        I18nService.getInstance().setPreference(LanguagePreference.EN);
        List<Block> english = ReportText.localize(ReportText.parse("TR-31 KEY BLOCK EXPORT\nPAN: 4111\nSELF-SIGNED X.509 CERTIFICATE\nCVK: 01"));
        assertEquals(new Heading("TR-31 key block export"), english.get(0));
        assertEquals(new Heading("Self-signed X.509 certificate"), english.get(2));
    }

    @Test
    void theMainValueIsTheOneReturnedOrTheOneTheReportPointsAt() {
        List<Block> blocks = ReportText.parse("KEY BLOCK\nB0080B0TB00E0000197DD24E490CA6FA\n\nHEADER INFORMATION\nHeader: B0080B0TB00E0000\n➜ Session Key: 61AD3DCBF7C8198C");
        Row returned = ReportText.main(blocks, List.of("b0080b0tb00e0000197dd24e490ca6fa"));
        assertEquals(row("KEY BLOCK", "B0080B0TB00E0000197DD24E490CA6FA"), returned);
        List<Block> rest = ReportText.without(blocks, returned);
        assertFalse(ReportText.write(rest).contains("197DD24E490CA6FA"), "it is said above");
        assertFalse(rest.contains(new Heading("KEY BLOCK")), "and its heading goes with it");
        assertEquals("61AD3DCBF7C8198C", ReportText.main(blocks, List.of()).value());
        assertNull(ReportText.main(blocks, List.of("FFFF")), "what the report does not say is not made up");
    }

    @Test
    void theReportsOfTheWalletAreReadWholeToo() {
        assertEquals(List.of(new Heading("Disclosed elements"), new Note("org.iso.18013.5.1", Tone.PLAIN),
                        new Claim("family_name", "Doe"), new Claim("issuing_country", "ES"),
                        new Heading("Findings"), new Note("The issuerAuth signature does not verify.", Tone.BAD)),
                ReportText.parse("Disclosed elements\n  org.iso.18013.5.1\n    [0] family_name = Doe\n    [3] issuing_country = ES\n\n"
                        + "Findings\n  [ERROR] The issuerAuth signature does not verify.\n"));
        assertEquals(List.of(new Heading("OpenID4VP request"), row("scheme", "x509_san_dns"),
                        new Note("authenticated by a certificate whose SAN carries the DNS name", Tone.PLAIN),
                        new Row("signature", "not verified", Tone.WARNING),
                        new Note("The request signature was not verified: no key was supplied.", Tone.WARNING)),
                ReportText.parse("OpenID4VP request\n  scheme      : x509_san_dns\n"
                        + "                authenticated by a certificate whose SAN carries the DNS name\n  signature   : not verified\n\n"
                        + "[WARN] The request signature was not verified: no key was supplied.\n"));
        assertEquals("El enlace dinámico se sostiene.", verdict("factores: posesión\n\nEl enlace dinámico se sostiene.\n", true));
        assertEquals("El enlace dinámico NO se sostiene.", verdict("factores: posesión\n\nEl enlace dinámico NO se sostiene.\n", false));
    }

    @Test
    void whatIsOnlyPartOfTheAnswerIsNotShownAsTheAnswer() {
        List<Block> blocks = ReportText.parse("firmas: 1\nresultado : INDETERMINATE / NO_CERTIFICATE_CHAIN_FOUND\n");
        assertNull(ReportText.main(blocks, List.of()));
        assertNull(ReportText.outcome(blocks));
        assertEquals("Firmas: 1\nResultado: Indeterminado (NO_CERTIFICATE_CHAIN_FOUND)", ReportText.write(ReportText.localize(blocks)));
    }

    @Test
    void anObjectThatDoesNotFitInALineIsWrittenByMembers() {
        String token = "header : {\"alg\":\"ES256\"}\npayload: {\"iss\":\"https://issuer.lab.invalid\",\"nationalities\":[\"ES\"],\"vct\":\"urn:eudi:pid:1\"}";
        assertEquals(List.of(row("header", "{\"alg\":\"ES256\"}"),
                        row("payload", "{\n  \"iss\": \"https://issuer.lab.invalid\",\n  \"nationalities\": [\n    \"ES\"\n  ],\n  \"vct\": \"urn:eudi:pid:1\"\n}")),
                ReportText.parse(token));
    }

    @Test
    void onlyAReportWithOneConclusionGivesAVerdict() {
        assertEquals("Validación de la cadena: válida", verdict("CHAIN VALIDATION: ✅ VALID\nMessage: Chain is valid", true));
        assertEquals("No válido", verdict("Status: INVALID ❌\nMessage: Certificate expired", false));
        assertEquals("El ARQC no es válido", verdict("ARQC: 0011223344556677\nPAN: 4111\n❌ ARQC IS INVALID", false));
        assertEquals("No coinciden: la firma no se verifica o los algoritmos no son compatibles.",
                verdict("Public algorithm: RSA\nPrivate algorithm: EC\n✗ NO MATCH: signature verification failed or the algorithms are incompatible.", false));
        assertNull(ReportText.outcome(ReportText.parse("Signature Verified: YES\nNonce Verified: NO")));
        assertNull(ReportText.outcome(ReportText.parse("verdict: PASSED\nserial: 1\nverdict: FAILED")), "several conclusions are not one");
        assertNull(ReportText.outcome(ReportText.parse("Status: NOT EVALUATED\nEvidence: NONE")));
    }

    private static String verdict(String report, boolean passed) {
        Block outcome = ReportText.outcome(ReportText.parse(report));
        assertEquals(passed, ReportText.passed(outcome), report);
        return ReportText.said(outcome);
    }

    private static Row row(String name, String value) { return new Row(name, value, Tone.PLAIN); }
}
