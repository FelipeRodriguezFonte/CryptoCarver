package com.cryptocarver.model;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Build metadata filtered by Maven from the single project version. */
public final class BuildInfo {
    private static final String RESOURCE = "/cryptocarver-build.properties";
    private static final Properties PROPERTIES = load();

    private BuildInfo() { }

    public static String name() {
        return PROPERTIES.getProperty("name", "CryptoCarver");
    }

    public static String version() {
        return PROPERTIES.getProperty("version", "development");
    }

    public static String javaRelease() {
        return PROPERTIES.getProperty("java.release", "Not reported");
    }

    public static String channel() {
        return PROPERTIES.getProperty("channel", "laboratory");
    }

    /** Short commit the build came from, or {@code unknown} when no git metadata was available. */
    public static String commit() {
        return commit(PROPERTIES);
    }

    /** True only when the build was made from a working tree with uncommitted changes. */
    public static boolean dirty() {
        return dirty(PROPERTIES);
    }

    /** One copyable line identifying the running build; carries no paths, user names or settings. */
    public static String technicalVersionLine() {
        return technicalVersionLine(PROPERTIES);
    }

    static String commit(Properties properties) {
        String value = properties.getProperty("commit");
        return value == null || value.isBlank() || value.contains("${") ? "unknown" : value.trim();
    }

    static boolean dirty(Properties properties) {
        return "true".equalsIgnoreCase(properties.getProperty("dirty", "").trim());
    }

    static String technicalVersionLine(Properties properties) {
        String commit = commit(properties);
        return name() + " " + properties.getProperty("version", "development")
                + " (" + commit + (dirty(properties) && !"unknown".equals(commit) ? "-dirty" : "") + ")"
                + " \u00b7 channel=" + properties.getProperty("channel", "laboratory")
                + " \u00b7 " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " " + System.getProperty("os.arch")
                + " \u00b7 Java " + System.getProperty("java.version")
                + " \u00b7 JavaFX " + System.getProperty("javafx.runtime.version", "not reported");
    }

    private static Properties load() {
        Properties properties = new Properties();
        try (InputStream input = BuildInfo.class.getResourceAsStream(RESOURCE)) {
            if (input != null) {
                properties.load(input);
            }
        } catch (IOException ignored) {
            // A source-tree launch remains usable even if a resource is absent.
        }
        return properties;
    }
}
