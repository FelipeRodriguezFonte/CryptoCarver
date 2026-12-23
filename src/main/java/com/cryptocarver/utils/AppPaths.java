package com.cryptocarver.utils;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Where the application keeps its own files. A build started with
 * {@code -Dcryptocarver.profile=name} uses {@code ~/.cryptocarver-name}, so a trial version
 * never reads or writes the keys, history and settings of the installed one.
 */
public final class AppPaths {
    /** System property with the name of the profile; absent in the normal application. */
    public static final String PROFILE_PROPERTY = "cryptocarver.profile";

    private static final String DIRECTORY = ".cryptocarver";

    private AppPaths() { }

    /** The directory of the current profile. It is not created here. */
    public static Path dataDirectory() {
        String profile = profile();
        return home().resolve(profile.isEmpty() ? DIRECTORY : DIRECTORY + "-" + profile);
    }

    /** The profile name, or an empty string for the normal application. */
    public static String profile() {
        String profile = System.getProperty(PROFILE_PROPERTY, "").trim();
        if (!profile.isEmpty() && !profile.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new IllegalArgumentException(
                    PROFILE_PROPERTY + " accepts only letters, digits, hyphens and underscores");
        }
        return profile;
    }

    public static Path home() {
        String home = System.getProperty("user.home");
        return Paths.get(home == null || home.isBlank() ? System.getProperty("java.io.tmpdir") : home);
    }
}
