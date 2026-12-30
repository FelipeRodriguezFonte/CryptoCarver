package com.cryptocarver.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class EpochTimestampConverterTest {
    @Test
    void convertsEpochSecondsToUtcTimestamp() {
        assertEquals("1970-01-01T00:00:00Z", EpochTimestampConverter.toUtc("0"));
    }

    @Test
    void acceptsWhitespaceAroundEpochSeconds() {
        assertEquals("1970-01-01T00:00:01Z", EpochTimestampConverter.toUtc(" 1 "));
    }

    @Test
    void rejectsNonNumericEpochSeconds() {
        assertThrows(NumberFormatException.class, () -> EpochTimestampConverter.toUtc("invalid"));
    }

    @Test
    void convertsADateBackToSecondsTakingUtcWhenItHasNoOffset() {
        assertEquals(1767089700L, EpochTimestampConverter.toEpoch("2025-12-30T10:15:00Z"));
        assertEquals(1767089700L, EpochTimestampConverter.toEpoch(" 2025-12-30 10:15 "));
        assertEquals(1767089700L, EpochTimestampConverter.toEpoch("2025-12-30T11:15:00+01:00"));
        assertEquals(1767052800L, EpochTimestampConverter.toEpoch("2025-12-30"));
        assertThrows(java.time.format.DateTimeParseException.class, () -> EpochTimestampConverter.toEpoch("yesterday"));
    }
}
