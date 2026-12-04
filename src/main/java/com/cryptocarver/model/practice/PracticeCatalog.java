package com.cryptocarver.model.practice;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The practices shipped with the application: {@code practices/index.json} lists the manifest
 * files, so no classpath scanning is needed. An invalid manifest is reported, never thrown.
 */
public final class PracticeCatalog {
    public static final String INDEX = "practices/index.json";
    private static PracticeCatalog bundled;

    public record Problem(String file, String reason) { }

    private final List<PracticeManifest> practices = new ArrayList<>();
    private final List<Problem> problems = new ArrayList<>();

    /** @param resources reads a resource path as UTF-8 text, or returns null when absent */
    public PracticeCatalog(Function<String, String> resources) {
        String index = resources.apply(INDEX);
        if (index == null) { problems.add(new Problem(INDEX, "index not found")); return; }
        String[] files;
        try { files = new Gson().fromJson(index, String[].class); }
        catch (RuntimeException malformed) { problems.add(new Problem(INDEX, "malformed index")); return; }
        if (files == null) return;
        for (String file : files) {
            String json = resources.apply("practices/" + file);
            if (json == null) { problems.add(new Problem(file, "file not found")); continue; }
            try {
                PracticeManifest manifest = PracticeManifest.parse(json);
                if (find(manifest.id()).isPresent()) problems.add(new Problem(file, "duplicate id " + manifest.id()));
                else practices.add(manifest);
            } catch (InvalidPracticeException invalid) {
                problems.add(new Problem(file, invalid.getMessage()));
            }
        }
    }

    public static synchronized PracticeCatalog bundled() {
        if (bundled == null) bundled = new PracticeCatalog(PracticeCatalog::readResource);
        return bundled;
    }

    private static String readResource(String path) {
        try (InputStream stream = PracticeCatalog.class.getClassLoader().getResourceAsStream(path)) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            return null;
        }
    }

    public List<PracticeManifest> practices() { return List.copyOf(practices); }
    public List<Problem> problems() { return List.copyOf(problems); }

    public Optional<PracticeManifest> find(String id) {
        return practices.stream().filter(practice -> practice.id().equals(id)).findFirst();
    }

    /** The practice an exercise code points at, whatever version the code carries. */
    public Optional<PracticeManifest> forExercise(String exerciseCode) {
        return PracticeRef.parse(exerciseCode).flatMap(ref -> find(ref.id()));
    }
}
