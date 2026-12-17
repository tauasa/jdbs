package org.tauasa.apps.jdbs.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class JdbsClientEventTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void serialisesToTheWireFormatsShortNames() throws Exception {
        JdbsClientEvent e = JdbsClientEvent.of(1717091234567L, "INFO",
                "com.example.OrderService", "main", "Order 42 processed");

        assertEquals("{\"t\":1717091234567,\"l\":\"INFO\",\"n\":\"com.example.OrderService\","
                        + "\"th\":\"main\",\"m\":\"Order 42 processed\"}",
                mapper.writeValueAsString(e));
    }

    @Test
    void leavesOutAnEmptyImageAndTheLevelOrdinal() throws Exception {
        JdbsClientEvent e = JdbsClientEvent.of(1L, "DEBUG", "n", "t", "m");
        e.setImageBytes(new byte[0], "PNG");

        JsonNode json = mapper.readTree(mapper.writeValueAsString(e));
        assertFalse(json.has("img"));
        assertFalse(json.has("ifmt"));
        assertFalse(json.has("levelOrdinal"));
        assertNull(e.getImageBase64());
    }

    @Test
    void embedsAnImageAsBase64WithAnUpperCaseFormat() throws Exception {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G'};
        JdbsClientEvent e = JdbsClientEvent.of(1L, "INFO", "n", "t", "m");
        e.setImageBytes(png, "png");

        JsonNode json = mapper.readTree(mapper.writeValueAsString(e));
        assertEquals(Base64.getEncoder().encodeToString(png), json.get("img").asText());
        assertEquals("PNG", json.get("ifmt").asText());
    }

    @Test
    void anImageWithNoFormatIsTakenAsPng() {
        JdbsClientEvent e = JdbsClientEvent.of(1L, "INFO", "n", "t", "m");
        e.setImageBytes(new byte[]{1}, null);
        assertEquals("PNG", e.getImageFormat());
    }

    @Test
    void ordersLevelsFromTraceToError() {
        assertEquals(0, JdbsClientEvent.of(1L, "TRACE", "n", "t", "m").getLevelOrdinal());
        assertEquals(1, JdbsClientEvent.of(1L, "debug", "n", "t", "m").getLevelOrdinal());
        assertEquals(2, JdbsClientEvent.of(1L, "INFO", "n", "t", "m").getLevelOrdinal());
        assertEquals(3, JdbsClientEvent.of(1L, "WARN", "n", "t", "m").getLevelOrdinal());
        assertEquals(4, JdbsClientEvent.of(1L, "ERROR", "n", "t", "m").getLevelOrdinal());
    }

    @Test
    void anUnknownOrMissingLevelCountsAsDebug() {
        assertEquals(1, JdbsClientEvent.of(1L, "FATAL", "n", "t", "m").getLevelOrdinal());
        assertEquals(1, JdbsClientEvent.of(1L, null, "n", "t", "m").getLevelOrdinal());
    }
}
