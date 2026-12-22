package com.cryptocarver.utils;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AppPathsTest {
    private final String previous = System.getProperty(AppPaths.PROFILE_PROPERTY);

    @AfterEach
    void restoreProfile() {
        if (previous == null) System.clearProperty(AppPaths.PROFILE_PROPERTY);
        else System.setProperty(AppPaths.PROFILE_PROPERTY, previous);
    }

    @Test
    void theNormalApplicationKeepsItsDirectory() {
        System.clearProperty(AppPaths.PROFILE_PROPERTY);
        assertEquals(AppPaths.home().resolve(".cryptocarver"), AppPaths.dataDirectory());
    }

    @Test
    void aTrialProfileHasItsOwnDirectory() {
        System.setProperty(AppPaths.PROFILE_PROPERTY, "ux");
        assertEquals(AppPaths.home().resolve(".cryptocarver-ux"), AppPaths.dataDirectory());
    }

    @Test
    void aProfileCannotLeaveTheHomeDirectory() {
        System.setProperty(AppPaths.PROFILE_PROPERTY, "../other");
        assertThrows(IllegalArgumentException.class, AppPaths::dataDirectory);
    }
}
