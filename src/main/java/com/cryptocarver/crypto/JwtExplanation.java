package com.cryptocarver.crypto;

import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.JWTClaimsSet;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Explains a JWT validation layer by layer. Pure model: it is derived from the {@link JwtValidator.Options} and
 * {@link JwtValidator.Result} and never holds the token, the key or any secret. Text is identified by codes
 * ({@code module.jose.explain.<code>}) so it can be resolved in any language.
 */
public final class JwtExplanation {

    public enum Status { PASS, FAIL, WARN, NOT_CHECKED }

    /** Layer identifiers, in the order they are shown. */
    public static final List<String> LAYER_IDS = List.of("structure", "signature", "issuer", "audience",
            "validity", "profile", "binding");

    /** A localisable sentence: {@code code} maps to {@code module.jose.explain.<code>}. */
    public record Note(String code, List<String> args) {
        public Note {
            args = args == null ? List.of() : List.copyOf(args);
        }
    }

    public record Layer(String id, Status status, List<Note> notes) {
        public Layer {
            notes = List.copyOf(notes);
        }
        /** Public grading label, for instance {@code Audience}. */
        public String label() {
            return Character.toUpperCase(id.charAt(0)) + id.substring(1);
        }
    }

    /** Resolves a message key with arguments (for instance through the application I18nService). */
    @FunctionalInterface
    public interface Resolver {
        String text(String key, Object... args);
    }

    private final List<Layer> layers;
    private final boolean accepted;
    private final List<String> decisive;
    private final List<Note> verdictNotes;

    private JwtExplanation(List<Layer> layers, boolean accepted, List<String> decisive, List<Note> verdictNotes) {
        this.layers = List.copyOf(layers);
        this.accepted = accepted;
        this.decisive = List.copyOf(decisive);
        this.verdictNotes = List.copyOf(verdictNotes);
    }

    public List<Layer> layers() { return layers; }
    public boolean accepted() { return accepted; }
    /** Ids of the layers that FAIL, in order; empty when the token is accepted. */
    public List<String> decisiveLayers() { return decisive; }
    public List<Note> verdictNotes() { return verdictNotes; }

    public Layer layer(String id) {
        return layers.stream().filter(layer -> layer.id().equals(id)).findFirst().orElseThrow();
    }

    public Status status(String id) { return layer(id).status(); }

    /** Validates without throwing on key problems and explains the outcome. Offline: the key is a local string. */
    public static JwtExplanation evaluate(String token, String key, JwtValidator.Options options, Instant now)
            throws Exception {
        return of(options, JwtValidator.validateTolerant(token, key, options, now), key, now);
    }

    public static JwtExplanation of(JwtValidator.Options options, JwtValidator.Result result, String key, Instant now) {
        Map<String, Object> header = parseObject(result.header());
        JWTClaimsSet claims = parseClaims(result.payload());
        String alg = header.get("alg") instanceof String text ? text : "?";
        boolean none = "none".equalsIgnoreCase(alg);
        JwtValidator.Advanced advanced = options.advanced();

        List<Layer> layers = new ArrayList<>();
        layers.add(structure(result, alg, none, advanced));
        layers.add(signature(options, result, header, alg, none, key));
        layers.add(issuer(options, result, claims));
        layers.add(audience(options, result, claims));
        layers.add(validity(options, result, claims, now));
        layers.add(profile(options, result, header));
        layers.add(binding(options, result));

        List<String> decisive = new ArrayList<>();
        for (Layer layer : layers) if (layer.status() == Status.FAIL) decisive.add(layer.id());
        boolean accepted = decisive.isEmpty();
        List<Note> verdict = new ArrayList<>();
        if (accepted) {
            verdict.add(new Note("verdict.accepted", List.of()));
        } else {
            verdict.add(new Note("verdict.rejected", List.of(String.join(", ", decisive.stream()
                    .map(id -> Character.toUpperCase(id.charAt(0)) + id.substring(1)).toList()))));
            if (result.signatureValid() && decisive.contains("audience")) {
                verdict.add(new Note("verdict.signedButWrongAudience", List.of()));
            }
        }
        return new JwtExplanation(layers, accepted, decisive, verdict);
    }

    /** Public, grading-friendly details such as {@code Layer Signature=PASS} (the plain Signature detail already reports VALID or INVALID); never contains token or key data. */
    public Map<String, String> publicDetails() {
        Map<String, String> details = new java.util.LinkedHashMap<>();
        for (Layer layer : layers) details.put("Layer " + layer.label(), layer.status().name());
        details.put("Verdict", accepted ? "ACCEPTED" : "REJECTED");
        return details;
    }

