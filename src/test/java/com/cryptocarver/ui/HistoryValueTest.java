package com.cryptocarver.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A row of the history shows how a long value begins; "Open" has it whole. */
class HistoryValueTest {
    @Test
    void aShortValueIsShownWhole() {
        assertNull(HistoryController.opening(null));
        assertEquals("0C14", HistoryController.opening("0C14"));
        assertEquals("a\n\nb", HistoryController.opening("a\n\nb"));
    }

    @Test
    void aReportShowsItsFirstLinesWithoutTheRulesBetweenThem() {
        assertEquals("TITLE\none: 1\ntwo: 2\nthree: 3\n…", HistoryController.opening("TITLE\n═════\n\none: 1\ntwo: 2\nthree: 3\nfour: 4"));
        assertEquals("TITLE\none: 1", HistoryController.opening("TITLE\n═════\n\none: 1\n-----"));
    }
}
