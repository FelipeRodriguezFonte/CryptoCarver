package com.cryptocarver.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;
import org.junit.jupiter.api.Test;

class BuildInfoTest {
    @Test
    void commitIsUnknownWhenMissingBlankOrUnfiltered() {
        Properties p = new Properties();
        assertEquals("unknown", BuildInfo.commit(p));
        p.setProperty("commit", "${git.commit.id.abbrev}");
        assertEquals("unknown", BuildInfo.commit(p));
        p.setProperty("commit", " ");
        assertEquals("unknown", BuildInfo.commit(p));
    }

    @Test
    void lineMarksDirtyBuildsAndCarriesVersionAndCommit() {
        Properties p = new Properties();
        p.setProperty("version", "9.9.9");
        p.setProperty("commit", "abc12345");
        p.setProperty("channel", "stable");
        p.setProperty("dirty", "true");
        String line = BuildInfo.technicalVersionLine(p);
        assertTrue(line.startsWith("CryptoCarver 9.9.9 (abc12345-dirty)"), line);
        assertTrue(line.contains("channel=stable"));
        p.setProperty("dirty", "false");
        assertTrue(BuildInfo.technicalVersionLine(p).contains("(abc12345)"));
    }

    @Test
    void lineHasNoPersonalOrPathData() {
        String line = BuildInfo.technicalVersionLine();
        assertFalse(line.contains(System.getProperty("user.home")));
        assertFalse(line.contains(System.getProperty("user.name")));
        assertFalse(line.contains(System.getProperty("user.dir")));
        assertTrue(line.contains(BuildInfo.version()));
        assertTrue(line.contains(BuildInfo.commit()));
        assertFalse(line.contains("\n"));
    }
}
