package com.cryptocarver.service;

import com.cryptocarver.crypto.icsf.IcsfSamples;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.service.InputRecognizer.Recognition;
import com.cryptocarver.service.InputRecognizer.Suggestion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputRecognizerTest {
    private static RecognizerSamples samples;

    @BeforeAll
    static void makeSamples() throws Exception {
        samples = new RecognizerSamples();
    }

    @Test
    void everySampleIsNamedForWhatItIs() {
        List<String> wrong = new ArrayList<>();
        samples.texts.forEach((name, text) -> {
            String kind = InputRecognizer.recognize(text).kind();
            if (!kind.equals(name.split(" ")[0])) wrong.add(name + " -> " + kind);
        });
        samples.files.forEach((name, file) -> {
            String kind = read(file.getKey(), file.getValue()).kind();
            if (!kind.equals(name)) wrong.add("file " + name + " -> " + kind);
        });
        assertEquals(List.of(), wrong);
    }

    @Test
    void everySuggestionNamesAnOperationThatExists() {
        List<String> unknown = new ArrayList<>();
        samples.texts.values().forEach(text -> InputRecognizer.recognize(text).suggestions().forEach(suggestion -> {
            // Track 2 is a page inside another operation: the start page test opens it.
            if (!suggestion.action().equals("track2") && OperationRegistry.getInstance().resolveNavigation(suggestion.operation()).isEmpty()) {
                unknown.add(suggestion.action() + ": " + suggestion.operation());
            }
        }));
        assertEquals(List.of(), unknown.stream().distinct().toList());
    }

    @Test
    void theSameBytesAreRecognisedInHexadecimalBase64AndInAFile() throws Exception {
        for (Map.Entry<String, byte[]> der : Map.of("certificate", samples.certificate.getEncoded(), "crl", samples.revocationList,
                "request", samples.request, "cms", samples.cms, "publicKey", samples.rsa.getPublic().getEncoded(),
                "privateKey", samples.rsa.getPrivate().getEncoded()).entrySet()) {
            assertEquals(der.getKey(), InputRecognizer.recognize(RecognizerSamples.hex(der.getValue())).kind());
            assertEquals(der.getKey(), InputRecognizer.recognize(Base64.getEncoder().encodeToString(der.getValue())).kind());
            assertEquals(der.getKey(), read("fichero", der.getValue()).kind());
        }
    }

    @Test
    void whatOnlyLooksLikeAFormatIsNotNamedAfterIt() {
        // The length it declares is not its own.
        assertEquals("text", kind("B0099P0TE00E0000" + "Z".repeat(80)));
        // The check digit is wrong.
        assertEquals("hex", kind("4111111111111112"));
        assertEquals("text", kind("hola.que.tal"));
        assertEquals("text", kind("{sin cerrar"));
        assertEquals("text", kind("contraseña"));
        assertEquals("text", kind("password"));
        assertEquals("text", kind("ABC"));
        assertEquals("hex", kind("0xDEADBEEF"));
        // It starts like an ICSF token but is not as long as it would be.
        assertEquals("hex", kind("01000000" + "00" + "5A".repeat(70)));
        // Encrypted data starts like anything.
        assertEquals("hex", kind("A3F1C09B7D2E48556677889900AABBCC1D"));
    }

    @Test
    void theFactsSayWhatMatters() {
        assertTrue(InputRecognizer.recognize(samples.texts.get("certificate")).facts().toString().contains("Laboratorio"));
        assertTrue(InputRecognizer.recognize(samples.texts.get("certificate")).facts().toString().contains("start.fact.validUntil"));
        assertTrue(InputRecognizer.recognize(samples.texts.get("jwk")).facts().toString().contains("start.fact.secret"));
        assertTrue(InputRecognizer.recognize(samples.texts.get("hex")).facts().toString().contains("start.fact.keySize"));
    }

    @Test
    void thereIsAlwaysAWayOnAndTheFormatGoesWithTheValue() {
        for (String text : List.of("Hola", "DEADBEEF", "3q2+78r+ur4AESIzRFVmdw==")) {
            Suggestion convert = InputRecognizer.recognize(text).suggestions().stream()
                    .filter(suggestion -> suggestion.action().equals("convert")).findFirst().orElseThrow();
            assertEquals(text, convert.value());
            assertEquals(text.equals("Hola") ? "Text (UTF-8)" : text.startsWith("DEAD") ? "Hexadecimal" : "Base64",
                    convert.choices().get("manualInputFormatCombo"));
        }
    }

    @Test
    void allIcsfSamplesAreRecognised() {
        for (byte[] token : List.of(IcsfSamples.aesFixed(), IcsfSamples.variableLengthCipher(),
                IcsfSamples.desTripleK1K2K1(), IcsfSamples.pkaRsa2048())) {
            assertEquals("icsf", kind(RecognizerSamples.hex(token)));
        }
    }

    /** A number that passes as a card may also be a key. */
    @Test
    void aCardNumberKeepsTheOtherWaysOn() {
        assertTrue(InputRecognizer.recognize("4111111111111111").suggestions().stream()
                .anyMatch(suggestion -> suggestion.action().equals("checkKey")));
    }

    @Test
    void nothingAndTooMuchAreHandled() {
        assertNull(InputRecognizer.recognize(""));
        assertNull(InputRecognizer.recognize(" \n"));
        Recognition large = InputRecognizer.recognize(Path.of("grande.bin"), new byte[] {1, 2}, null);
        assertEquals("file", large.kind());
        assertEquals(List.of("fileCipher", "fileConvert"), large.suggestions().stream().map(Suggestion::action).toList());
    }

    private static String kind(String text) {
        return InputRecognizer.recognize(text).kind();
    }

    private static Recognition read(String name, byte[] content) {
        return InputRecognizer.recognize(Path.of(name), content, content);
    }
}
