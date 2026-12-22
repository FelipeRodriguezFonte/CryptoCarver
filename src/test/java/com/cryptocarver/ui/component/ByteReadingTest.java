package com.cryptocarver.ui.component;

import com.cryptocarver.ui.component.ByteReading.Separators;
import com.cryptocarver.ui.component.ByteReading.State;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** What the line under a data field says, in the English the test build runs in. */
class ByteReadingTest {
    @Test
    void anEmptyFieldSaysNothing() {
        assertEquals(new ByteReading(State.EMPTY, 0, ""), ByteReading.hex("  ", Separators.SPACES, 8));
        assertEquals(State.EMPTY, ByteReading.of(null, "Base64").state());
    }

    @Test
    void hexadecimalSaysItsSize() {
        assertReading(State.READY, 1, "Hexadecimal · 1 byte", ByteReading.hex("0a", Separators.NONE));
        assertReading(State.READY, 2, "Hexadecimal · 2 bytes", ByteReading.hex(" 0A FF\n", Separators.SPACES, 2));
    }

    @Test
    void anOddDigitCanStillBeCompletedUnlessTheFieldIsFull() {
        ByteReading typing = ByteReading.hex("0A1", Separators.SPACES, 2);
        assertReading(State.UNFINISHED, 1, "Hexadecimal · one digit is missing: 3 so far, and every byte takes two", typing);
        assertEquals(State.WRONG, ByteReading.hex("0A1B2", Separators.SPACES, 2).state());
    }

    @Test
    void theLengthsTheOperationTakesAreNamed() {
        assertReading(State.UNFINISHED, 15, "Hexadecimal · 15 bytes, but it needs 16, 24 or 32",
                ByteReading.hex("00".repeat(15), Separators.SPACES, 16, 24, 32));
        assertEquals(State.WRONG, ByteReading.hex("00".repeat(33), Separators.SPACES, 16, 24, 32).state());
    }

    @Test
    void aWrongCharacterIsLocatedInTheTextButNeverRepeated() {
        ByteReading wrong = ByteReading.hex("0A FZ", Separators.SPACES);
        assertReading(State.WRONG, 0, "Character 5 is not hexadecimal (0-9, A-F)", wrong);
        assertFalse(wrong.message().contains("Z"));
    }

    @Test
    void separatorsFollowWhatEachOperationDrops() {
        assertEquals("Remove the separators: this field only takes digits",
                ByteReading.hex("0A:FF", Separators.SPACES).message());
        assertEquals(2, ByteReading.hex("0A:FF", Separators.SPACES_COLONS_DASHES).bytes());
        assertEquals(State.WRONG, ByteReading.hex("0A FF", Separators.NONE).state());
        assertEquals(3, ByteReading.hex("0x0A, 0xFF, 0x01", Separators.DUMP).bytes());
        assertEquals(2, ByteReading.hex("h'0AFF'", Separators.ANYTHING).bytes());
    }

    @Test
    void anotherFormatIsRecognised() {
        assertEquals("Not hexadecimal: it looks like Base64",
                ByteReading.hex("SGVsbG8gd29ybGQhIQ==", Separators.SPACES).message());
        assertEquals("Not hexadecimal: it looks like PEM",
                ByteReading.hex("-----BEGIN PUBLIC KEY-----", Separators.SPACES).message());
        assertEquals("Not hexadecimal: it looks like PEM",
                ByteReading.hex("-----BEGIN PUBLIC KEY-----", Separators.ANYTHING).message());
    }

    @Test
    void aSelectorDecidesHowTheTextIsRead() {
        assertEquals("Text (UTF-8) · 5 bytes", ByteReading.of("Año1", "Text (UTF-8)").message());
        assertEquals("Hexadecimal · 2 bytes", ByteReading.of("CAFE", "Hexadecimal").message());
        assertEquals("Base64 · 3 bytes", ByteReading.of("CAFE", "Base64").message());
        assertEquals("Not valid Base64", ByteReading.of("CAF", "Base64").message());
        assertEquals("Base64URL · 2 bytes", ByteReading.of("-_8", "Base64URL").message());
        assertEquals("Binary · 1 byte", ByteReading.of("01000001", "Binary").message());
    }

    private static void assertReading(State state, int bytes, String message, ByteReading actual) {
        assertEquals(new ByteReading(state, bytes, message), actual);
    }
}
