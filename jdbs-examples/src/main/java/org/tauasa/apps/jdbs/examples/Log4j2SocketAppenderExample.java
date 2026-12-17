package org.tauasa.apps.jdbs.examples;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configurator;

/**
 * Sends events to JDBS with Log4j2's own {@code <Socket>} appender: no JDBS
 * jar in the app at all. {@code src/main/resources/log4j2-socket.xml} gives it
 * a JSON layout that writes JDBS's field names, one event per line.
 *
 * <p>It needs {@code log4j-layout-template-json} on the classpath. Images
 * aren't possible this way; use the {@code <Jdbs>} appender for those.
 */
public class Log4j2SocketAppenderExample {

    public static void main(String[] args) {
        LoggerContext context = Configurator.initialize("jdbs-socket-example", "classpath:log4j2-socket.xml");
        Logger log = LogManager.getLogger(Log4j2SocketAppenderExample.class);

        log.info("Sent by Log4j2's Socket appender");
        log.warn("Disk {} is {}% full", "/var", 91);
        log.error("Nightly backup failed");

        Configurator.shutdown(context);
    }
}
