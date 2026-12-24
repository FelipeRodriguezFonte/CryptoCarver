package com.cryptocarver.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** An empty field is something to fill in, not an operation that failed. */
class MissingInputTest {
    @ParameterizedTest
    @ValueSource(strings = {"Indica la clave privada", "Falta el IV", "Introduce los datos de entrada.", "La clave es obligatoria",
            "Please enter the KEK", "Key is required", "No certificate selected", "The input cannot be empty"})
    void whatAsksForADatumIsARequest(String detail) {
        assertNotNull(MissingInput.request(error(detail)), detail);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mac check in GCM failed", "El KCV no coincide", "Unsupported algorithm: RC2", "Clave de 15 bytes: debe tener 16"})
    void whatWentWrongIsNot(String detail) {
        assertNull(MissingInput.request(error(detail)), detail);
    }

    @Test
    void theRequestIsTheHeadline() {
        assertEquals("Indica la clave privada.", InlineErrorPresenter.headline(error("No se puede firmar: indica la clave privada")));
    }

    private static UserFacingError error(String detail) { return new UserFacingError("Error", detail, "", null, null, null); }
}
