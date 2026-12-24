package com.cryptocarver.service;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.ui.InlineErrorPresenter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the exceptions say reaches the banner in the language of the interface. */
class ErrorWordsTest {
    @TempDir
    Path temporaryDirectory;

    private static ErrorMessageScanner source;

    private I18nService spanish;

    @BeforeAll
    static void readTheSources() throws Exception {
        source = ErrorMessageScanner.scan(Path.of("src/main/java/com/cryptocarver"), file -> !NOT_ON_SCREEN.matcher(file).matches());
    }

    @BeforeEach
    void openBundles() { spanish = service(LanguagePreference.ES); }

    private static final Pattern SLOT = Pattern.compile("\\{(\\d)}");

    /** Sources whose exceptions do not reach the screen, or that speak another way. */
    private static final Pattern NOT_ON_SCREEN = Pattern.compile(
            // Their own texts, by code.
            ".*/icsf/.*|.*/process/.*|CryptoCarverCli\\.java|LocalApiServer\\.java"
            // ShellTextResolver gives these their own entries, error.wrap.*.
            + "|ui/UserFacingErrorMapper\\.java"
            // Checked against files that come with the program: help, exercises, vectors, forms, message schemas.
            + "|asn1/ASN1Parser\\.java|model/(?:help|practice)/.*|model/payments/PaymentProfile\\.java"
            + "|crypto/PaymentProfileVerifier\\.java|crypto/hsm/PayShield(?!MessageCodec).*"
            + "|ui/(?:Fxml|ModuleHost|ModuleLoader|HelpContextAdapter|UiNavigationRegistry|UiStateSnapshot|ByteFields"
            + "|ResultPanel|IcsfTokenPublication|StartPage)\\.java|utils/AppPaths\\.java"
            // Records that refuse a value only the program gives them.
            + "|crypto/hsm/(?:JnaPkcs11NativeBridge|Pkcs11(?:DiagnosticResult|InventoryResult|MechanismInventory|NativeBridge|SlotInventory))\\.java"
            + "|model/(?:Generated\\w*KeySummary|OperationDescriptor|OperationDetail|OperationFormatProfile|OperationRegistry"
            + "|OperationResult|OperationSessionLog|SessionOperationStep)\\.java");

    /** The same in both languages. */
    private static final Set<String> SAME = Set.of("Clipboard Shelf", "Key Lab", "AES Key Wrap", "PKCS#11 CMS", "PKCS#11 JWT",
            "ASiC-S PKCS#11", "PAdES PKCS#11", "CAdES-T TSA", "Error: {0}",
            // Already in Spanish in the source.
            "El tagRef debe ser un nombre de fichero simple.", "En modo fichero completo AEAD, el tagRef es obligatorio.",
            "Advertencia de Seguridad", "Error de Exportación", "Error de Importación", "No se pudo exportar la receta\n\n{0}",
            "No se pudo importar la receta\n\n{0}", "Exportando IV/Nonce o AAD\n\nEl archivo de receta contendrá el IV/Nonce o AAD.\n"
            + "La clave secreta NUNCA se exportará.\n"
            + "(Reusar un IV/Nonce con la misma clave en modo fichero o CBC compromete la seguridad).",
            // TR31Operations joins the block and what is wrong with it; each complaint has its entry.
            "{0} data {1}");

    private static final Pattern ENGLISH = Pattern.compile("\\b(?:the|with|for|and|of|is|are|must|cannot|from|this|your|invalid"
            + "|required|unsupported|missing|failed|unable|unknown|not|should|please|expected|exceeds?|contains?)\\b", Pattern.CASE_INSENSITIVE);

    private I18nService service(LanguagePreference language) {
        I18nService service = new I18nService(new AppSettings(temporaryDirectory.resolve(language + ".json")),
                I18nService.BUNDLE_BASE_NAME, Locale.ENGLISH, getClass().getClassLoader());
        service.setPreference(language);
        return service;
    }

