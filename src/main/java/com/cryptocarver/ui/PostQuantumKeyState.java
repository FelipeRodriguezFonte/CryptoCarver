package com.cryptocarver.ui;

import java.security.PrivateKey;
import java.security.PublicKey;

/** Shared in-memory key material for the post-quantum UI coordinators. */
final class PostQuantumKeyState {
    private PublicKey publicKey;
    private PrivateKey privateKey;
    private byte[] bobSecret;

    PublicKey publicKey() { return publicKey; }
    PrivateKey privateKey() { return privateKey; }
    byte[] bobSecret() { return bobSecret; }

    void setPublicKey(PublicKey key) { publicKey = key; }
    void setPrivateKey(PrivateKey key) { privateKey = key; }
    void setBobSecret(byte[] secret) { bobSecret = secret; }

    /** The three together: the secret is the one that was encapsulated with these keys. */
    record Held(PublicKey publicKey, PrivateKey privateKey, byte[] bobSecret) { }

    Held held() { return new Held(publicKey, privateKey, bobSecret); }

    void hold(Held held) {
        publicKey = held.publicKey();
        privateKey = held.privateKey();
        bobSecret = held.bobSecret();
    }
}
