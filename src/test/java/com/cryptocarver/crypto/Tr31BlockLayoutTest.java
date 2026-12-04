package com.cryptocarver.crypto;

import com.cryptocarver.crypto.Tr31BlockLayout.SectionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class Tr31BlockLayoutTest {
    private static final String EXAMPLE = "B0120P0TE00N02000005EPB130000000000000000C9B9A79FD08660025B8C9108A7F5EF30ABBF825EFC3AA0E94A00191196736300972E67CE66500BA";

    private static int total(Tr31BlockLayout layout) {
        return layout.segments().stream().mapToInt(Tr31BlockLayout.Segment::length).sum();
    }

    @Test
    void referenceBlockIsLaidOutFieldByField() {
        var layout = Tr31BlockLayout.of(EXAMPLE);
        var header = layout.section(SectionType.HEADER).segments();
        assertEquals(9, header.size());
        assertEquals("B", header.get(0).value());
        assertTrue(header.get(0).meaning().contains("key derivation binding"));
        assertEquals("0120", header.get(1).value());
        assertEquals(1, header.get(1).offset());
        assertEquals("P0", header.get(2).value());
        assertEquals("Triple DES", header.get(3).meaning());
        assertEquals("Key versioning not used", header.get(5).meaning());
        assertEquals("02", header.get(7).value());

        var optional = layout.section(SectionType.OPTIONAL_BLOCKS);
        assertEquals(24, optional.characters());
        var segments = optional.segments();
        assertEquals(6, segments.size());
        assertEquals(16, segments.get(0).offset());
        assertEquals("00", segments.get(0).value());
        assertEquals("Proprietary (numeric ID) — Thales: Key Status", segments.get(0).meaning());
        assertEquals("05", segments.get(1).value());
        assertEquals("E", segments.get(2).value());
        assertEquals("Proprietary data (not decoded)", segments.get(2).meaning());
        assertEquals("PB", segments.get(3).value());
        assertEquals("Padding", segments.get(3).meaning());
        assertEquals("13", segments.get(4).value());
        assertEquals(15, segments.get(5).length());
        assertTrue(segments.get(5).meaning().contains("15 characters"));
        assertFalse(layout.segments().stream().anyMatch(s -> s.meaning().contains("Unknown optional block")));

        var encrypted = layout.section(SectionType.ENCRYPTED_KEY_DATA);
        assertEquals(64, encrypted.characters());
        assertEquals(32, encrypted.bytes());
        assertEquals(40, encrypted.segments().get(0).offset());
        var mac = layout.section(SectionType.AUTHENTICATOR);
        assertEquals(16, mac.characters());
        assertEquals(8, mac.bytes());
        assertEquals(EXAMPLE.substring(104), mac.segments().get(0).value());
        assertEquals(120, total(layout));
        assertTrue(layout.warnings().isEmpty(), layout.warnings().toString());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void publishedVectorsSumToTheirLengthAndMacMatchesTheUnwrap(int vector) throws Exception {
        String block = Tr31TestVectors.blocks[vector];
        var layout = Tr31BlockLayout.of(block);
        assertEquals(block.length(), total(layout));
        int expectedMacChars = switch (Tr31TestVectors.versions[vector]) { case 'B' -> 16; case 'D' -> 32; default -> 8; };
        var mac = layout.section(SectionType.AUTHENTICATOR);
        assertEquals(expectedMacChars, mac.characters());
        assertEquals(block.substring(block.length() - expectedMacChars), mac.segments().get(0).value());
        assertTrue(layout.warnings().isEmpty(), layout.warnings().toString());
        assertEquals(Tr31TestVectors.keys[vector], TR31Operations.unwrapKey(Tr31TestVectors.protectionKeys[vector], block));
        // A change inside the range the layout calls MAC must be rejected by the unwrap.
        char last = block.charAt(block.length() - 1);
        String tampered = block.substring(0, block.length() - 1) + (last == '0' ? '1' : '0');
        assertThrows(Exception.class, () -> TR31Operations.unwrapKey(Tr31TestVectors.protectionKeys[vector], tampered));
    }

    @Test
    void wrappedVersionDAndCBlocksAreLaidOutConsistentlyWithUnwrap() throws Exception {
        String aesKbpk = "1111111111111111222222222222222233333333333333334444444444444444";
        String tdesKbpk = "89E88CF7931444F334BD7547FC3F380C";
        String key = "CB04A4CE4FA81CA73DBA2C6129C22345";
        String d = TR31Operations.wrapKey(aesKbpk, key, "P0", 'D', 'T', 'E', 'N', "");
        String c = TR31Operations.wrapKey(tdesKbpk, key, "P0", 'C', 'T', 'E', 'N', "");
        for (String block : new String[] {d, c}) {
            var layout = Tr31BlockLayout.of(block);
            assertEquals(block.length(), total(layout));
            int macChars = block.charAt(0) == 'D' ? 32 : 8;
            assertEquals(macChars, layout.section(SectionType.AUTHENTICATOR).characters());
            assertTrue(layout.warnings().isEmpty(), layout.warnings().toString());
            assertEquals(key, TR31Operations.unwrapKey(block.charAt(0) == 'D' ? aesKbpk : tdesKbpk, block));
        }
    }

    @Test
    void truncatedBlocksProduceWarningsWithoutThrowing() {
        for (String block : new String[] {
                "", "B01", EXAMPLE.substring(0, 20), EXAMPLE.substring(0, 30), EXAMPLE.substring(0, 60),
                EXAMPLE.substring(0, 112), "B0120P0TE00N02000005", "Z9999P0TE00N0200XXXX", EXAMPLE + "FF"}) {
            var layout = Tr31BlockLayout.of(block);
            assertFalse(layout.warnings().isEmpty(), "no warning for: " + block);
        }
        var cut = Tr31BlockLayout.of(EXAMPLE.substring(0, 30));
        assertTrue(cut.warnings().stream().anyMatch(w -> w.contains("truncated")));
        assertEquals(30, total(cut));
        var trailing = Tr31BlockLayout.of(EXAMPLE + "FF");
        assertEquals(120, total(trailing));
    }

    @Test
    void encryptedDataThatIsNotWholeCipherBlocksIsFlagged() {
        String block = "B0036P0TE00N0000" + "AABBCCDD" + "0011223344556677";
        var layout = Tr31BlockLayout.of(block);
        assertTrue(layout.warnings().stream().anyMatch(w -> w.contains("cipher blocks")));
    }
}
