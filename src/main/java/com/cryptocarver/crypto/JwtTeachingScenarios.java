package com.cryptocarver.crypto;

import com.cryptocarver.crypto.JoseKeyMaterial.SecretEncoding;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Set;

/**
 * Offline catalog of synthetic JWTs for the explainable validation mode. Tokens, keys and the JWKS are built locally
 * from a fixed, publicly known teaching key (never a real key) and the {@code now} instant supplied by the caller, so
 * the same instant always yields the same claims and signatures. There is no network access of any kind.
 */
public final class JwtTeachingScenarios {

    public static final String ISSUER = "https://issuer.example.test";
    public static final String CLIENT_AUDIENCE = "client-app.example.test";
    public static final String OTHER_AUDIENCE = "billing-api.example.test";
    public static final String KEY_ID = "teaching-key-1";
    public static final long SKEW_SECONDS = 60;

    /** Stable ids, also the suffixes of {@code module.jose.scenario.<id>} and {@code .<id>.desc}. */
    public static final List<String> IDS = List.of("validIdToken", "wrongAudience", "expired", "insideSkew",
            "wrongIssuer", "algNone", "algConfusion", "kidMissing");

    /** A token, the local key material and the policy that goes with it. */
    public record Scenario(String id, String token, String key, String expectedIssuer, String expectedAudience,
            long clockSkewSeconds, boolean checkTimes, boolean oidcStrict, boolean acceptNone,
            String allowedAlgorithms, SecretEncoding secretEncoding, boolean expectedAccepted) {
        public JwtValidator.Options options() {
            return new JwtValidator.Options(expectedIssuer, expectedAudience, clockSkewSeconds, checkTimes, oidcStrict,
                    secretEncoding, acceptNone, false,
                    new JwtValidator.Advanced(allowedAlgorithms, null, null, false, null, null, null, null, null,
                            Set.of(), false));
        }
    }

    // Synthetic RSA-2048 teaching key, published on purpose. It protects nothing.
    private static final String TEACHING_PKCS8 = ""
            + "MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQC/73MKQhoZ2QG4"
            + "LclFtI/mbETH1um6yXJFhaGqJeiEuMMl+baI7See9qu4I9hE4VVt0fC5l6Elizg+"
            + "UBRTAtAz59K4IdJcuhZEX3t1IVeQDfVkhBRUjXa1IhyEKwOvoyEjsWseZfffTyuL"
            + "LIJFeAtQwD+Pjtuv+o7J9b6khd/s7FV2fm62Q1agO9QfReFRcIxMY596I5ucMMXT"
            + "O4ltZhWHNr1elk/sG4JOPsJ907GfSGoZGOh1fSAv03iKqTTR1EdDzYgQ4K94/+jc"
            + "gH5+7ViQ9STpTm/fyeHQgtlTSfgEO9VF2nHqkMx/UrHGYyhxEI/+MOhaGyvCl9uD"
            + "b2UqhUdpAgMBAAECggEAAfwJYQ444QD8rd/nLnn7A+HVzb3IiaW04fjc85LEj7K/"
            + "SlqBNkcWkF97PksZI1JtIFsLlqkLoJJV+KQ1md0o7XX7O9FUDT/xqLhbDTldwUU9"
            + "m7dz9fJUOcf8D9dvq7wGt5bCwQTqePMicAUoCMUE8pZZLpV3CcMUhbQOh9eBjZgS"
            + "R/9Nku2t1DV+pbA5lSF9OOW24cjksHTJeTlq2jvoBaoJZRbtqUl5VIT4fughJVMT"
            + "ARItH/0YG0Vk3319WDfE5yYptxqtWRXOouIyQjajqR96aMHhLtgpTHVryL+pwM4C"
            + "9XdGz+8iUEXhGa1ddq17TdukIEFquIvrZHE+YBLFrQKBgQDlS1fxdcgosvtxtMfW"
            + "lCtE+p8/TFZiRB80e1XzaPLTC3BZ3eLN4h715/kH5mGuIat0zSqrKTAY1hs8/yPS"
            + "RbGHaYzcdJp2xBENHH4vzc01gsA5SMOzGYpzECifL5uXReimCSIDcrqmNXpNqUKe"
            + "yeJPkYop6TDUlrTwTbqFKQYONwKBgQDWSjVOl3x+4b5Lt+Wcbs5WAvMcJN8jzt4E"
            + "5DdeXbahp27wodZ9QTkxJUUFCXV1hEc0lKISouo7ixLPLOJBCM2pUfLozZdAACwg"
            + "fqzSCPE1PYI0tm+caiG6d2oEAwj5y0xAihrgzrkYo20trw2A8pqAqgSIoAngJDtf"
            + "EYLGkvGHXwKBgQC4RssQ1XXdr6qBAacxfrcfosPlHTa3lsP1a8Hx88BjeGf88WRb"
            + "zoTPYHU1siOCzLB9GH5YPKvY6gnOBccGMNiyWVPJwTR6iqyheuq3BJENll1iLGaL"
            + "Q9WPD8d1188VzithdSmO19/FwGjgjU1rTBjDldYSRMTntY8JKY7jgcrKFQKBgAVV"
            + "PXRiQr/poFHEFtvIyivL0P8PT9pVSKM4hsQ7ctMdFp64eF0PpXu6oLgaXyj4jMkb"
            + "Ndle4pNux54OUOcrb+rZ1kDC9ROrrW11mZl0jYQ0rqvfKnHrFkHMvP+yj6Of0pr8"
            + "lOSpYGPjlVEAvUZLQ1sWYByCVxyT6kJYbjfA6m/jAoGBAJGsQxhDH0aOh8941gkH"
            + "TtiS5u7/HODWAy1m8oRNIRNEMtr31HF1oLqfGZmQ30MjdnQvy2bhyDofi/kGRU3v"
            + "PVw/byf1ZtdFuBzN+/BIWd9FcALXoR7wv3lNF35AxnyqTzwox8IkTOog/SO/eZkY"
            + "32S1GYkjqs40gKu3IxM2ZHou";

