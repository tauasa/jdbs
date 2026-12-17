package org.tauasa.apps.jdbs.examples;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.core.joran.spi.JoranException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;

/**
 * Logs through SLF4J, with JDBS's Logback appender
 * ({@code JdbsLogbackAppender}) configured in
 * {@code src/main/resources/logback-jdbs.xml}.
 *
 * <p>In your own app, name that file {@code logback.xml} and Logback finds it
 * by itself. These examples share one project, so each loads its config by name.
 */
public class LogbackAppenderExample {

    private static final Logger log = LoggerFactory.getLogger(LogbackAppenderExample.class);

    public static void main(String[] args) throws Exception {
        configure("logback-jdbs.xml");

        log.debug("Connecting to the orders database");
        log.info("Order {} shipped to {}", 42, "Sacramento");
        log.warn("Order {} is {} days late", 17, 3);
        try {
            Integer.parseInt("forty-two");
        } catch (NumberFormatException e) {
            // JDBS shows the message; the stack trace isn't sent.
            log.error("Couldn't read the quantity on order {}", 99, e);
        }

        stopLogging(); // flushes and closes the JDBS connection
    }

    /** Replaces Logback's configuration with the named classpath file. */
    static void configure(String resource) throws JoranException {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        URL config = LogbackAppenderExample.class.getClassLoader().getResource(resource);
        if (config == null) throw new IllegalStateException(resource + " is not on the classpath");
        context.reset();
        JoranConfigurator joran = new JoranConfigurator();
        joran.setContext(context);
        joran.doConfigure(config);
    }

    static void stopLogging() {
        ((LoggerContext) LoggerFactory.getILoggerFactory()).stop();
    }
}
