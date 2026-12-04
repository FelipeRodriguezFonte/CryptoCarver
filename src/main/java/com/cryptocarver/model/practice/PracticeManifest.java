package com.cryptocarver.model.practice;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * A practice: tutorial, existing operation, synthetic fixture, expected result and criteria.
 * The {@link #version()} is the version of the rubric and test set; evidence keeps the version
 * it was made with.
 */
public final class PracticeManifest {
    public static final String FORMAT = "cryptocarver-practice";
    public static final int FORMAT_VERSION = 1;

    private String format;
    private int formatVersion;
    private String id;
    private int version;
    private LocalizedText title;
    private LocalizedText instructions;
    private String tutorial;
    private String operation;
    private String fixture;
    private String fixtureSha256;
    private List<Criterion> criteria;

    private PracticeManifest() {
        // Gson constructor.
    }

    public static PracticeManifest parse(String json) throws InvalidPracticeException {
        PracticeManifest manifest;
        try { manifest = new Gson().fromJson(json, PracticeManifest.class); }
        catch (JsonSyntaxException malformed) { throw new InvalidPracticeException("not valid JSON: " + malformed.getMessage(), malformed); }
        if (manifest == null) throw new InvalidPracticeException("empty manifest");
        manifest.validate();
        return manifest;
    }

    /** SHA-256 of the UTF-8 bytes, lowercase hex: what {@code fixtureSha256} holds. */
    public static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is not available", error);
        }
    }

    private void validate() throws InvalidPracticeException {
        if (!FORMAT.equals(format)) throw new InvalidPracticeException("unexpected format: " + format);
        if (formatVersion != FORMAT_VERSION) throw new InvalidPracticeException("unsupported formatVersion: " + formatVersion);
        if (id == null || !id.matches("[a-z0-9]+(-[a-z0-9]+)*")) throw new InvalidPracticeException("id must be a slug: " + id);
        if (version < 1) throw new InvalidPracticeException("version must be 1 or more");
        if (title == null || !title.complete()) throw new InvalidPracticeException("title needs es and en");
        if (instructions == null || !instructions.complete()) throw new InvalidPracticeException("instructions need es and en");
        if (operation == null || operation.isBlank()) throw new InvalidPracticeException("operation is required");
        if (fixture == null || fixture.isBlank()) throw new InvalidPracticeException("fixture is required");
        if (fixtureSha256 == null || !fixtureSha256.equalsIgnoreCase(sha256(fixture))) {
            throw new InvalidPracticeException("fixtureSha256 does not match the fixture");
        }
        if (criteria == null || criteria.isEmpty()) throw new InvalidPracticeException("at least one criterion is required");
        Set<String> seen = new HashSet<>();
        for (Criterion criterion : criteria) {
            if (criterion == null) throw new InvalidPracticeException("empty criterion");
            String problem = criterion.problem();
            if (problem != null) throw new InvalidPracticeException(problem);
            if (!seen.add(criterion.id())) throw new InvalidPracticeException("duplicate criterion id: " + criterion.id());
        }
    }

    public String id() { return id; }
    public int version() { return version; }
    public LocalizedText title() { return title; }
    public LocalizedText instructions() { return instructions; }
    /** Path under tutoriales/, informative only; may be empty. */
    public String tutorial() { return tutorial == null ? "" : tutorial; }
    public String operation() { return operation; }
    public String fixture() { return fixture; }
    public String fixtureSha256() { return fixtureSha256; }
    public List<Criterion> criteria() { return List.copyOf(criteria); }
    /** The exercise code a student's session carries for this practice: {@code id@version}. */
    public String exerciseCode() { return new PracticeRef(id, version).code(); }
}
