package org.tauasa.apps.jdbs.examples;

import org.tauasa.apps.jdbs.client.api.JdbsClient;

/**
 * Sends events with {@link JdbsClient}, with no logging framework at all.
 *
 * <p>Run with a JDBS server listening ({@code ./start-jdbs.sh --cli}):
 * <pre>
 *   mvn -q -pl jdbs-examples exec:java -Dexec.mainClass=org.tauasa.apps.jdbs.examples.DirectApiExample
 * </pre>
 */
public class DirectApiExample {

    public static void main(String[] args) {
        // try-with-resources closes the connection when the block ends.
        try (JdbsClient jdbs = JdbsClient.builder()
                .host(Server.host())
                .port(Server.port())
                .minLevel("TRACE")          // forward everything; the default is DEBUG
                .reconnectDelayMs(2_000)
                .build()) {

            String logger = DirectApiExample.class.getName();
            jdbs.trace(logger, "Loaded 3 feature flags");
            jdbs.debug(logger, "Cache warm-up took 41 ms");
            jdbs.info(logger, "Import started: 1,204 records");
            jdbs.warn(logger, "Record 77 has no postal code; using the city's");
            jdbs.error(logger, "Record 912 rejected: duplicate customer id 5521");

            // Or name the level yourself, with no image:
            jdbs.send("INFO", logger, "Import finished", null, null);
        }
    }
}