    public String verdictLine(Resolver resolver) {
        List<String> parts = new ArrayList<>();
        for (Note note : verdictNotes) parts.add(resolve(resolver, note));
        return String.join(" ", parts);
    }

    public String layerTitle(Layer layer, Resolver resolver) {
        return resolver.text("module.jose.explain.layer." + layer.id());
    }

    public String layerText(Layer layer, Resolver resolver) {
        List<String> parts = new ArrayList<>();
        for (Note note : layer.notes()) parts.add(resolve(resolver, note));
        return String.join(" ", parts);
    }

    /** Multi-line plain text: one line per layer followed by the verdict. */
    public String render(Resolver resolver) {
        StringBuilder text = new StringBuilder();
        for (Layer layer : layers) {
            text.append(layerTitle(layer, resolver)).append(" [")
                    .append(resolver.text("module.jose.explain.status." + layer.status().name())).append("]: ")
                    .append(layerText(layer, resolver)).append('\n');
        }
        text.append(verdictTitle(resolver));
        return text.toString();
    }

    /** Verdict headline, for instance {@code Verdict: REJECTED. Rejected by: Audience. ...}. */
    public String verdictTitle(Resolver resolver) {
        return resolver.text("module.jose.explain.verdict.title") + ": "
                + resolver.text("module.jose.explain.outcome." + (accepted ? "ACCEPTED" : "REJECTED")) + ". " + verdictLine(resolver);
    }

    private static String resolve(Resolver resolver, Note note) {
        return resolver.text("module.jose.explain." + note.code(), note.args().toArray());
    }

    // ---- layers -----------------------------------------------------------------------------------------

    private static Layer structure(JwtValidator.Result result, String alg, boolean none, JwtValidator.Advanced advanced) {
        List<Note> notes = new ArrayList<>();
        Status status = Status.PASS;
        notes.add(note("structure.parsed", alg));
        if (hasFinding(result, "algorithmNotAllowed")) {
            status = Status.FAIL;
            notes.add(note("structure.notAllowed", alg, advanced.allowedAlgorithms() == null ? "" : advanced.allowedAlgorithms().trim()));
        } else if (present(advanced.allowedAlgorithms())) {
            notes.add(note("structure.allowed", alg, advanced.allowedAlgorithms().trim()));
        } else {
            notes.add(note("structure.noAllowlist"));
        }
        if (none) notes.add(note("structure.none"));
        if (hasWarning(result, "algorithmConfusion")) {
            status = Status.FAIL;
            notes.add(note("structure.confusion", alg));
        }
        for (JwtValidator.Finding finding : result.findings()) {
            if (finding.code().equals("unsupportedCrit")) {
                status = Status.FAIL;
                notes.add(note("structure.critUnsupported", finding.argument()));
            }
        }
        for (JwtValidator.Warning warning : result.warnings()) {
            if (warning.code().equals("ignoredCrit")) {
                if (status == Status.PASS) status = Status.WARN;
                notes.add(note("structure.critIgnored", warning.argument()));
            }
        }
        return new Layer("structure", status, notes);
    }

    private static Layer signature(JwtValidator.Options options, JwtValidator.Result result,
            Map<String, Object> header, String alg, boolean none, String key) {
        List<Note> notes = new ArrayList<>();
        Status status;
        if (none) {
            if (result.signatureValid()) {
                status = Status.WARN;
                notes.add(note("signature.noneAccepted"));
            } else {
                status = Status.FAIL;
                notes.add(note("signature.noneRejected"));
            }
            return new Layer("signature", status, notes);
        }
        if (hasFinding(result, "algorithmNotAllowed") || hasWarning(result, "algorithmConfusion")) {
            notes.add(note("signature.notVerified"));
            if (hasWarning(result, "algorithmConfusion")) notes.add(note("signature.confusion", alg));
            return new Layer("signature", Status.FAIL, notes);
        }
        String kid = header.get("kid") instanceof String text ? text : null;
        String kind = keyKind(options, alg, key, kid);
        if (result.keyProblem() != null) {
            if (kind.equals("jwksKid") && kid != null && !jwksContainsKid(key, kid)) {
                notes.add(note("signature.kidMissing", kid));
            } else {
                notes.add(note("signature.keyProblem", kind));
            }
            return new Layer("signature", Status.FAIL, notes);
        }
        if (result.signatureValid()) {
            status = Status.PASS;
            notes.add(note("signature.valid"));
        } else {
            status = Status.FAIL;
            notes.add(note("signature.invalid"));
        }
        switch (kind) {
            case "jwksKid" -> notes.add(note("signature.key.jwksKid", kid == null ? "" : kid));
            case "jwksNoKid" -> notes.add(note("signature.key.jwksNoKid"));
            case "headerKey" -> notes.add(note("signature.key.header"));
            case "sharedSecret" -> notes.add(note("signature.key.secret"));
            case "singleJwk" -> notes.add(note("signature.key.jwk"));
            default -> notes.add(note("signature.key.public"));
        }
        if (status == Status.PASS) notes.add(note("signature.saysNothingAboutAudience"));
        return new Layer("signature", status, notes);
    }

