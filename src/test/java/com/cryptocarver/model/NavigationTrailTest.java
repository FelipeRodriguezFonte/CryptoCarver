package com.cryptocarver.model;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavigationTrailTest {
    private final NavigationTrail trail = new NavigationTrail();

    @Test
    void goesBackAndForwardAndStopsAtTheEnds() {
        assertEquals(Optional.empty(), trail.back());
        visit("A", "B", "C");
        assertFalse(trail.canGoForward());
        assertEquals(Optional.of("B"), trail.back());
        assertEquals(Optional.of("A"), trail.back());
        assertFalse(trail.canGoBack());
        assertEquals(Optional.empty(), trail.back());
        assertEquals(Optional.of("B"), trail.forward());
        assertTrue(trail.canGoForward());
    }

    @Test
    void openingThePageOfTheTrailKeepsWhatIsAhead() {
        visit("A", "B");
        trail.back();
        visit("A");
        assertEquals(Optional.of("B"), trail.forward());
    }

    @Test
    void openingAnotherPageForgetsWhatWasAhead() {
        visit("A", "B");
        trail.back();
        visit("C");
        assertFalse(trail.canGoForward());
        assertEquals(Optional.of("A"), trail.back());
    }

    @Test
    void remembersALimitedNumberOfPages() {
        for (int i = 0; i < 200; i++) visit("page " + i);
        int steps = 0;
        while (trail.back().isPresent()) steps++;
        assertEquals(49, steps);
    }

    private void visit(String... pages) {
        for (String page : pages) trail.visit(page);
    }
}
