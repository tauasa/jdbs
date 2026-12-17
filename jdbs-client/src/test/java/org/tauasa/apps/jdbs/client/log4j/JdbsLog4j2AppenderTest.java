package org.tauasa.apps.jdbs.client.log4j;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.logging.log4j.core.config.builder.api.ConfigurationBuilder;
import org.apache.logging.log4j.core.config.builder.api.ConfigurationBuilderFactory;
import org.apache.logging.log4j.core.config.builder.impl.BuiltConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.tauasa.apps.jdbs.client.JdbsClientConnection;
import org.tauasa.apps.jdbs.client.LineServer;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbsLog4j2AppenderTest {

    private static final long WAIT = 5_000;
    private final ObjectMapper mapper = new ObjectMapper();
    private LoggerContext context;

    @AfterEach
    void tearDown() {
        if (context != null) Configurator.shutdown(context);
        JdbsClientConnection.clearImage();
    }

    /** Builds the same setup as a log4j2.xml with a {@code <Jdbs>} appender. */
    private Logger configure(int port, String level) {
        ConfigurationBuilder<BuiltConfiguration> b = ConfigurationBuilderFactory.newConfigurationBuilder();
        b.setConfigurationName("jdbs-test-" + System.nanoTime());
        b.setPackages("org.tauasa.apps.jdbs.client.log4j");
        b.add(b.newAppender("jdbs", "Jdbs")
                .addAttribute("host", "127.0.0.1")
                .addAttribute("port", port)
                .addAttribute("level", level)
                .addAttribute("reconnectDelayMs", 100));
        b.add(b.newRootLogger(Level.TRACE).add(b.newAppenderRef("jdbs")));
        context = Configurator.initialize(b.build());
        return context.getLogger("com.example.Payments");
    }

    @Test
    void forwardsTheFormattedMessageLoggerAndThread() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(server.port(), "DEBUG");
            assertNotNull(server.awaitClient(WAIT));
            long before = System.currentTimeMillis();

            log.info("Charging customer {} for {}", 7, "$12.50");

            JsonNode e = mapper.readTree(server.nextLine(WAIT));
            assertEquals("INFO", e.get("l").asText());
            assertEquals("com.example.Payments", e.get("n").asText());
            assertEquals(Thread.currentThread().getName(), e.get("th").asText());
            assertEquals("Charging customer 7 for $12.50", e.get("m").asText());
            assertTrue(e.get("t").asLong() >= before);
        }
    }

    @Test
    void dropsEventsBelowItsLevel() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(server.port(), "WARN");
            assertNotNull(server.awaitClient(WAIT));

            log.debug("dropped");
            log.info("dropped");
            log.warn("kept");
            log.error("kept too");

            assertEquals("kept", mapper.readTree(server.nextLine(WAIT)).get("m").asText());
            assertEquals("kept too", mapper.readTree(server.nextLine(WAIT)).get("m").asText());
            assertNull(server.nextLine(200));
        }
    }

    @Test
    void carriesAnAttachedImage() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(server.port(), "DEBUG");
            assertNotNull(server.awaitClient(WAIT));
            byte[] jpg = {(byte) 0xFF, (byte) 0xD8};

            JdbsClientConnection.attachImage(jpg, "JPG");
            log.info("Webcam frame");
            log.info("No frame");

            JsonNode withImage = mapper.readTree(server.nextLine(WAIT));
            assertEquals(Base64.getEncoder().encodeToString(jpg), withImage.get("img").asText());
            assertEquals("JPG", withImage.get("ifmt").asText());
            assertFalse(mapper.readTree(server.nextLine(WAIT)).has("img"));
        }
    }

    @Test
    void shuttingDownClosesTheConnection() throws Exception {
        try (LineServer server = new LineServer()) {
            Logger log = configure(server.port(), "DEBUG");
            assertNotNull(server.awaitClient(WAIT));

            Configurator.shutdown(context);
            log.error("after shutdown");

            assertNull(server.nextLine(300));
        }
    }
}
