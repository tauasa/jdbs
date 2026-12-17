package org.tauasa.apps.jdbs.client.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.tauasa.apps.jdbs.client.LineServer;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbsClientTest {

    private static final long WAIT = 5_000;
    private final ObjectMapper mapper = new ObjectMapper();

    private JsonNode next(LineServer server) throws Exception {
        String line = server.nextLine(WAIT);
        assertNotNull(line, "no event arrived");
        return mapper.readTree(line);
    }

    @Test
    void eachLevelMethodSendsItsLevel() throws Exception {
        try (LineServer server = new LineServer();
             JdbsClient client = JdbsClient.builder().host("127.0.0.1").port(server.port())
                     .minLevel("TRACE").build()) {
            assertNotNull(server.awaitClient(WAIT));

            client.trace("app", "t");
            client.debug("app", "d");
            client.info("app", "i");
            client.warn("app", "w");
            client.error("app", "e");

            for (String level : new String[]{"TRACE", "DEBUG", "INFO", "WARN", "ERROR"}) {
                JsonNode e = next(server);
                assertEquals(level, e.get("l").asText());
                assertEquals("app", e.get("n").asText());
                assertEquals(Thread.currentThread().getName(), e.get("th").asText());
            }
        }
    }

    @Test
    void stampsTheTimeAndTheLocalAddress() throws Exception {
        try (LineServer server = new LineServer();
             JdbsClient client = JdbsClient.connect("127.0.0.1", server.port())) {
            assertNotNull(server.awaitClient(WAIT));
            long before = System.currentTimeMillis();

            client.info("app", "hello");

            JsonNode e = next(server);
            long t = e.get("t").asLong();
            assertTrue(t >= before && t <= System.currentTimeMillis() + 1, "t=" + t);
            assertFalse(e.get("ip").asText().isBlank());
        }
    }

    @Test
    void connectUsesDebugAsTheMinimumLevel() throws Exception {
        try (LineServer server = new LineServer();
             JdbsClient client = JdbsClient.connect("127.0.0.1", server.port())) {
            assertNotNull(server.awaitClient(WAIT));

            client.trace("app", "dropped");
            client.debug("app", "kept");

            assertEquals("kept", next(server).get("m").asText());
            assertNull(server.nextLine(200));
        }
    }

    @Test
    void minLevelDropsQuieterEvents() throws Exception {
        try (LineServer server = new LineServer();
             JdbsClient client = JdbsClient.builder().host("127.0.0.1").port(server.port())
                     .minLevel("info").build()) {
            assertNotNull(server.awaitClient(WAIT));

            client.debug("app", "dropped");
            client.info("app", "kept");

            assertEquals("kept", next(server).get("m").asText());
            assertNull(server.nextLine(200));
        }
    }

    @Test
    void theImageOverloadsEmbedTheImage() throws Exception {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n'};
        try (LineServer server = new LineServer();
             JdbsClient client = JdbsClient.connect("127.0.0.1", server.port())) {
            assertNotNull(server.awaitClient(WAIT));

            client.debug("app", "d", png, "png");
            client.info("app", "i", png, "PNG");
            client.warn("app", "w", png, "JPG");
            client.error("app", "e", png, null);

            String b64 = Base64.getEncoder().encodeToString(png);
            for (String fmt : new String[]{"PNG", "PNG", "JPG", "PNG"}) {
                JsonNode e = next(server);
                assertEquals(b64, e.get("img").asText());
                assertEquals(fmt, e.get("ifmt").asText());
            }
        }
    }

    @Test
    void anEmptyImageIsLeftOut() throws Exception {
        try (LineServer server = new LineServer();
             JdbsClient client = JdbsClient.connect("127.0.0.1", server.port())) {
            assertNotNull(server.awaitClient(WAIT));

            client.info("app", "no picture", new byte[0], "PNG");

            assertFalse(next(server).has("img"));
        }
    }

    @Test
    void closingStopsSending() throws Exception {
        try (LineServer server = new LineServer()) {
            JdbsClient client = JdbsClient.connect("127.0.0.1", server.port());
            assertNotNull(server.awaitClient(WAIT));

            client.close();
            client.info("app", "after close");

            assertNull(server.nextLine(300));
        }
    }
}
