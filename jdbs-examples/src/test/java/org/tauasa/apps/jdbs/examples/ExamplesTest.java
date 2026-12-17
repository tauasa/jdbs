package org.tauasa.apps.jdbs.examples;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.tauasa.apps.jdbs.model.LogEvent;
import org.tauasa.apps.jdbs.server.JdbsServer;
import org.tauasa.apps.jdbs.server.ServerConfig;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs each example against a real JDBS server and checks what it received,
 * so the examples and their configs can't drift from what JDBS reads.
 */
class ExamplesTest {

    private static final long WAIT = 10_000;
    private static final String EXAMPLES = "org.tauasa.apps.jdbs.examples.";

    private final BlockingQueue<LogEvent> received = new LinkedBlockingQueue<>();
    private JdbsServer server;

    @BeforeEach
    void startServer() throws Exception {
        ServerConfig config = ServerConfig.load(); // read only; never saved
        config.setPort(0);
        config.setMaxClients(10);
        config.setBeepOnConnect(false);
        server = new JdbsServer(config);
        // The server and the examples share this JVM and its Logback setup, so the
        // server's own log lines reach JDBS too. Keep only the examples' events.
        server.setEventListener(e -> {
            if (e.getLoggerName() != null && e.getLoggerName().startsWith(EXAMPLES)) received.add(e);
        });
        server.start();
        System.setProperty("jdbs.host", "127.0.0.1");
        System.setProperty("jdbs.port", String.valueOf(server.getLocalPort()));
    }

    @AfterEach
    void stopServer() {
        server.stop();
        System.clearProperty("jdbs.host");
        System.clearProperty("jdbs.port");
    }

    /** The next {@code count} events, in the order they arrived. */
    private List<LogEvent> take(int count) throws InterruptedException {
        List<LogEvent> events = new ArrayList<>();
        while (events.size() < count) {
            LogEvent e = received.poll(WAIT, TimeUnit.MILLISECONDS);
            assertNotNull(e, "only " + events.size() + " of " + count + " events arrived: " + events);
            events.add(e);
        }
        return events;
    }

    private void assertNothingMore() throws InterruptedException {
        assertNull(received.poll(300, TimeUnit.MILLISECONDS), "an unexpected extra event arrived");
    }

    private static void assertEvent(LogEvent e, String level, String logger, String message) {
        assertEquals(level, e.getLevel(), "level of " + e);
        assertEquals(logger, e.getLoggerName(), "logger of " + e);
        assertEquals(message, e.getMessage(), "message of " + e);
        assertEquals("127.0.0.1", e.getClientIp());
        assertFalse(e.getThread() == null || e.getThread().isBlank(), "thread of " + e);
        long ageMs = System.currentTimeMillis() - e.getTimestamp();
        assertTrue(ageMs >= 0 && ageMs < 60_000, "t should be epoch millis, was " + e.getTimestamp());
    }

    @Test
    void directApi() throws Exception {
        DirectApiExample.main(new String[0]);

        String n = DirectApiExample.class.getName();
        List<LogEvent> e = take(6);
        assertEvent(e.get(0), "TRACE", n, "Loaded 3 feature flags");
        assertEvent(e.get(1), "DEBUG", n, "Cache warm-up took 41 ms");
        assertEvent(e.get(2), "INFO", n, "Import started: 1,204 records");
        assertEvent(e.get(3), "WARN", n, "Record 77 has no postal code; using the city's");
        assertEvent(e.get(4), "ERROR", n, "Record 912 rejected: duplicate customer id 5521");
        assertEvent(e.get(5), "INFO", n, "Import finished");
        assertNothingMore();
    }

    @Test
    void image() throws Exception {
        ImageExample.main(new String[0]);

        String n = ImageExample.class.getName();
        List<LogEvent> e = take(3);
        assertEvent(e.get(0), "INFO", n, "Weekly orders chart");
        assertEvent(e.get(1), "INFO", n, "Weekly orders chart, through SLF4J");
        assertEvent(e.get(2), "INFO", n, "This event has no image");

        for (LogEvent withImage : e.subList(0, 2)) {
            assertEquals("PNG", withImage.getImageFormat());
            byte[] png = Base64.getDecoder().decode(withImage.getImageBase64());
            assertNotNull(ImageIO.read(new ByteArrayInputStream(png)), "a readable PNG");
        }
        assertFalse(e.get(2).hasImage());
        assertNothingMore();
    }

    @Test
    void logbackAppender() throws Exception {
        LogbackAppenderExample.main(new String[0]);

        String n = LogbackAppenderExample.class.getName();
        List<LogEvent> e = take(4);
        assertEvent(e.get(0), "DEBUG", n, "Connecting to the orders database");
        assertEvent(e.get(1), "INFO", n, "Order 42 shipped to Sacramento");
        assertEvent(e.get(2), "WARN", n, "Order 17 is 3 days late");
        assertEvent(e.get(3), "ERROR", n, "Couldn't read the quantity on order 99");
        assertNothingMore();
    }

    @Test
    void log4j2Appender() throws Exception {
        Log4j2AppenderExample.main(new String[0]);

        String n = Log4j2AppenderExample.class.getName();
        List<LogEvent> e = take(4);
        assertEvent(e.get(0), "DEBUG", n, "Loaded tax table for CA");
        assertEvent(e.get(1), "INFO", n, "Charging customer 5521 for $12.50");
        assertEvent(e.get(2), "WARN", n, "Large transaction: $9,800.00 - flagging for review");
        assertEvent(e.get(3), "ERROR", n, "Card declined for customer 5521");
        assertNothingMore();
    }

    @Test
    void log4j2SocketAppender() throws Exception {
        Log4j2SocketAppenderExample.main(new String[0]);

        String n = Log4j2SocketAppenderExample.class.getName();
        List<LogEvent> e = take(3);
        assertEvent(e.get(0), "INFO", n, "Sent by Log4j2's Socket appender");
        assertEvent(e.get(1), "WARN", n, "Disk /var is 91% full");
        assertEvent(e.get(2), "ERROR", n, "Nightly backup failed");
        assertNothingMore();
    }

    @Test
    void logbackSocketAppender() throws Exception {
        LogbackSocketAppenderExample.main(new String[0]);

        String n = LogbackSocketAppenderExample.class.getName();
        List<LogEvent> e = take(3);
        assertEvent(e.get(0), "INFO", n, "Sent by the Logstash TCP socket appender");
        assertEvent(e.get(1), "WARN", n, "Queue invoices has 1250 messages waiting");
        assertEvent(e.get(2), "ERROR", n, "Payment service unreachable");
        assertNothingMore();
    }
}
