package com.cryptocarver.ui;

import com.cryptocarver.crypto.SymmetricCipher;
import com.cryptocarver.util.DataConverter;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Complements the existing CBC/Base64/container/GCM coverage with sampling and no candidates. */
class EncryptedFileAnalysisRefactorCharacterizationTest {
    @TempDir Path dir;

    @ParameterizedTest
    @CsvSource({"sampled, 33bc56855cdeffccf8d4aae4fb7abe321b483313a63df0152cc6cdfa7405f461, 3a50cccf72d63c466f4029009eaba363d4b8c78c0ef5872264df89b281a5f1bd", "no-candidates, 070a993b122b0da60b4ed59d0f201cd77dd679358964b938c6c229af954fe18b, e2308a28be30776fc7f81df7b93430d564a89395ad190850f49a702f9247a157"})
    void normalizedReportsRemainIdentical(String scenario, String textDigest, String htmlDigest) throws Exception {
        Random random = new Random(7601L);
        byte[] key = new byte[16];
        byte[] iv = new byte[16];
        random.nextBytes(key);
        random.nextBytes(iv);
        byte[] plaintext = ("Invented sampling fixture for assignment 76.\n".repeat(6))
                .getBytes(StandardCharsets.US_ASCII);
        byte[] ciphertext = SymmetricCipher.encrypt(plaintext, key, "AES-128", "CBC", "PKCS5Padding", iv, null);
        Path source = dir.resolve(scenario + ".bin");
        Files.write(source, ciphertext);
        boolean sampled = scenario.equals("sampled");
        var options = new EncryptedFileAnalyzer.FileAnalysisOptions(new int[] {64}, true, false, 8,
                EncryptedFileAnalyzer.FileDataEncoding.RAW, sampled ? 32 : 262144);
        byte[] analysisKey = sampled ? key : new byte[] {76};
        var outcome = new EncryptedFileAnalyzer(new EncryptedFileAnalyzer.CipherInputs(
                DataConverter.bytesToHex(iv), "", false, "", false)).analyze(source, analysisKey, options);
        assertEquals(sampled, outcome.hasCandidate());
        assertEquals(sampled ? 32 : ciphertext.length, outcome.analysedBytes().length);
        if (sampled) assertTrue(outcome.reportText().contains(" (sampled)"));
        else assertTrue(outcome.reportText().contains("No valid decryption candidates found."));
        Path html;
        try (Stream<Path> files = Files.walk(dir)) {
            html = files.filter(path -> path.getFileName().toString().equals("report.html"))
                    .findFirst().orElseThrow();
        }
        String text = Files.readString(html.resolveSibling("report.txt"));
        assertEquals(outcome.reportText(), text);
        assertAll(scenario,
                () -> assertEquals(textDigest, digest(text)),
                () -> assertEquals(htmlDigest, digest(Files.readString(html))));
    }

    private String digest(String value) throws Exception {
        String normalized = value.replace(dir.toAbsolutePath().toString(), "<DIR>")
                .replaceAll("analysis_([A-Za-z0-9._-]+?)_\\d{8}_\\d{6}", "analysis_$1_<TS>")
                .replace("\r\n", "\n");
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(normalized.getBytes(StandardCharsets.UTF_8)));
    }
}
