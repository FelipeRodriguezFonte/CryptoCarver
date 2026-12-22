package com.cryptocarver.ui;

import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** A message that hides a value in English must hide it in Spanish too. */
class TranslatedMessageRedactionTest {
    private static final String VALUE = "s3cr3t-value";

    @Test
    void hidesTheValueAfterASpanishParameterName() {
        for (String text : new String[] {"Clave privada: ", "Error al cargar la clave privada RSA: ", "Contraseña: ",
                "clave=", "Firma no válida: ", "Texto en claro: "}) {
            assertFalse(InlineErrorPresenter.redactSecrets(text + VALUE).contains(VALUE), text);
        }
    }

    @Test
    void everyTranslatedMessageHidesWhatItsEnglishTextHides() {
        ResourceBundle spanish = ResourceBundle.getBundle(I18nService.BUNDLE_BASE_NAME, Locale.forLanguageTag("es"));
        List<String> leaking = new ArrayList<>();
        UiText.keysByEnglishText().forEach((english, key) -> {
            for (int slot = 0; slot < 4; slot++) {
                if (!english.contains("{" + slot + "}")) continue;
                if (hides(english, slot) && !hides(spanish.getString(key), slot)) leaking.add(key + " {" + slot + "}");
            }
        });
        assertEquals(List.of(), leaking);
    }

    private static boolean hides(String template, int slot) {
        String text = template.replace("{" + slot + "}", VALUE).replaceAll("\\{\\d}", "x");
        return !InlineErrorPresenter.redactSecrets(text).contains(VALUE);
    }
}
