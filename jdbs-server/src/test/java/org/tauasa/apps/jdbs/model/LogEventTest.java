package org.tauasa.apps.jdbs.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogEventTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void readsTheWireFormat() throws Exception {
        LogEvent e = mapper.readValue("{\"t\":5,\"l\":\"WARN\",\"n\":\"a.B\",\"th\":\"worker-1\",\"m\":\"careful\"}",
                LogEvent.class);
        assertEquals(5, e.getTimestamp());
        assertEquals("WARN", e.getLevel());
        assertEquals("a.B", e.getLoggerName());
        assertEquals("worker-1", e.getThread());
        assertEquals("careful", e.getMessage());
    }

    @Test
    void neverTakesTheAddressFromThePayload() throws Exception {
        LogEvent e = mapper.readValue("{\"t\":5,\"ip\":\"10.6.6.6\"}", LogEvent.class);
        assertNull(e.getClientIp());
        assertFalse(mapper.writeValueAsString(e).contains("10.6.6.6"));
    }

    @Test
    void hasImageNeedsNonEmptyImageData() {
        LogEvent e = new LogEvent(1, "INFO", "n", "t", "m");
        assertFalse(e.hasImage());
        e.setImageBase64("");
        assertFalse(e.hasImage());
        e.setImageBase64("AA==");
        assertTrue(e.hasImage());
    }

    @Test
    void toStringShowsTheFieldsThatMatter() {
        LogEvent e = new LogEvent(7, "INFO", "a.B", "main", "hello");
        e.setClientIp("127.0.0.1");
        assertEquals("[7] [INFO] [127.0.0.1] a.B – hello", e.toString());
    }
}
