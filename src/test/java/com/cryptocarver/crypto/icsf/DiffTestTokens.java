package com.cryptocarver.crypto.icsf;

/**
 * Lets tests of the {@code diff} sub-package reach {@link IcsfTestTokens}, which is
 * package-private by design, without widening it.
 */
public final class DiffTestTokens {

    private DiffTestTokens() { }

    /** A DES external token with its own key material, so no two tokens share bytes. */
    public static byte[] des(String keyType, int keyLength, Integer byte59, boolean noExport, int seed) {
        byte[] material = new byte[keyLength];
        for (int index = 0; index < keyLength; index++) {
            material[index] = (byte) (seed * 31 + index * 7 + 1);
        }
        return IcsfTestTokens.des(keyType, keyLength, byte59, noExport, material);
    }

    public static String hex(byte[] data) {
        return IcsfHex.hex(data);
    }
}