    private static Layer issuer(JwtValidator.Options options, JwtValidator.Result result, JWTClaimsSet claims) {
        List<Note> notes = new ArrayList<>();
        String actual = claims.getIssuer();
        boolean missing = hasMissing(result, "iss");
        Status status;
        if (hasFinding(result, "issuer")) {
            status = Status.FAIL;
            notes.add(note("issuer.mismatch", options.expectedIssuer().trim(), actual == null ? "-" : actual));
        } else if (present(options.expectedIssuer())) {
            status = Status.PASS;
            notes.add(note("issuer.match", actual));
        } else {
            status = Status.NOT_CHECKED;
            notes.add(note("issuer.notConfigured", actual == null ? "-" : actual));
        }
        if (missing) {
            status = Status.FAIL;
            notes.add(note("issuer.missing"));
        }
        return new Layer("issuer", status, notes);
    }

    private static Layer audience(JwtValidator.Options options, JwtValidator.Result result, JWTClaimsSet claims) {
        List<Note> notes = new ArrayList<>();
        List<String> actual = claims.getAudience() == null ? List.of() : claims.getAudience();
        String shown = actual.isEmpty() ? "-" : String.join(", ", actual);
        Status status;
        if (hasFinding(result, "audience")) {
            status = Status.FAIL;
            notes.add(note("audience.mismatch", options.expectedAudience().trim(), shown));
            if (result.signatureValid()) notes.add(note("audience.signedButWrong"));
        } else if (present(options.expectedAudience())) {
            status = Status.PASS;
            notes.add(note("audience.match", options.expectedAudience().trim(), shown));
        } else {
            status = Status.NOT_CHECKED;
            notes.add(note("audience.notConfigured", shown));
        }
        if (hasMissing(result, "aud")) {
            status = Status.FAIL;
            notes.add(note("audience.missing"));
        }
        return new Layer("audience", status, notes);
    }

    private static Layer validity(JwtValidator.Options options, JwtValidator.Result result, JWTClaimsSet claims,
            Instant now) {
        JwtValidator.Advanced advanced = options.advanced();
        boolean enabled = options.checkTimes() || options.oidcStrict() || advanced.rfc9068AccessToken();
        List<Note> notes = new ArrayList<>();
        if (!enabled) {
            notes.add(note("validity.notChecked"));
            return new Layer("validity", Status.NOT_CHECKED, notes);
        }
        long skew = options.clockSkewSeconds();
        Instant exp = instant(claims.getExpirationTime());
        Instant nbf = instant(claims.getNotBeforeTime());
        Instant iat = instant(claims.getIssueTime());
        notes.add(note("validity.now", now.toString(), Long.toString(skew)));
        Status status = Status.PASS;
        if (hasFinding(result, "expired")) {
            status = Status.FAIL;
            notes.add(note("validity.expired", exp.toString()));
        } else if (exp != null) {
            if (now.isAfter(exp)) {
                status = Status.WARN;
                notes.add(note("validity.expInSkew", exp.toString()));
            } else {
                notes.add(note("validity.expOk", exp.toString()));
            }
        }
        if (hasFinding(result, "notYetValid")) {
            status = Status.FAIL;
            notes.add(note("validity.notYetValid", nbf.toString()));
        } else if (nbf != null) {
            notes.add(note("validity.nbfOk", nbf.toString()));
        }
        if (hasFinding(result, "issuedInFuture")) {
            status = Status.FAIL;
            notes.add(note("validity.issuedInFuture", iat.toString()));
        } else if (iat != null) {
            notes.add(note("validity.iatOk", iat.toString()));
        }
        for (String name : List.of("exp", "iat")) {
            if (hasMissing(result, name)) {
                status = Status.FAIL;
                notes.add(note("validity.missing", name));
            }
        }
        if (exp == null && !hasMissing(result, "exp")) notes.add(note("validity.noExp"));
        return new Layer("validity", status, notes);
    }

