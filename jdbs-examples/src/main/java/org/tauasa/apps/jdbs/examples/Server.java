package org.tauasa.apps.jdbs.examples;

/**
 * Where the examples send their events: {@code -Djdbs.host} and
 * {@code -Djdbs.port}, or {@code localhost:6218}, the server's default.
 * The example logging configs read the same two properties.
 */
final class Server {

    static String host() {
        return System.getProperty("jdbs.host", "localhost");
    }

    static int port() {
        return Integer.getInteger("jdbs.port", 6218);
    }

    private Server() {}
}
