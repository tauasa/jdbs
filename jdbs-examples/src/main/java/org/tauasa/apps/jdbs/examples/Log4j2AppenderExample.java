package org.tauasa.apps.jdbs.examples;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configurator;

/**
 * Logs through the Log4j2 API, with JDBS's {@code <Jdbs>} appender configured
 * in {@code src/main/resources/log4j2-jdbs.xml}.
 *
 * <p>In your own app, name that file {@code log4j2.xml} and Log4j2 finds it by
 * itself. These examples share one project, so each loads its config by name.
 */
public class Log4j2AppenderExample {

    public static void main(String[] args) {
        LoggerContext context = Configurator.initialize("jdbs-example", "classpath:log4j2-jdbs.xml");
        Logger log = LogManager.getLogger(Log4j2AppenderExample.class);

        log.debug("Loaded tax table for {}", "CA");
        log.info("Charging customer {} for {}", 5521, "$12.50");
        log.warn("Large transaction: {} - flagging for review", "$9,800.00");
        log.error("Card declined for customer {}", 5521);

        Configurator.shutdown(context); // flushes and closes the JDBS connection
    }
}
