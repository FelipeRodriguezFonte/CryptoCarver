package com.cryptocarver.ui;

import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardEntry.Format;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.ui.ShelfFit.Role;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShelfFitTest {
    private static final String KEY = "000102030405060708090A0B0C0D0E0F";

    @Test
    void eachNameSaysWhatTheValueIsFor() {
        assertEquals(Role.KEY, role("KBPK"));
        assertEquals(Role.KEY, role("Generated Key"));
        assertEquals(Role.IV, role("IV / Nonce"));
        assertEquals(Role.TAG, role("Authentication tag"));
        assertEquals(Role.DATA, role("Ciphertext and tag together"));
        assertEquals(Role.PIN_BLOCK, role("PIN block"));
        assertEquals(Role.PIN, role("PIN"));
        assertEquals(Role.PUBLIC_KEY, role("Public Key"));
        assertEquals(Role.CERTIFICATE, ShelfFit.roleOf("Output", "-----BEGIN CERTIFICATE-----\nAA==\n-----END CERTIFICATE-----"));
    }

    /** It has only letters and digits, and it was taken for Base64: nothing let it go to its own page. */
    @Test
    void aKeyBlockIsText() {
        assertEquals(Format.TEXT, Format.inferFormat("B0080B0TB00E000008BA2DEFE35EA6D5C3193DB66B44EE0BBE2519AA414E8D505449ED9A54EFBC10"));
        assertEquals(Format.BASE64, Format.inferFormat("AAECAwQFBgcICQoLDA0ODw=="));
    }

    @Test
    void theWholeOperationIsSavedWithoutItsChoicesNorItsPasswords() {
        ClipboardEntry main = new ClipboardEntry("Ciphertext", "9F8E7D6C5B4A39281706F5E4D3C2B1A0", Format.HEX, Classification.PUBLIC, "Symmetric Encrypt", "AES-128")
                .inGroup(ShelfCapture.newGroup());
        List<ClipboardEntry> with = ShelfCapture.companions(main, List.of(
                OperationFact.of("Key", KEY, Kind.INPUT, Classification.SECRET),
                OperationFact.of("Algorithm", "AES-128", Kind.SETTING, Classification.PUBLIC),
                OperationFact.of("Key Store Password", "an example", Kind.INPUT, Classification.SECRET),
                OperationFact.of("Ciphertext", main.getValue(), Kind.OUTPUT, Classification.PUBLIC),
                OperationFact.of("Authentication tag", "EE4D6EEC10152F3CADCD073DD5BF09AB", Kind.OUTPUT, Classification.PUBLIC)));
        assertEquals(List.of("Key", "Authentication tag"), with.stream().map(ClipboardEntry::getLabel).toList());
        for (ClipboardEntry one : with) {
            assertEquals(main.getGroup(), one.getGroup());
            assertEquals(main.getCreatedAt(), one.getCreatedAt());
            assertNotEquals(main.getId(), one.getId());
        }
    }

    @Test
    void theResultIsCalledAsOnItsPage() {
        OperationFact shown = OperationFact.of("KCV (VISA)", "EEF94033", Kind.OUTPUT, null);
        assertEquals("KCV (VISA)", ShelfCapture.nameOf("eef94033", List.of(shown), "Generate Symmetric Key"));
        assertEquals("MAC", ShelfCapture.nameOf("AD5F23608CD0AA63", List.of(), "MAC Generated"));
    }

    private static Role role(String name) { return ShelfFit.roleOf(name, KEY); }
}