    private JwtTeachingScenarios() {
    }

    public static List<Scenario> all(Instant now) {
        try {
            List<Scenario> list = new ArrayList<>();
            for (String id : IDS) list.add(scenario(id, now));
            return List.copyOf(list);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot build teaching scenarios: " + e.getClass().getSimpleName());
        }
    }

    public static Scenario scenario(String id, Instant now) throws Exception {
        RSAKey rsa = teachingKey();
        String jwks = new JWKSet(rsa.toPublicJWK()).toString();
        Instant exp = now.plusSeconds(300);
        String aud = CLIENT_AUDIENCE;
        String iss = ISSUER;
        String kid = KEY_ID;
        switch (id) {
            case "validIdToken" -> { }
            case "wrongAudience" -> aud = OTHER_AUDIENCE;
            case "expired" -> exp = now.minusSeconds(3600);
            case "insideSkew" -> exp = now.minusSeconds(30);
            case "wrongIssuer" -> iss = "https://other-issuer.example.test";
            case "kidMissing" -> kid = "rotated-key-9";
            case "algNone" -> {
                String compact = JoseNoneJws.compactJwt(claims(iss, aud, now, exp).toJSONObject());
                return new Scenario(id, compact, "", ISSUER, CLIENT_AUDIENCE, SKEW_SECONDS, true, true, false,
                        "RS256", SecretEncoding.UTF8, false);
            }
            case "algConfusion" -> {
                String publicPem = publicPem(rsa);
                SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(),
                        claims(iss, aud, now, exp));
                jwt.sign(new MACSigner(publicPem.getBytes(StandardCharsets.UTF_8)));
                return new Scenario(id, jwt.serialize(), publicPem, ISSUER, CLIENT_AUDIENCE, SKEW_SECONDS, true, true,
                        false, "", SecretEncoding.UTF8, false);
            }
            default -> throw new IllegalArgumentException("Unknown scenario: " + id);
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(kid)
                .type(JOSEObjectType.JWT).build(), claims(iss, aud, now, exp));
        jwt.sign(new RSASSASigner(rsa.toRSAPrivateKey()));
        boolean accepted = id.equals("validIdToken") || id.equals("insideSkew");
        // A wide skew keeps the inside-the-skew example valid for a while after it is loaded in the UI.
        long skew = id.equals("insideSkew") ? 600 : SKEW_SECONDS;
        return new Scenario(id, jwt.serialize(), jwks, ISSUER, CLIENT_AUDIENCE, skew, true, true, false,
                "RS256", SecretEncoding.UTF8, accepted);
    }

    private static JWTClaimsSet claims(String iss, String aud, Instant now, Instant exp) {
        return new JWTClaimsSet.Builder().issuer(iss).subject("user-1001.example.test").audience(aud)
                .issueTime(Date.from(now.minusSeconds(10))).notBeforeTime(Date.from(now.minusSeconds(10)))
                .expirationTime(Date.from(exp)).build();
    }

    private static RSAKey teachingKey() throws Exception {
        KeyFactory factory = KeyFactory.getInstance("RSA");
        RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) factory.generatePrivate(
                new PKCS8EncodedKeySpec(Base64.getDecoder().decode(TEACHING_PKCS8)));
        RSAPublicKey publicKey = (RSAPublicKey) factory.generatePublic(
                new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
        return new RSAKey.Builder(publicKey).privateKey(privateKey).keyID(KEY_ID).keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256).build();
    }

    private static String publicPem(RSAKey rsa) throws Exception {
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(rsa.toRSAPublicKey().getEncoded());
        return "-----BEGIN PUBLIC KEY-----\n" + body + "\n-----END PUBLIC KEY-----";
    }
}
