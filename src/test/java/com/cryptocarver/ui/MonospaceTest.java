package com.cryptocarver.ui;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MonospaceTest {
    @Test
    void theDataUsesTheBestInstalledTypeface() {
        assertEquals("Menlo", Monospace.family(Set.of("Courier New", "Menlo", "Consolas")));
        assertEquals("Consolas", Monospace.family(Set.of("Courier New", "Consolas")));
        assertEquals("Monospaced", Monospace.family(Set.of("Courier New")), "The one Java always has");
    }
}
