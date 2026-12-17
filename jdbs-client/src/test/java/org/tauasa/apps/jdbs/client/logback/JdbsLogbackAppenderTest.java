package org.tauasa.apps.jdbs.client.logback;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.tauasa.apps.jdbs.client.JdbsClientConnection;
import org.tauasa.apps.jdbs.client.LineServer;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbsLogbackAppenderTest {

    private static final long WAIT = 5_000;
    private final ObjectMapper mapper = new ObjectMapper();
    // A context of its own, so these tests don't touch the global Logback setup.
    private final LoggerContext context = new LoggerContext();

    @AfterEach
    void tearDown() {
        context.stop();
        JdbsClientConnection.clearImage();
    }

    private Logger configure(String xml) throws Exception {
        JoranConfigurator joran = new JoranConfigurator();
        joran.setContext(context);
        joran.doConfigure(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        return context.getLogger("com.example.Orders");
    }

    private static String config(int port, String level) {
        return """
                <configuration>
                  <appender name="JDBS" class="org.tauasa.apps.jdbs.client.logback.JdbsLogbackAppender">
                    <host>127.0.0.1</host>
                    <port>%d</port>
                    <level>%s</level>
                    <reconnectDelayMs>100</reconnectDelayMs>
                  </appender>
                  <root level="TRACE"><appender-ref ref="JDBS"/></root>
                </configuration>
                """.formatted(port, level);
    }

    @Test
    void readsItsSettingsFromLogbackXml() throws Exception {
        try (LineServer server = new LineServer()) {
            configure(config(server.port(), "INFO"));
            JdbsLogbackAppender appender = (JdbsLogbackAppender)
                    context.getLogger(Logger.ROOT_LOGGER_NAME).getAppender("JDBS");

            assertEquals("127.0.0.1", appender.getHost());
            assertEquals(server.port(), appender.getPort());
            assertEquals("INFO", appender.getLevel());
            assertEquals(100L, appender.getReconnectDelayMs());
            assertTrue(appender.isStarted());
        }
    }

    @Test
    void forwardsTheFormattedMessageLoggerAndThread() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(config(server.port(), "DEBUG"));
            assertNotNull(server.awaitClient(WAIT));
            long before = System.currentTimeMillis();

            log.info("Order {} shipped to {}", 42, "Sacramento");

            JsonNode e = mapper.readTree(server.nextLine(WAIT));
            assertEquals("INFO", e.get("l").asText());
            assertEquals("com.example.Orders", e.get("n").asText());
            assertEquals(Thread.currentThread().getName(), e.get("th").asText());
            assertEquals("Order 42 shipped to Sacramento", e.get("m").asText());
            assertTrue(e.get("t").asLong() >= before);
        }
    }

    @Test
    void dropsEventsBelowItsLevel() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(config(server.port(), "warn"));
            assertNotNull(server.awaitClient(WAIT));

            log.trace("dropped");
            log.debug("dropped");
            log.info("dropped");
            log.warn("kept");

            assertEquals("kept", mapper.readTree(server.nextLine(WAIT)).get("m").asText());
            assertNull(server.nextLine(200));
        }
    }

    @Test
    void anUnknownLevelFallsBackToDebug() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(config(server.port(), "LOUD"));
            assertNotNull(server.awaitClient(WAIT));
            log.setLevel(Level.TRACE);

            log.trace("dropped");
            log.debug("kept");

            assertEquals("kept", mapper.readTree(server.nextLine(WAIT)).get("m").asText());
            assertNull(server.nextLine(200));
        }
    }

    @Test
    void carriesAnAttachedImage() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(config(server.port(), "DEBUG"));
            assertNotNull(server.awaitClient(WAIT));
            byte[] png = {(byte) 0x89, 'P', 'N', 'G'};

            JdbsClientConnection.attachImage(png, "PNG");
            log.info("Chart updated");
            log.info("No chart");

            JsonNode withImage = mapper.readTree(server.nextLine(WAIT));
            assertEquals(Base64.getEncoder().encodeToString(png), withImage.get("img").asText());
            assertFalse(mapper.readTree(server.nextLine(WAIT)).has("img"));
        }
    }

    @Test
    void stoppingTheContextClosesTheConnection() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(config(server.port(), "DEBUG"));
            assertNotNull(server.awaitClient(WAIT));

            context.stop();
            log.error("after stop");

            assertNull(server.nextLine(300));
        }
    }

    @Test
    void stoppingAnAppenderThatNeverStartedIsHarmless() {
        new JdbsLogbackAppender().stop();
    }
}
