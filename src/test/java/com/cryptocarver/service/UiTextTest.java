package com.cryptocarver.service;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.ui.ModuleTextCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiTextTest {
    @TempDir
    Path temporaryDirectory;

    /** Everyday English words: a form text with one of them is a sentence or a label, not a technical value. */
    private static final Pattern ENGLISH = Pattern.compile("\\b(the|with|for|and|of|to|is|are|not|from|this|your|enter"
            + "|select|use|using|only|or|here|required|key|file|name|optional|private|public|data|text|certificate|save"
            + "|load|open|unknown|sign|verify|generate|encrypt|decrypt|show|paste|results?|will|no)\\b",
            Pattern.CASE_INSENSITIVE);

    /** JWK and TR-31 field names, sample addresses and values that are the same in every language. */
    private static final Set<String> TECHNICAL = Set.of("result", "https://your-tsa.example/", "ENCRYPT", "DECRYPT",
            "Key Check Value (KCV):", "Key Block Protection Key (hex)", "🏷 Atalla Key Block (AKB)",
            "kid, typ, cty, x5c, x5t, x5t#S256, public jwk", "use:", "sign, verify", "03, 010001", "No");

    private I18nService service(LanguagePreference language) {
        I18nService service = new I18nService(new AppSettings(temporaryDirectory.resolve("settings.json")),
                I18nService.BUNDLE_BASE_NAME, Locale.ENGLISH, getClass().getClassLoader());
        service.setPreference(language);
        return service;
    }

    @Test
    void theSizeOfAMacIsSaidInSpanish() {
        I18nService spanish = service(LanguagePreference.ES);
        assertEquals("AES CBC-MAC · tag de 8 bytes (medio último bloque) · clave: 16 bytes",
                UiText.localize("AES CBC-MAC · 8-byte tag (half of the last block) · key: 16 bytes", spanish));
        assertEquals("MAC antiguo o de pagos · tag de 4 bytes (medio último bloque) · clave: 8 bytes",
                UiText.localize("Legacy/payment MAC · 4-byte tag (half of the last block) · key: 8 bytes", spanish));
    }

    @Test
    void translatesWholeTextsAndMessagesWithAVariablePart() {
        I18nService spanish = service(LanguagePreference.ES);
        assertEquals("Formato de salida:", UiText.localize("Output Format:", spanish));
        assertEquals("Error al generar la clave: bad size", UiText.localize("Error generating key: bad size", spanish));
        assertEquals("Convertido de Hex a Base64", UiText.localize("Converted from Hex to Base64", spanish));
        // The most specific message wins over "Copied {0}".
        assertEquals("Clave pública RSA copiada al portapapeles",
                UiText.localize("Copied RSA public key to clipboard", spanish));
        // The variable part is translated too when it is a known text.
        assertEquals("Error al generar la clave: Error desconocido",
                UiText.localize("Error generating key: Unknown error", spanish));
    }

    @Test
    void leavesEnglishAndUnknownTextsAlone() {
        String message = "Error generating key: bad size";
        assertSame(message, UiText.localize(message, service(LanguagePreference.EN)));
        I18nService spanish = service(LanguagePreference.ES);
        for (String text : new String[] {"SHA-256", "A1B2C3 $1 {0}", ""}) assertSame(text, UiText.localize(text, spanish));
        assertEquals(null, UiText.localize(null, spanish));
    }

    @Test
    void everySharedTextHasASpanishValueWithTheSamePlaceholders() {
        I18nService spanish = service(LanguagePreference.ES);
        Pattern slot = Pattern.compile("\\{\\d}");
        UiText.keysByEnglishText().forEach((english, key) -> {
            assertTrue(spanish.getBundle().containsKey(key), key);
            Set<String> expected = new HashSet<>();
            slot.matcher(english).results().forEach(match -> expected.add(match.group()));
            Set<String> actual = new HashSet<>();
            slot.matcher(spanish.text(key)).results().forEach(match -> actual.add(match.group()));
            assertEquals(expected, actual, key);
        });
    }

    /** A new label in a module's form must come with its translation. The shell translates its own controls by id. */
    @Test
    void moduleFormsHaveNoEnglishTextWithoutTranslation() throws Exception {
        Set<String> translated = new HashSet<>();
        for (Map<String, String> module : ModuleTextCatalog.allModules()) translated.addAll(module.keySet());
        List<String> missing = new ArrayList<>();
        try (Stream<Path> forms = Files.list(Path.of("src/main/resources/fxml"))) {
            for (Path form : forms.filter(path -> path.toString().endsWith(".fxml")
                    && !path.endsWith("main-view-modern.fxml")).sorted().toList()) {
                NodeList elements = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                        .parse(form.toFile()).getElementsByTagName("*");
                for (int index = 0; index < elements.getLength(); index++) {
                    for (String attribute : List.of("text", "promptText")) {
                        String text = ((Element) elements.item(index)).getAttribute(attribute);
                        if (text.startsWith("%") || text.startsWith("-----BEGIN") || text.startsWith("{") || !ENGLISH.matcher(text).find()) continue;
                        if (text.startsWith("\\")) text = text.substring(1);
                        if (!translated.contains(text) && !TECHNICAL.contains(text)) {
                            missing.add(form.getFileName() + ": " + text);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), missing);
    }
}