    private static Layer profile(JwtValidator.Options options, JwtValidator.Result result, Map<String, Object> header) {
        JwtValidator.Advanced advanced = options.advanced();
        List<Note> notes = new ArrayList<>();
        boolean configured = options.oidcStrict() || advanced.rfc9068AccessToken()
                || present(advanced.expectedType()) || present(advanced.expectedContentType());
        if (!configured) {
            notes.add(note("profile.notConfigured"));
            return new Layer("profile", Status.NOT_CHECKED, notes);
        }
        Status status = Status.PASS;
        String typ = header.get("typ") instanceof String text ? text : "-";
        String cty = header.get("cty") instanceof String text ? text : "-";
        if (present(advanced.expectedType()) || advanced.rfc9068AccessToken()) {
            if (hasFinding(result, "type")) {
                status = Status.FAIL;
                notes.add(note("profile.typeMismatch", typ));
            } else {
                notes.add(note("profile.typeOk", typ));
            }
        }
        if (present(advanced.expectedContentType())) {
            if (hasFinding(result, "contentType")) {
                status = Status.FAIL;
                notes.add(note("profile.contentTypeMismatch", cty));
            } else {
                notes.add(note("profile.contentTypeOk", cty));
            }
        }
        List<String> missing = new ArrayList<>();
        for (JwtValidator.Finding finding : result.findings()) {
            if (finding.code().equals("missing") && !List.of("exp", "iat", "iss", "aud", "at_hash", "c_hash")
                    .contains(finding.argument())) {
                missing.add(finding.argument());
            }
        }
        if (!missing.isEmpty()) {
            status = Status.FAIL;
            notes.add(note("profile.missing", String.join(", ", missing)));
        }
        if (options.oidcStrict()) notes.add(note("profile.oidc"));
        if (advanced.rfc9068AccessToken()) notes.add(note("profile.rfc9068"));
        return new Layer("profile", status, notes);
    }

    private static Layer binding(JwtValidator.Options options, JwtValidator.Result result) {
        JwtValidator.Advanced advanced = options.advanced();
        List<Note> notes = new ArrayList<>();
        Status status = Status.PASS;
        boolean any = false;
        any |= bind(result, notes, "nonce", present(advanced.expectedNonce()));
        any |= bind(result, notes, "at_hash", present(advanced.accessToken()));
        any |= bind(result, notes, "c_hash", present(advanced.authorizationCode()));
        any |= bind(result, notes, "jkt", present(advanced.expectedJkt()));
        any |= bind(result, notes, "x5tS256", present(advanced.expectedX5tS256()));
        if (!any) {
            notes.add(note("binding.notConfigured"));
            return new Layer("binding", Status.NOT_CHECKED, notes);
        }
        for (Note item : notes) if (item.code().equals("binding.fail")) status = Status.FAIL;
        return new Layer("binding", status, notes);
    }

    private static boolean bind(JwtValidator.Result result, List<Note> notes, String name, boolean configured) {
        if (!configured) return false;
        boolean failed = hasFinding(result, name)
                || (hasMissing(result, name));
        notes.add(note(failed ? "binding.fail" : "binding.ok", name));
        return true;
    }

    // ---- helpers ----------------------------------------------------------------------------------------

    private static String keyKind(JwtValidator.Options options, String alg, String key, String kid) {
        String trimmed = key == null ? "" : key.trim();
        if (trimmed.isEmpty()) return options.trustHeaderKey() ? "headerKey" : "public";
        if (trimmed.startsWith("{") && trimmed.contains("\"keys\"")) return kid != null ? "jwksKid" : "jwksNoKid";
        if (trimmed.startsWith("{")) return "singleJwk";
        if (alg.startsWith("HS")) return "sharedSecret";
        return "public";
    }

    private static boolean jwksContainsKid(String key, String kid) {
        try {
            return com.nimbusds.jose.jwk.JWKSet.parse(key.trim()).getKeys().stream()
                    .anyMatch(jwk -> kid.equals(jwk.getKeyID()));
        } catch (Exception ignored) {
            return true;
        }
    }

    private static Map<String, Object> parseObject(String json) {
        try {
            return JSONObjectUtils.parse(json);
        } catch (Exception ignored) {
            return Map.of();
        }
    }

    private static JWTClaimsSet parseClaims(String json) {
        try {
            return JWTClaimsSet.parse(json);
        } catch (Exception ignored) {
            return new JWTClaimsSet.Builder().build();
        }
    }

    private static Instant instant(Date date) {
        return date == null ? null : date.toInstant();
    }

    private static Note note(String code, String... args) {
        return new Note(code, List.of(args));
    }

    private static boolean hasFinding(JwtValidator.Result result, String code) {
        return result.findings().stream().anyMatch(finding -> finding.code().equals(code));
    }

    private static boolean hasMissing(JwtValidator.Result result, String claim) {
        return result.findings().stream()
                .anyMatch(finding -> finding.code().equals("missing") && claim.equals(finding.argument()));
    }

    private static boolean hasWarning(JwtValidator.Result result, String code) {
        return result.warnings().stream().anyMatch(warning -> warning.code().equals(code));
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }
}
