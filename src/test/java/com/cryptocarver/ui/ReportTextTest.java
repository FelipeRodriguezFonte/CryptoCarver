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
    void aSimulatedBatchIsReadInSpanishAndItsColumnsAsTheyAreCalled() {
        var summary = com.cryptocarver.model.batch.BatchValidator.dryRun(List.of(java.util.Map.of("text", "a"), java.util.Map.of("text", "b")),
                "SHA-256 (UTF-8 → Hex)", "text", "result", null, null, null);
        String said = ReportText.readable("=== BATCH RUNNER DRY RUN ===\nStatus Breakdown: Ready=" + summary.readyCount() + ", Warning=0, Blocked=0\n"
                + "First Blocked Reason: [Row 1] Row missing column 'x'\nResolved Dependencies:\n  - "
                + String.join("\n  - ", summary.resolvedDependencies()) + "\nExecution Plan:\n  - " + summary.executionOrder().get(0));
        assertEquals("""
                Simulación del lote
                Reparto por estado: Listos: 2 · Con aviso: 0 · Bloqueados: 0
                Primer motivo de bloqueo: [Row 1] A la fila le falta la columna «x»

                Dependencias resueltas
                Formato del lote: CSV/JSONL (2 filas)
                Operación: SHA-256 (UTF-8 → Hex)
                Columna de entrada: text
                Columna de salida: result

                Plan de ejecución
                Ejecutar las filas 1 a 2 del lote""", said);
    }

    @Test
    void theReportsOfFilesStoresAndCertificatesHaveNothingLeftInEnglish() {
        for (String[] said : new String[][] {
                {"=== ENCRYPTED FILE ANALYSIS REPORT ===", "Análisis del archivo cifrado"},
                {"File size: 52 bytes", "Tamaño del archivo: 52 bytes"},
                {"Successful decryptions: 1", "Descifrados correctos: 1"},
                {"Inferred plaintext encoding: UTF-8", "Codificación deducida del texto claro: UTF-8"},
                {"Quality: utf8Printable=1.00, ebcdicPrintable=0.60, controlRatio=0.00, padAdj=18 (1/1 pkcs-like blocks)",
                        "Calidad: imprimible en UTF-8: 1.00 · en EBCDIC: 0.60 · de control: 0.00 · ajuste por relleno: 18 (bloques con relleno PKCS: 1/1)"},
                {"=== ISSUED CERTIFICATE ===", "Certificado emitido"},
                {"Reason: Expired", "Motivo: Caducado"},
                {"KEYSTORE REPORT", "Contenido del keystore"},
                {"PKCS#11 TOKEN SESSION", "Sesión con el token PKCS#11"},
                {"Fingerprint: Not exported", "Huella: No se exporta"},
                {"[DIFF] Issuer", "Distinto: Emisor"},
                {"Format: Format 4 (ISO-4)", "Formato: Formato 4 (ISO-4)"},
                {"Type: dCVV (Dynamic) (Visa CVN 10)", "Tipo: dCVV (dinámico) (Visa CVN 10)"}}) {
            assertEquals(said[1] + "\nKCV: 37BA90", ReportText.readable(said[0] + "\nKCV: 37BA90"));
        }
        // What the file says is not of the program.
        assertEquals("KCV: 37BA90\nVista previa: Issuer", ReportText.readable("KCV: 37BA90\nPreview: Issuer"));
    }

    @Test
    void whatACertificateIsForIsAListInSpanish() {
        assertEquals("Uso de la clave: Firma digital, cifrado de claves\nUso extendido: Servidor TLS, cliente TLS, 1.2.3.4\nEstado: Caducado hace 5 años",
                ReportText.readable("Key usage: Digital signature, Key encipherment\nExtended key usage: TLS server, TLS client, 1.2.3.4\nStatus: ✗ Expired 5 years ago"));
    }

    @Test
    void eachEntryOfAKeystoreHasItsHeading() {
        var report = new com.cryptocarver.crypto.KeyStoreInspector.Report("JCEKS", false, List.of(
                new com.cryptocarver.crypto.KeyStoreInspector.Entry("hmac-sha256", "Secret key", "HmacSHA256 (256 bits)", "Not exposed", "", "", "", 0, false, "0A0B0C0D", ""),
                new com.cryptocarver.crypto.KeyStoreInspector.Entry("server", "Private key", "Not exposed", "Not exposed", "CN=A", "CN=B",
                        "2026-01-01 to 2027-01-01", 2, true, "Not requested", "30820122")));
        assertEquals("""
                Contenido del keystore
                Tipo: JCEKS
                Entradas: 2
                Abierto sin contraseña: no se ha comprobado su integridad y puede haber más entradas.

                1. hmac-sha256
                Alias: hmac-sha256
                Tipo: Clave secreta
                Algoritmo: HmacSHA256 (256 bits)
                Clave exportada (hex): 0A0B0C0D

                2. server
                Alias: server
                Tipo: Clave privada
                Algoritmo: No se muestra
                Titular: CN=A
                Emisor: CN=B
                Validez: del 2026-01-01 al 2027-01-01
                Certificados en la cadena: 2
                Clave pública (hex): 30820122
                Esta clave tiene su propia contraseña: escríbela en «Contraseña de las claves».""",
                ReportText.readable(KeyStoreCoordinator.keyStoreReport(report, false)));
    }

    @Test
    void theFieldsOfATr31HeaderAreATableInSpanishWithItsColumnsStraight() throws Exception {
        String report = Tr31Logic.parseHeader("B0080B0TB00E0000389DDEB7C45C256B4229F28EEAD2C0533EFCF6A252424914A3A11555F9839E1F",
                key -> "x").report();
        List<String> table = ReportText.readable(report).lines().filter(line -> line.contains(" | ") || line.contains("-+-")).toList();
        assertEquals(List.of(
                "Offset | Campo                        | Valor | Significado",
                "-------+------------------------------+-------+-",
                "0      | Versión                      | B     | Ligado por derivación de clave TDES",
                "1-4    | Longitud del bloque          | 0080  | 80 caracteres (coincide con la entrada)"),
                table.subList(0, 4).stream().map(line -> line.replaceFirst("-+$", "-")).toList());
        assertTrue(table.stream().anyMatch(line -> line.endsWith("| 24 bytes (3 bloques de cifrado)")), table::toString);
        int column = table.get(0).indexOf('|');
        assertTrue(table.subList(0, 9).stream().allMatch(line -> "|+".indexOf(line.charAt(column)) >= 0), table::toString);
    }

    @Test
    void theTableOfABlockIsReadPlaceByPlaceWithItsLongValuesWhole() throws Exception {
        String block = "D0144V0TG00S0000EA3E8282521A485E04253732E0F8B4160866811DE116135C0628172FA600EA6C4C715D8B5EC1583253A58B153E30E128799DD3493CB14EE9EE171DE59D26C633";
        List<ReportText.Block> report = ReportText.parse(Tr31Logic.parseHeader(block, key -> "x").report());
        for (List<ReportText.Block> read : List.of(report, ReportText.localize(report))) {
            List<ReportText.Field> fields = read.stream().filter(ReportText.Layout.class::isInstance)
                    .flatMap(table -> ReportText.fields((ReportText.Layout) table).stream()).toList();
            assertEquals(List.of("0", "1-4", "5-6", "7", "8", "9-10", "11", "12-13", "14-15", "16-111", "112-143"),
                    fields.stream().map(ReportText.Field::place).toList());
            assertEquals(block, fields.stream().map(ReportText.Field::value).collect(java.util.stream.Collectors.joining()));
        }
        assertEquals(List.of(), ReportText.fields(new ReportText.Layout("Offset | A | B | C\n-------+---+---+--\n0 | 1 | 2 | 3", true)),
                "what the user brought stays as it came");
        assertEquals(List.of(), ReportText.fields(new ReportText.Layout("Name | A | B | C\n-----+---+---+--\nx | 1 | 2 | 3")));
    }

    @Test
    void whatGoesInsideASentenceAgreesWithWhatItIsSaidOf() {
        assertEquals("Sello de tiempo de archivo: ausente (sellos: 0, integridad RFC 3161: No válida, validación DSS: no superada)\n"
                        + "Evidencias incluidas: certificados: 0 · CRL: 0 · OCSP: 0",
                ReportText.readable("Archive timestamp: absent (count=0, RFC3161 integrity=INVALID, DSS validation=NOT PASSED)\n"
                        + "Embedded evidence: certificates=0, CRLs=0, OCSP=0"));
    }

    @Test
    void theDatesInsideATreeAreWrittenLikeTheOthers() {
        String read = ReportText.readable("Signatures\n  - Certificate 1:\n      Validity: Sat Jul 25 15:09:42 CEST 2026 to Sun Jul 25 15:09:42 CEST 2027\n        Issuer: CN=Test");
        assertTrue(read.contains(": del 2026-07-25 15:09:42 CEST al 2027-07-25 15:09:42 CEST"), read);
    }

    @Test
    void aWarningIsTranslatedAndWhatADerivationTakesIsNot() {
        assertEquals("Información: la versión B fija el método de la KBPK; el algoritmo de la KBPK no va en esta cabecera\n"
                        + "Info: None",
                ReportText.readable("INFO: version B determines the KBPK method; the KBPK algorithm is not encoded in this header\n"
                        + "Info: None"));
    }

    @Test
    void theCandidatesOfAnEncryptedFileAreReadInSpanish() {
        assertEquals("1. AES-256/GCM/NoPadding | FULL_CONTENT | entrada: RAW | texto: UTF8_TEXT | puntuación: 60 (base 60, relleno 0) | confianza: 99.98%\n"
                        + "Vista previa: Total: None",
                ReportText.readable("1. AES-256/GCM/NoPadding | FULL_CONTENT | enc=RAW | plain=UTF8_TEXT | score=60 (base=60, padAdj=0) | conf=99.98%\n"
                        + "   preview: Total: None"));
    }

    @Test
    void theLinesOfATreeKeepTheirPlaceAndTheirBullet() {
        assertEquals("""
                [Firma 1]
                  - Referencia 1: URI = todo el documento
                  - Certificado 1:
                Hora de la firma: 2026-12-25T14:21:51Z""", ReportText.localizeLines("""
                [Signature 1]
                  - Reference 1: URI=(whole document)
                  - Certificate 1:
                Signing time: 2026-12-25T14:21:51Z"""));
    }

    @Test
    void anArrowIsOnlyDroppedWhereItMarksALine() {
        assertEquals("Clave de sesión: 46E5C745FBFE70E919FE762A3B40BCE9\nOperación: SHA-256 (UTF-8 → Hex)",
                ReportText.readable("➜ Session Key: 46E5C745FBFE70E919FE762A3B40BCE9\nOperation: SHA-256 (UTF-8 → Hex)"));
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
    void theMessageThatAReportCarriesIsLeftAsItCame() {
        String message = "Status: Valid\nName: Ana\n\n=== RESULT ===";
        String signed = ReportText.readable("VALID OpenPGP attached signature\n\nContent:\n" + message);
        assertTrue(signed.startsWith("Firma OpenPGP") && signed.endsWith("Contenido\n" + message), signed);
        String decrypted = ReportText.readable("=== AES-GCM DECRYPTION RESULT ===\n\nPLAINTEXT (24 bytes):\n" + message + "\n\n✅ TAG VERIFIED - Integrity Confirmed\n");
        assertTrue(decrypted.contains("\n" + message + "\n"), decrypted);
        assertFalse(decrypted.contains("PLAINTEXT") || decrypted.contains("VERIFIED"), decrypted);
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
    void thePemUnderTheFirstHeadingIsTheMainValue() {
        String certificate = "-----BEGIN CERTIFICATE-----\nMIIB\n-----END CERTIFICATE-----";
        String key = "-----BEGIN PRIVATE KEY-----\nMIIE\n-----END PRIVATE KEY-----";
        List<Block> blocks = ReportText.parse("=== ISSUED CERTIFICATE ===\n\n" + certificate + "\n\n=== PRIVATE KEY (PEM) ===\n" + key + "\nIssuer: CN=Lab");
        Row main = ReportText.main(blocks, List.of());
        assertEquals(certificate, main.value());
        assertTrue(ReportText.without(blocks, main).stream().anyMatch(ReportText::isPem), "The other one stays in its place");
        assertNull(ReportText.main(ReportText.parse("=== CHAIN ===\nCertificates: 2\n\n=== FIRST ===\n" + certificate), List.of()),
                "One further down is only a part of what is told");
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
