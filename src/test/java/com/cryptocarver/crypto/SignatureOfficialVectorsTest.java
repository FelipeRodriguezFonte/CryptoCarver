package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SignatureOfficialVectorsTest {
    private static final byte[] MESSAGE = "Documento de laboratorio v1".getBytes(StandardCharsets.UTF_8);

    /** NIST CAVP 186-3 SigGen PKCS#1 v1.5: first 2048-bit SHA-384 case (SigGen15_186-3.rsp). */
    @Test
    void rsaSha384Pkcs1AcceptsTheNistCavpSignature() throws Exception {
        PublicKey key = KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(new BigInteger(
                "a564d3d06be468a46958d56bb4884e2c4c28f538b7e15df35330505177789d3e1d792ad7aec7fc80a8cccf7ed4030471"
                    + "100401724bd4636a8a8244180cc655e256c00e778efe8bea55ab52d3a557075e35039d687cc0755b939a44a73033a0a6"
                    + "f09d2d6ae7e6593380718be00814d20567b1d7d48b633735e423017ff0a7b406d822f45fbb4d234028ca78abb702b18f"
                    + "cce13d2f69148ef584e9aaf283caab38f6946d342d600c6e77b7370a05ff302e5483b0faad3103d0b3e8c9c8e9eca1d4"
                    + "a871bdbd09585eb00dc3a488271cf6a3b767e68ea9bd2c83e8c89fd047f17915cf6a4c05bb9222b7e4470df5f3f1a283"
                    + "24c1aafcbb2236d2293041d128b0e15f", 16), BigInteger.valueOf(0x1001)));
        byte[] message = hex("7ff1fbab615bc95c3a4acc20c855d1df643d2503d973042476da54e562cd941930640f2bb3f355bc14d4eb8d216742a0"
                    + "e856e69a851ef86c38cbde32bb02395bd245170b23736bbd488eba2d23c1167571a25076a2b46a79e9304b168f05b656"
                    + "8c1d7d1458e2f2a9ff019fc8746d37a627a8cc5ed93e4195af92035986dcf44f");
        byte[] signature = hex("18f57a57bdaa5cde7b1ccc571ae27ec701d800b7fe2fa856b4702343cc728baee8096585cae6b684e177abdf20cffc0a"
                    + "2e2d4d52d103d06aa2f43790a63e1fc0c94a1d72aaeef28934d8234be6ac69d503656967ece11e9dc5ad4c7fc6518827"
                    + "4ff07660a21ba498556c1d0efc3e381dac279a90bc80c042f868fbcc109e566892495a9217bda692db965970a5128369"
                    + "e3727f135397e1d829cbb6b4d5c29d6c2dff1b7f42fa26fa2c1d130f9e29a8e3eca0575d6e9b1f0d558995d170e52f9d"
                    + "b3aea4f8fbfb1fdc679e729ea19de8c783179751c912ca81b45fa5d0bbe34a50c9ac2872efe2eeee9b1cfead25d918a4"
                    + "a2a5a4438c9aa59a87a5678920c580a4");
        assertTrue(SignatureOperations.verify(message, signature, key, "RSA-SHA384-PKCS1"));
        assertFalse(SignatureOperations.verify(message, signature, key, "RSA-SHA256-PKCS1"));
        message[0] ^= 1;
        assertFalse(SignatureOperations.verify(message, signature, key, "RSA-SHA384-PKCS1"));
    }

    /** PKCS#1 v1.5 is deterministic, so the JDK provider has to give the same bytes. */
    @Test
    void rsaSha384Pkcs1SignsLikeTheJdk() throws Exception {
        KeyPair pair = AsymmetricKeyOperations.generateRSAKeyPair(2048);
        Signature jdk = Signature.getInstance("SHA384withRSA", "SunRsaSign");
        jdk.initSign(KeyFactory.getInstance("RSA", "SunRsaSign")
                .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(pair.getPrivate().getEncoded())));
        jdk.update(MESSAGE);
        assertArrayEquals(jdk.sign(), SignatureOperations.sign(MESSAGE, pair.getPrivate(), "RSA-SHA384-PKCS1"));
    }

    /** Project Wycheproof, ecdsa_secp256k1_sha256_test, tcId 2. */
    @Test
    void ecdsaVerifiesTheWycheproofSecp256k1Signature() throws Exception {
        PublicKey key = AsymmetricKeyOperations.importPublicKeyPEMAuto("""
                -----BEGIN PUBLIC KEY-----
                MFYwEAYHKoZIzj0CAQYFK4EEAAoDQgAEeCyO0X47Kng7VGTzOwllKnHGeOBexR6E
                4rz8Zjo96WOvmstCgLjH98QvTvmrpiRewewXEv04oPqWQY2M1qphUg==
                -----END PUBLIC KEY-----
                """);
        byte[] signature = hex("30450220109cd8ae0374358984a8249c0a843628f2835ffad1df1a9a69aa2fe72355545c"
                + "022100ac6f00daf53bd8b1e34da329359b6e08019c5b037fed79ee383ae39f85a159c6");
        assertTrue(SignatureOperations.verify(hex("4d7367"), signature, key, "ECDSA-SHA256"));
        assertFalse(SignatureOperations.verify(hex("4d7368"), signature, key, "ECDSA-SHA256"));
    }

    @Test
    void aGeneratedSecp256k1KeySignsAfterAPemRoundTrip() throws Exception {
        assertTrue(AsymmetricKeyOperations.ECDSA_FP_NAMED_CURVES.contains("secp256k1"));
        KeyPair pair = AsymmetricKeyOperations.generateECDSAFpKeyPair("secp256k1");
        // SEC 2: p = 2^256 - 2^32 - 977, a = 0, b = 7.
        BigInteger p = BigInteger.TWO.pow(256).subtract(BigInteger.TWO.pow(32)).subtract(BigInteger.valueOf(977));
        var curve = ((ECPublicKey) pair.getPublic()).getParams().getCurve();
        assertEquals(p, ((java.security.spec.ECFieldFp) curve.getField()).getP());
        assertEquals(BigInteger.ZERO, curve.getA());
        assertEquals(BigInteger.valueOf(7), curve.getB());

        PrivateKey privateKey = AsymmetricKeyOperations.importPrivateKeyPEMAuto(
                AsymmetricKeyOperations.exportPrivateKeyPEM(pair.getPrivate()));
        PublicKey publicKey = AsymmetricKeyOperations.importPublicKeyPEMAuto(
                AsymmetricKeyOperations.exportPublicKeyPEM(pair.getPublic()));
        byte[] signature = SignatureOperations.sign(MESSAGE, privateKey, "ECDSA-SHA256");
        assertTrue(SignatureOperations.verify(MESSAGE, signature, publicKey, "ECDSA-SHA256"));
    }

    private static byte[] hex(String value) { return HexFormat.of().parseHex(value); }
}
