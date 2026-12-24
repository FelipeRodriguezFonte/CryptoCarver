package com.cryptocarver.service;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class I18nServiceTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void resolvesSpanishAndEnglishWithoutChangingTechnicalArguments() {
        AppSettings settings = new AppSettings(temporaryDirectory.resolve("settings.json"));
        I18nService service = new I18nService(settings, I18nService.BUNDLE_BASE_NAME,
                Locale.ENGLISH, getClass().getClassLoader());

        assertEquals("File", service.text("menu.file"));
        service.setPreference(LanguagePreference.ES);
        assertEquals(Locale.forLanguageTag("es"), service.getLocale());
        assertEquals("Archivo", service.text("menu.file"));
        assertEquals("Algoritmo: SHA-256", service.text("technical", "SHA-256"));
        String pem = "-----BEGIN PUBLIC KEY-----";
        assertTrue(service.text("technical", pem).endsWith(pem),
                "PEM and other technical values remain caller-owned data");
        service.setPreference(LanguagePreference.EN);
        assertEquals("File", service.text("menu.file"));
    }

    @Test
    void secretFieldNoticeAgreesInNumber() {
        AppSettings settings = new AppSettings(temporaryDirectory.resolve("settings.json"));
        I18nService service = new I18nService(settings, I18nService.BUNDLE_BASE_NAME,
                Locale.ENGLISH, getClass().getClassLoader());
        assertEquals("1 field containing a secret was not saved.", service.text("savedSessions.redactedCount", 1L));
        assertEquals("3 fields containing secrets were not saved.", service.text("savedSessions.redactedCount", 3L));
        service.setPreference(LanguagePreference.ES);
        assertEquals("No se guardó 1 campo con secretos.", service.text("savedSessions.redactedCount", 1L));
        assertEquals("No se guardaron 12 campos con secretos.", service.text("savedSessions.redactedCount", 12L));
    }

    /**
     * The service calls its listeners on the FX thread already. Queueing the work again shows the old language until the
     * queue moves on, and a closed screen that nobody has collected yet comes back to life in that queue: in the UI
     * tests that was up to 1.7 GB of closed shells, and one test ran out of time collecting them.
     */
    @Test
    void noScreenPutsItsNewLanguageInAQueue() throws Exception {
        Pattern queued = Pattern.compile("locale\\s*->\\s*\\{?\\s*(?:javafx\\.application\\.)?Platform\\.runLater");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<String> found = new ArrayList<>();
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                if (queued.matcher(Files.readString(file)).find()) found.add(file.getFileName().toString());
            }
            assertEquals(List.of(), found);
        }
    }

    @Test
    void missingKeyFallsBackToEnglishThenToKey() {
        AppSettings settings = new AppSettings(temporaryDirectory.resolve("settings.json"));
        I18nService service = new I18nService(settings, "i18n.testmessages",
                Locale.ENGLISH, getClass().getClassLoader());

        service.setPreference(LanguagePreference.ES);
        assertEquals("English fallback", service.text("known"));
        assertEquals("missing.key", service.text("missing.key"));

        I18nService missingBundle = new I18nService(settings, "i18n.bundle-that-does-not-exist",
                Locale.ENGLISH, getClass().getClassLoader());
        assertEquals("still.safe", missingBundle.text("still.safe"));
    }

    @Test
    void aListenerNobodyHoldsStopsBeingNotified() {
        AppSettings settings = new AppSettings(temporaryDirectory.resolve("settings.json"));
        I18nService service = new I18nService(settings, I18nService.BUNDLE_BASE_NAME,
                Locale.ENGLISH, getClass().getClassLoader());
        AtomicInteger notifications = new AtomicInteger();

        // Registered and immediately unreachable, the way a screen's listener becomes once the
        // screen is gone. The service must not be what keeps it alive: holding listeners
        // strongly meant every controller ever built stayed registered, and a suite run
        // accumulated thousands of them, each re-localizing a screen nobody could see.
        service.addLocaleChangeListener(locale -> notifications.incrementAndGet());
        System.gc();

        service.setPreference(LanguagePreference.ES);
        assertEquals(0, notifications.get(), "A listener nobody holds must not be notified");

        Consumer<Locale> held = locale -> notifications.incrementAndGet();
        service.addLocaleChangeListener(held);
        System.gc();
        service.setPreference(LanguagePreference.EN);
        assertEquals(1, notifications.get(), "A listener its owner still holds must be notified");
    }

    @Test
    void systemPreferenceResolvesSystemLocaleAndNotifiesListeners() {
        AppSettings settings = new AppSettings(temporaryDirectory.resolve("settings.json"));
        I18nService service = new I18nService(settings, I18nService.BUNDLE_BASE_NAME,
                Locale.forLanguageTag("es-ES"), getClass().getClassLoader());
        AtomicReference<Locale> notified = new AtomicReference<>();
        // The service holds listeners weakly, so the caller owns this reference.
        Consumer<Locale> listener = notified::set;
        service.addLocaleChangeListener(listener);

        assertEquals(LanguagePreference.SYSTEM, service.getPreference());
        assertEquals(Locale.forLanguageTag("es"), service.getLocale());
        service.setPreference(LanguagePreference.EN);
        assertEquals(Locale.ENGLISH, notified.get());
        service.setPreference(LanguagePreference.SYSTEM);
        assertEquals(Locale.forLanguageTag("es"), service.getLocale());
        assertEquals(Locale.forLanguageTag("es"), notified.get());
    }

    @Test
    void persistsAndRestoresPreference() {
        Path file = temporaryDirectory.resolve("settings.json");
        AppSettings settings = new AppSettings(file);
        settings.setLanguagePreference(LanguagePreference.ES);

        AppSettings restored = new AppSettings(file);
        assertEquals(LanguagePreference.ES, restored.getLanguagePreference());
        assertTrue(java.nio.file.Files.exists(file));
    }
}
