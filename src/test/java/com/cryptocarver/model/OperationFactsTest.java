package com.cryptocarver.model;

import com.cryptocarver.model.ClipboardEntry.Format;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact.Kind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OperationFactsTest {
    @Test
    void aValueIsReadWithItsName() {
        assertEquals(Format.TEXT, OperationFact.formatOf("PAN", "4123456789012345"));
        assertEquals(Format.TEXT, OperationFact.formatOf("Header", "B0080B0TB00E0000"));
        assertEquals(Format.HEX, OperationFact.formatOf("KCV (VISA)", "123456"));
        assertEquals(Format.HEX, OperationFact.formatOf("Key", "000102030405060708090A0B0C0D0E0F"));
        assertEquals(Format.TEXT, OperationFact.formatOf("Host", "certificates-internal-services.example"));
    }

    @Test
    void theSameBytesAreTheSameValueHoweverTheyAreWritten() {
        OperationFact hex = OperationFact.of("Ciphertext", "00010203 04050607 08090A0B 0C0D0E0F", Kind.OUTPUT, null);
        OperationFact base64 = OperationFact.of("Input", "AAECAwQFBgcICQoLDA0ODw==", Kind.INPUT, null);
        assertTrue(hex.sameValueAs(base64));
        assertTrue(hex.isTelling());
        assertFalse(OperationFact.of("CVV", "561", Kind.OUTPUT, null).isTelling(), "Three digits can be equal by chance");
    }

    @Test
    void programsFindEachDatumByAPlainNameAndNeverTwoUnderTheSame() {
        assertEquals("kcvVisa", OperationFact.idOf("KCV (VISA)"));
        assertEquals("oid_2_5_4_3", OperationFact.idOf("2.5.4.3"));
        List<OperationFact> facts = OperationFacts.of(List.of(
                new OperationFact("tr31KbpkExport", "KBPK", "00112233445566778899AABBCCDDEEFF", Kind.INPUT, Classification.SECRET, null),
                new OperationFact("jwtAlgo", "Algorithm", "HS256", Kind.SETTING, null, null),
                new OperationFact("jweAlgo", "Algorithm", "A128KW", Kind.SETTING, null, null)), null, List.of());
        assertEquals(List.of("kbpk", "algorithm", "algorithm2"), facts.stream().map(OperationFact::id).toList());
    }

    @Test
    void whatIsMadeToBeSentIsNotAKeyAndTheCodeOfACardIsNotForEveryone() {
        assertEquals(Classification.SENSITIVE, OperationFacts.classificationOfResult("MAC Generated", Classification.SECRET));
        assertEquals(Classification.SECRET, OperationFacts.classificationOfResult("Generate Symmetric Key", Classification.SECRET));
        assertEquals(Classification.SENSITIVE, OperationFacts.classificationOfResult("Generate CVV", Classification.PUBLIC));
    }

    @Test
    void aFieldIsAsSecretAsWhatItsNameSays() {
        for (String secret : List.of("KBPK", "Key to Wrap", "PIN", "Private Key", "CVK A")) {
            assertEquals(Classification.SECRET, OperationFacts.classificationOf(secret, "00112233445566778899AABBCCDDEEFF"), secret);
        }
        for (String known : List.of("IV / Nonce", "KSN", "Public Key", "KCV", "Key Usage")) {
            assertNotEquals(Classification.SECRET, OperationFacts.classificationOf(known, "0011223344556677"), known);
        }
    }

    @Test
    void theSizeOfWhatIsAlreadyThereIsNotADatum() {
        assertTrue(OperationFacts.isOwnSize("Input", "16 bytes"));
        assertFalse(OperationFacts.isOwnSize("Key", "00112233"));
    }

    /** How many bytes were asked for is not something to put in a field of another page. */
    @Test
    void aNumberThatSaysHowMuchIsNoDatum() {
        for (String id : java.util.List.of("bytes", "length", "outputLength", "pathLengthCa", "validityDays", "pbes2Iterations", "decoyDigests")) {
            assertTrue(OperationFacts.isQuantity(id, "16"), id);
        }
        for (String id : java.util.List.of("pin", "expiry", "serviceCode", "panSeq", "atc", "operandA", "offset", "keyTypeCode", "account")) {
            assertFalse(OperationFacts.isQuantity(id, "1234"), id);
        }
        assertFalse(OperationFacts.isQuantity("bytes", "00FF"), "Those are the bytes themselves");
    }
}