    @Test
    void saysInSpanishWhatIsMissingOrWrong() {
        Map<String, String> sample = new TreeMap<>(Map.of(
                "Username is required.", "Falta el nombre de usuario.",
                "GCM mode requires a 16-byte tag, got 12 bytes", "El modo GCM necesita una etiqueta de autenticación de 16 bytes, no de 12",
                "Unsupported JWS algorithm: XS256", "No se admite el algoritmo JWS «XS256»",
                "PAN must be 13 to 19 digits", "El PAN debe tener entre 13 y 19 dígitos",
                "ATC must be exactly 2 bytes", "Hacen falta exactamente 2 bytes en el ATC",
                "Detached signature is required", "Indica la firma separada",
                "KS data must be a 10-byte KSN (8-byte legacy is also recognized)",
                "Bloque opcional KS. Debe ser un KSN de 10 bytes (también vale el antiguo de 8 bytes)",
                "The key is 8, 16 or 24 bytes, not 7", "La clave debe tener 8, 16 o 24 bytes, no 7"));
        // The screens put a capital where the exception has none.
        sample.put("Field 4 requires n digits", "El campo 4 solo admite dígitos (n)");
        sample.put("Hexadecimal value must be even-length hexadecimal", "Escribe el valor hexadecimal en hexadecimal, con un número par de dígitos");
        sample.forEach((english, translated) -> assertEquals(translated, ErrorWords.localize(english, spanish)));

        I18nService english = service(LanguagePreference.EN);
        for (String text : sample.keySet()) assertSame(text, ErrorWords.localize(text, english));
    }

    @Test
    void translatesTheReasonInsideAFrame() {
        for (String frame : List.of("module.wss.error.generic", "module.keys.tr31.operation", "module.wallet.operation")) {
            String told = spanish.text(frame, "Username is required.");
            assertEquals(spanish.text(frame, "Falta el nombre de usuario."), ErrorWords.localize(told, spanish));
        }
        // The operation too, whoever gives the reason.
        assertEquals("Al firmar el XML: Falta el XML firmado",
                ErrorWords.localize(spanish.text("module.xml.operationFailed", "XML signing", "Signed XML is required"), spanish));
        assertEquals("Al firmar el XML: unable to find the element",
                ErrorWords.localize(spanish.text("module.xml.operationFailed", "XML signing", "unable to find the element"), spanish));
        assertEquals("La operación PAdES ha fallado (al firmar el PDF): Falta el PDF de entrada",
                ErrorWords.localize(spanish.text("module.pades.feedback.operation", "PAdES signing", "PDF input is required"), spanish));
        assertEquals("Key block TR-31 no válido: El key block TR-31 es demasiado corto",
                ErrorWords.localize("Invalid TR-31 key block: TR-31 key block too short", spanish));
    }

    /** The dialogs put the reason in a line of its own, and the labels after "ERROR: ". */
    @Test
    void translatesTheReasonInADialogAndInALabel() {
        assertEquals("No se pudo importar la receta\n\nFalta el nombre de usuario.",
                ErrorWords.localize("No se pudo importar la receta\n\nUsername is required.", spanish));
        assertEquals("No se pudo importar la plantilla:\nFalta el nombre de usuario.\n\n"
                + "Una plantilla segura no lleva claves secretas, IV, nonces, entradas ni campos prohibidos.",
                ErrorWords.localize("Failed to import template:\nUsername is required.\n\n"
                        + "Safe templates must not contain secret keys, IVs, nonces, inputs, or forbidden fields.", spanish));
        assertEquals("Error al guardar el archivo\n/tmp/history.json (Permission denied)",
                ErrorWords.localize(spanish.text("dialog.exportHistory.saveFailure") + "\n/tmp/history.json (Permission denied)", spanish));
        for (String label : List.of("module.jose.error", "module.batch.failed", "module.process.failed")) {
            assertEquals(spanish.text(label, "Falta el nombre de usuario."),
                    ErrorWords.localize(spanish.text(label, "Username is required."), spanish));
        }
    }

    @Test
    void leavesAloneTheDataAndTheMessagesOfTheLibraries() {
        for (String text : new String[] {"", "Given final block not properly padded", "DerInputStream.getLength(): lengthTag=111, too big.",
                "La operación ha fallado: unable to parse encoded data", "La operación ha fallado: Password"}) {
            assertEquals(text, ErrorWords.localize(text, spanish));
        }
        assertEquals(null, ErrorWords.localize(null, spanish));
        assertEquals("No se admite el algoritmo JWS «Password»", ErrorWords.localize("Unsupported JWS algorithm: Password", spanish));
        assertEquals("No se admiten varios elementos «Password».", ErrorWords.localize("Multiple Password elements are not supported.", spanish));
        assertEquals("Curva desconocida: Key", ErrorWords.localize("Unknown curve: Key", spanish));
    }

