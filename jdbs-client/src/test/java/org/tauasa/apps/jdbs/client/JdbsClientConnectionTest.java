package org.tauasa.apps.jdbs.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbsClientConnectionTest {

    private static final long WAIT = 5_000;
    private final ObjectMapper mapper = new ObjectMapper();
    private JdbsClientConnection connection;

    @AfterEach
    void tearDown() {
        if (connection != null) connection.close();
        JdbsClientConnection.clearImage();
    }

    private JdbsClientConnection connect(int port, String level, long reconnectMs) {
        connection = new JdbsClientConnection(JdbsClientConfig.builder()
                .host("127.0.0.1").port(port).level(level).reconnectDelayMs(reconnectMs).build());
        connection.start();
        return connection;
    }

    private static JdbsClientEvent event(String level, String message) {
        return JdbsClientEvent.of(1717091234567L, level, "com.example.Test", "main", message);
    }

    @Test
    void sendsEachEventAsOneLineOfJson() throws Exception {
        try (LineServer server = new LineServer()) {
            connect(server.port(), "DEBUG", 100);
            assertNotNull(server.awaitClient(WAIT));

            connection.send(event("INFO", "first"));
            connection.send(event("WARN", "second\nwith a newline"));

            JsonNode first = mapper.readTree(server.nextLine(WAIT));
            assertEquals(1717091234567L, first.get("t").asLong());
            assertEquals("INFO", first.get("l").asText());
            assertEquals("com.example.Test", first.get("n").asText());
            assertEquals("main", first.get("th").asText());
            assertEquals("first", first.get("m").asText());

            // A newline inside the message is escaped, so it can't split the event.
            assertEquals("second\nwith a newline",
                    mapper.readTree(server.nextLine(WAIT)).get("m").asText());
        }
    }

    @Test
    void dropsEventsBelowTheMinimumLevel() throws Exception {
        try (LineServer server = new LineServer()) {
            connect(server.port(), "WARN", 100);
            assertNotNull(server.awaitClient(WAIT));

            connection.send(event("DEBUG", "dropped"));
            connection.send(event("INFO", "dropped"));
            connection.send(event("WARN", "kept"));
            connection.send(event("ERROR", "kept too"));

            assertEquals("kept", mapper.readTree(server.nextLine(WAIT)).get("m").asText());
            assertEquals("kept too", mapper.readTree(server.nextLine(WAIT)).get("m").asText());
            assertNull(server.nextLine(200));
        }
    }

    @Test
    void anAttachedImageGoesWithTheNextEventOnlyAndOnlyOnItsThread() throws Exception {
        try (LineServer server = new LineServer()) {
            connect(server.port(), "DEBUG", 100);
            assertNotNull(server.awaitClient(WAIT));
            byte[] jpg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

            JdbsClientConnection.attachImage(jpg, "jpg");
            Thread other = new Thread(() -> connection.send(event("INFO", "other thread")));
            other.start();
            other.join();
            assertFalse(mapper.readTree(server.nextLine(WAIT)).has("img"));

            connection.send(event("INFO", "with image"));
            connection.send(event("INFO", "without"));

            JsonNode withImage = mapper.readTree(server.nextLine(WAIT));
            assertEquals(Base64.getEncoder().encodeToString(jpg), withImage.get("img").asText());
            assertEquals("JPG", withImage.get("ifmt").asText());
            assertFalse(mapper.readTree(server.nextLine(WAIT)).has("img"));
        }
    }

    @Test
    void clearImageRemovesAPendingAttachment() throws Exception {
        try (LineServer server = new LineServer()) {
            connect(server.port(), "DEBUG", 100);
            assertNotNull(server.awaitClient(WAIT));

            JdbsClientConnection.attachImage(new byte[]{1, 2}, "PNG");
            JdbsClientConnection.clearImage();
            connection.send(event("INFO", "plain"));

            assertFalse(mapper.readTree(server.nextLine(WAIT)).has("img"));
        }
    }

    @Test
    void dropsEventsWhileNoServerIsListening() throws Exception {
        int port = freePort();
        connect(port, "DEBUG", 60_000);
        connection.send(event("INFO", "nobody is listening")); // must not throw or block

        try (LineServer server = new LineServer(port)) {
            assertNull(server.awaitClient(300), "a 60 s retry delay shouldn't have reconnected yet");
        }
    }

    @Test
    void connectsOnceTheServerComesUpAfterSeveralFailedTries() throws Exception {
        int port = freePort();
        connect(port, "DEBUG", 100);
        Thread.sleep(450); // about four retries with nobody listening

        try (LineServer server = new LineServer(port)) {
            assertNotNull(server.awaitClient(WAIT), "the client should keep retrying until it connects");
            connection.send(event("INFO", "connected at last"));
            assertEquals("connected at last", mapper.readTree(server.nextLine(WAIT)).get("m").asText());
        }
    }

    @Test
    void reconnectsAfterTheServerDropsTheConnection() throws Exception {
        try (LineServer server = new LineServer()) {
            connect(server.port(), "DEBUG", 100);
            Socket first = server.awaitClient(WAIT);
            assertNotNull(first);
            first.close();

            // The client only notices on a failed write, so keep sending until it reconnects.
            Socket second = null;
            for (int i = 0; i < 100 && second == null; i++) {
                connection.send(event("INFO", "probe " + i));
                second = server.awaitClient(50);
            }
            assertNotNull(second, "the client should reconnect after the server closed it");
        }
    }

    @Test
    void sendIsANoOpOnceClosed() throws Exception {
        try (LineServer server = new LineServer()) {
            connect(server.port(), "DEBUG", 100);
            assertNotNull(server.awaitClient(WAIT));

            connection.close();
            connection.close(); // closing twice is harmless
            connection.send(event("ERROR", "after close"));

            assertNull(server.nextLine(300));
        }
    }

    @Test
    void startTwiceOpensOneConnection() throws Exception {
        try (LineServer server = new LineServer()) {
            connect(server.port(), "DEBUG", 100);
            connection.start();
            assertNotNull(server.awaitClient(WAIT));
            assertNull(server.awaitClient(300));
        }
    }

    private static int freePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) {
            assertTrue(s.getLocalPort() > 0);
            return s.getLocalPort();
        }
    }
}
