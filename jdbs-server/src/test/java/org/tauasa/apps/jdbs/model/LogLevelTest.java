package org.tauasa.apps.jdbs.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogLevelTest {

    @Test
    void parsesAnyCaseAndSurroundingSpace() {
        assertEquals(LogLevel.WARN, LogLevel.parse(" warn ", LogLevel.DEBUG));
        assertEquals(LogLevel.ERROR, LogLevel.parse("Error", LogLevel.DEBUG));
    }

    @Test
    void fallsBackToTheDefaultForAnythingElse() {
        assertEquals(LogLevel.INFO, LogLevel.parse(null, LogLevel.INFO));
        assertEquals(LogLevel.INFO, LogLevel.parse("  ", LogLevel.INFO));
        assertEquals(LogLevel.TRACE, LogLevel.parse("FATAL", LogLevel.TRACE));
    }

    @Test
    void isAtLeastComparesSeverity() {
        assertTrue(LogLevel.ERROR.isAtLeast(LogLevel.WARN));
        assertTrue(LogLevel.WARN.isAtLeast(LogLevel.WARN));
        assertFalse(LogLevel.DEBUG.isAtLeast(LogLevel.INFO));
    }

    @Test
    void ordinalsRunFromTraceToErrorAndBack() {
        int i = 0;
        for (LogLevel level : LogLevel.values()) {
            assertEquals(i, level.getOrdinalValue());
            assertEquals(level, LogLevel.fromOrdinal(i));
            i++;
        }
        assertEquals(LogLevel.DEBUG, LogLevel.fromOrdinal(99));
    }
}
