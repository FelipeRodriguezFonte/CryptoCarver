package com.cryptocarver.model.process.handlers;

import com.cryptocarver.crypto.JoseKeyMaterial.SecretEncoding;
import com.cryptocarver.model.process.FlowValue;
import com.cryptocarver.model.process.ProcessDefinition;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * A key as the JOSE classes take it, which is written: PEM, JWK or a secret, or the bytes of a generated key in
 * Base64. Reading those bytes as text would lose the ones that are not text, and the key with them.
 */
record FlowKey(String text, SecretEncoding encoding) {

    /** The connected key, or the typed one. */
    static FlowKey of(ProcessDefinition.Node node, Map<String, FlowValue> inputs, String name) {
        FlowValue connected = inputs.get(name);
        return connected == null ? new FlowKey(node.configuration.get(name), SecretEncoding.UTF8) : of(connected);
    }

    static FlowKey of(FlowValue value) {
        if (value.charset() != null) return new FlowKey(value.render(), SecretEncoding.UTF8);
        try {
            return new FlowKey(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(value.bytes())).toString(), SecretEncoding.UTF8);
        } catch (CharacterCodingException notText) {
            return new FlowKey(Base64.getEncoder().encodeToString(value.bytes()), SecretEncoding.BASE64);
        }
    }

    /** A secret is written in its own way, so it is not shown by accident. */
    @Override public String toString() { return "FlowKey[" + encoding + "]"; }
}
