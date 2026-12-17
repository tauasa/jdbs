package org.tauasa.apps.jdbs.server;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.tauasa.apps.jdbs.model.LogEvent;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class JdbsServerTest {

    private static final long WAIT = 5_000;

    private final BlockingQueue<LogEvent> events = new LinkedBlockingQueue<>();
    private final List<String> statuses = new CopyOnWriteArrayList<>();
    private final List<Socket> sockets = new CopyOnWriteArrayList<>();
    private JdbsServer server;

    @AfterEach
    void tearDown() throws IOException {
        for (Socket s : sockets) s.close();
        if (server != null) server.stop();
    }

    /** A running server on a free port. Settings are never saved, so the user's preferences stay as they are. */
    private JdbsServer start(int maxClients) throws IOException {
        ServerConfig config = ServerConfig.load();
        config.setPort(0);
        config.setMaxClients(maxClients);
        config.setBeepOnConnect(false);
        server = new JdbsServer(config);
        server.setEventListener(events::add);
        server.setStatusListener(statuses::add);
        server.start();
        return server;
    }

    private Socket connect() throws IOException {
        Socket s = new Socket("127.0.0.1", server.getLocalPort());
        sockets.add(s);
        return s;
    }

    private static void send(Socket s, String text) throws IOException {
        OutputStream out = s.getOutputStream();
        out.write(text.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    private LogEvent nextEvent() throws InterruptedException {
        LogEvent e = events.poll(WAIT, TimeUnit.MILLISECONDS);
        assertNotNull(e, "no event arrived");
        return e;
    }

    private static void await(String what, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + WAIT;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) fail("timed out waiting for " + what);
            Thread.sleep(10);
        }
    }

    /** True once the server has closed {@code s}: a read returns end of stream. */
    private static boolean closedByServer(Socket s) throws IOException {
        s.setSoTimeout((int) WAIT);
        InputStream in = s.getInputStream();
        try {
            return in.read() == -1;
        } catch (SocketTimeoutException e) {
            return false;
        } catch (IOException e) {
            return true; // reset by the server
        }
    }

    @Test
    void getLocalPortIsTheBoundPort() throws IOException {
        ServerConfig config = ServerConfig.load();
        config.setPort(0);
        server = new JdbsServer(config);
        assertEquals(-1, server.getLocalPort());

        server.start();
        assertTrue(server.getLocalPort() > 0);
        assertTrue(server.isRunning());
    }

    @Test
    void parsesEachLineIntoAnEvent() throws Exception {
        start(10);
        Socket s = connect();

        send(s, "{\"t\":1717091234567,\"l\":\"INFO\",\"n\":\"com.example.OrderService\",\"th\":\"main\","
                + "\"m\":\"Order 42 processed\"}\n");

        LogEvent e = nextEvent();
        assertEquals(1717091234567L, e.getTimestamp());
        assertEquals("INFO", e.getLevel());
        assertEquals("com.example.OrderService", e.getLoggerName());
        assertEquals("main", e.getThread());
        assertEquals("Order 42 processed", e.getMessage());
        assertFalse(e.hasImage());
    }

    @Test
    void keepsAnImage() throws Exception {
        start(10);
        send(connect(), "{\"t\":1,\"l\":\"DEBUG\",\"n\":\"d\",\"th\":\"w\",\"m\":\"Chart\","
                + "\"img\":\"iVBORw0KGgo=\",\"ifmt\":\"PNG\"}\n");

        LogEvent e = nextEvent();
        assertTrue(e.hasImage());
        assertEquals("iVBORw0KGgo=", e.getImageBase64());
        assertEquals("PNG", e.getImageFormat());
    }

    @Test
    void stampsTheAddressFromTheSocketNotThePayload() throws Exception {
        start(10);
        send(connect(), "{\"t\":1,\"l\":\"INFO\",\"n\":\"n\",\"th\":\"t\",\"m\":\"m\",\"ip\":\"10.6.6.6\"}\n");

        assertEquals("127.0.0.1", nextEvent().getClientIp());
    }

    @Test
    void skipsBlankAndMalformedLinesAndKeepsTheConnection() throws Exception {
        start(10);
        Socket s = connect();

        send(s, "\n   \nnot json\n{\"t\":1,\"l\":\"INFO\"\n");
        send(s, "{\"t\":2,\"l\":\"WARN\",\"n\":\"n\",\"th\":\"t\",\"m\":\"still here\"}\n");

        LogEvent e = nextEvent();
        assertEquals("still here", e.getMessage());
        assertNull(events.poll(200, TimeUnit.MILLISECONDS));
    }

    @Test
    void ignoresFieldsItDoesntKnow() throws Exception {
        start(10);
        send(connect(), "{\"t\":3,\"l\":\"ERROR\",\"n\":\"n\",\"th\":\"t\",\"m\":\"m\","
                + "\"stack\":\"java.lang.IllegalStateException\",\"extra\":{\"a\":1}}\n");

        assertEquals("ERROR", nextEvent().getLevel());
    }

    @Test
    void readsMessagesAsUtf8() throws Exception {
        start(10);
        send(connect(), "{\"t\":1,\"l\":\"INFO\",\"n\":\"n\",\"th\":\"t\",\"m\":\"Grüße, 東京, ‘quotes’\"}\n");

        assertEquals("Grüße, 東京, ‘quotes’", nextEvent().getMessage());
    }

    @Test
    void acceptsEventsSplitAcrossWritesAndManyInOneWrite() throws Exception {
        start(10);
        Socket s = connect();

        send(s, "{\"t\":1,\"l\":\"INFO\",\"n\":\"n\",\"th\":\"t\",");
        send(s, "\"m\":\"one\"}\n{\"t\":2,\"l\":\"INFO\",\"n\":\"n\",\"th\":\"t\",\"m\":\"two\"}\n");

        assertEquals("one", nextEvent().getMessage());
        assertEquals("two", nextEvent().getMessage());
    }

    @Test
    void countsCurrentPeakAndTotalClients() throws Exception {
        start(10);
        Socket a = connect();
        Socket b = connect();
        await("two clients", () -> server.getCurrentClientCount() == 2);

        a.close();
        await("one client", () -> server.getCurrentClientCount() == 1);
        connect();
        await("two clients again", () -> server.getCurrentClientCount() == 2);

        JdbsServer.ConnectionStats stats = server.getStats();
        assertEquals(2, stats.current());
        assertEquals(2, stats.peak());
        assertEquals(3, stats.total());
        assertEquals("Now: 2  Peak: 2  Total: 3", stats.toString());
        assertTrue(b.isConnected());
    }

    @Test
    void listsClientsWithTheirEventCounts() throws Exception {
        start(10);
        Socket s = connect();
        send(s, "{\"t\":1,\"l\":\"INFO\",\"n\":\"n\",\"th\":\"t\",\"m\":\"a\"}\n"
                + "{\"t\":2,\"l\":\"INFO\",\"n\":\"n\",\"th\":\"t\",\"m\":\"b\"}\n");
        nextEvent();
        nextEvent();

        List<JdbsServer.ClientInfo> clients = server.getClientInfos();
        assertEquals(1, clients.size());
        JdbsServer.ClientInfo info = clients.get(0);
        assertEquals("127.0.0.1:" + s.getLocalPort(), info.remoteAddress());
        assertEquals(2, info.eventCount());
        assertNotNull(info.connectedAt());
    }

    @Test
    void rejectsClientsPastTheLimit() throws Exception {
        start(1);
        connect();
        await("the first client", () -> server.getCurrentClientCount() == 1);

        Socket extra = connect();

        assertTrue(closedByServer(extra), "the second client should be closed");
        assertEquals(1, server.getCurrentClientCount());
        await("the rejection status", () -> statuses.stream().anyMatch(m -> m.contains("max clients (1)")));
    }

    @Test
    void terminateClientClosesOnlyThatClient() throws Exception {
        start(10);
        Socket a = connect();
        Socket b = connect();
        await("two clients", () -> server.getClientInfos().size() == 2);
        String aId = server.getClientInfos().stream()
                .filter(c -> c.remoteAddress().endsWith(":" + a.getLocalPort()))
                .findFirst().orElseThrow().id();

        assertTrue(server.terminateClient(aId));
        assertTrue(closedByServer(a));
        await("one client", () -> server.getCurrentClientCount() == 1);
        assertTrue(b.isConnected());
        assertFalse(server.terminateClient("no-such-id"));
    }

    @Test
    void stopClosesEveryClientAndTheListener() throws Exception {
        start(10);
        Socket s = connect();
        await("a client", () -> server.getCurrentClientCount() == 1);
        int port = server.getLocalPort();

        server.stop();

        assertFalse(server.isRunning());
        assertTrue(closedByServer(s));
        assertEquals(0, server.getCurrentClientCount());
        assertTrue(statuses.contains("Server stopped"));
        try (Socket late = new Socket("127.0.0.1", port)) {
            fail("the server should no longer accept connections");
        } catch (IOException expected) {
            // refused
        }
        server.stop(); // stopping twice is harmless
    }

    @Test
    void beepsOnConnectOnlyWhenAskedTo() throws Exception {
        ServerConfig config = ServerConfig.load();
        config.setPort(0);
        config.setMaxClients(10);
        config.setBeepOnConnect(true);
        server = new JdbsServer(config);
        BlockingQueue<Boolean> beeps = new LinkedBlockingQueue<>();
        server.setBeepListener(() -> beeps.add(true));
        server.start();

        connect();
        assertNotNull(beeps.poll(WAIT, TimeUnit.MILLISECONDS));

        config.setBeepOnConnect(false);
        connect();
        await("two clients", () -> server.getCurrentClientCount() == 2);
        assertNull(beeps.poll(200, TimeUnit.MILLISECONDS));
    }

    @Test
    void tellsTheListenersWhenClientsComeAndGo() throws Exception {
        start(10);
        BlockingQueue<Integer> listSizes = new LinkedBlockingQueue<>();
        BlockingQueue<JdbsServer.ConnectionStats> stats = new LinkedBlockingQueue<>();
        server.setClientListListener(list -> listSizes.add(list.size()));
        server.setStatsListener(stats::add);

        Socket s = connect();
        assertEquals(1, listSizes.poll(WAIT, TimeUnit.MILLISECONDS));
        assertEquals(1, stats.poll(WAIT, TimeUnit.MILLISECONDS).current());

        s.close();
        assertEquals(0, listSizes.poll(WAIT, TimeUnit.MILLISECONDS));
        assertEquals(0, stats.poll(WAIT, TimeUnit.MILLISECONDS).current());
    }
}
