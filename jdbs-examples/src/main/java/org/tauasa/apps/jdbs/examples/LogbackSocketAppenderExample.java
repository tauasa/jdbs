package org.tauasa.apps.jdbs.examples;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends events to JDBS from Logback with no JDBS jar in the app, using the
 * Logstash encoder's TCP socket appender. {@code src/main/resources/logback-socket.xml}
 * maps each event to JDBS's field names, one JSON object per line.
 *
 * <p>Logback's own {@code SocketAppender} can't be used: it sends serialised
 * Java objects, not JSON, and JDBS can't read them.
 */
public class LogbackSocketAppenderExample {

    private static final Logger log = LoggerFactory.getLogger(LogbackSocketAppenderExample.class);

    public static void main(String[] args) throws Exception {
        LogbackAppenderExample.configure("logback-socket.xml");

        log.info("Sent by the Logstash TCP socket appender");
        log.warn("Queue {} has {} messages waiting", "invoices", 1_250);
        log.error("Payment service unreachable");

        LogbackAppenderExample.stopLogging(); // sends what's queued, then closes
    }
}