    /** A new exception that can reach the screen must come with its {@code error.text.} entry in the three bundles. */
    @Test
    void everyMessageThatCanReachTheScreenHasItsSpanish() {
        assertTrue(source.messages.size() > 1500, "the scanner finds no messages: " + source.messages.size());
        List<String> missing = new ArrayList<>();
        source.messages.forEach((message, files) -> {
            if (SAME.contains(message)) return;
            String english = SLOT.matcher(message).replaceAll("7$1");
            String translated = ErrorWords.localize(english, spanish);
            if (translated.equals(english) || ENGLISH.matcher(translated).find()) missing.add(message + " " + files + " -> " + translated);
        });
        assertEquals(List.of(), missing, "add them to the end of the three bundles, as error.text.*");
    }

    /** "{0} is required" needs the name of what is required. */
    @Test
    void everyFieldThatAMessageNamesHasItsSpanish() {
        Pattern words = Pattern.compile("(?:the )?\\p{L}[\\p{L}/-]*(?: \\p{L}[\\p{L}/-]*)+");
        Set<String> missing = new TreeSet<>();
        for (String name : source.names.keySet()) {
            // Complaints about an optional TR-31 block, which are whole entries of error.text.
            if (name.matches("(?:must|contains|certificate chain) .*")) continue;
            if (words.matcher(name).matches() && ErrorWords.name(name, spanish).equals(name)) missing.add(name);
        }
        assertEquals(Set.of(), missing, "add them to the end of the three bundles, as error.name.*");
    }

    @Test
    void theThreeBundlesCarryTheSameEntries() {
        ResourceBundle english = bundle(Locale.ENGLISH);
        ResourceBundle base = bundle(Locale.ROOT);
        ResourceBundle translated = bundle(Locale.forLanguageTag("es"));
        Map<String, String> seen = new TreeMap<>();
        for (String key : english.keySet()) {
            if (!key.startsWith(ErrorWords.PREFIX) && !key.startsWith(ErrorWords.NAME_PREFIX)) continue;
            String text = english.getString(key);
            assertEquals(text, base.getString(key), key);
            assertTrue(translated.containsKey(key) && !translated.getString(key).isBlank(), key);
            assertEquals(slots(text), slots(translated.getString(key)), key);
            assertEquals(null, seen.put(key.substring(0, 11) + text, key), key);
        }
        assertTrue(seen.size() > 1400, "the error messages are missing");
        for (ResourceBundle other : List.of(base, translated)) {
            for (String key : other.keySet()) {
                if (key.startsWith(ErrorWords.PREFIX) || key.startsWith(ErrorWords.NAME_PREFIX)) assertTrue(english.containsKey(key), key);
            }
        }
    }

    /** The banner hides what looks like a secret; a translation neither shows what English hides nor loses its own words. */
    @Test
    void theTranslationKeepsWhatTheBannerHides() {
        ResourceBundle english = bundle(Locale.ENGLISH);
        List<String> wrong = new ArrayList<>();
        for (String key : english.keySet()) {
            if (!key.startsWith(ErrorWords.PREFIX)) continue;
            String told = SLOT.matcher(english.getString(key)).replaceAll("Q$1Q");
            String translated = ErrorWords.localize(told, spanish);
            Set<String> hidden = hidden(told);
            Set<String> lost = hidden(translated);
            if (!lost.containsAll(hidden)) wrong.add("shows " + hidden + ": " + translated);
            String shown = InlineErrorPresenter.redactSecrets(translated);
            if (!words(shown).containsAll(words(translated))) wrong.add("loses words: " + shown);
        }
        assertEquals(List.of(), wrong);
    }

    private static Set<String> hidden(String text) {
        Set<String> values = new TreeSet<>(Pattern.compile("Q\\dQ").matcher(text).results().map(MatchResult::group).toList());
        String shown = InlineErrorPresenter.redactSecrets(text);
        values.removeIf(shown::contains);
        return values;
    }

    private static List<String> words(String text) {
        return Pattern.compile("[\\p{L}«][\\p{L}»]+").matcher(text.replaceAll("Q\\dQ|\\[REDACTED\\w*]", "")).results().map(MatchResult::group).toList();
    }

    private static Set<String> slots(String text) {
        return new TreeSet<>(SLOT.matcher(text).results().map(MatchResult::group).toList());
    }

    private static ResourceBundle bundle(Locale locale) {
        return ResourceBundle.getBundle(I18nService.BUNDLE_BASE_NAME, locale, ErrorWords.class.getClassLoader(),
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }
}
