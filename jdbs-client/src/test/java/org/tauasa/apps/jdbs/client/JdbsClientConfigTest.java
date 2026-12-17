package org.tauasa.apps.jdbs.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JdbsClientConfigTest {

    @Test
    void defaultsMatchTheServersDefaults() {
        JdbsClientConfig c = JdbsClientConfig.builder().build();
        assertEquals("localhost", c.getHost());
        assertEquals(6218, c.getPort());
        assertEquals("DEBUG", c.getLevel());
        assertEquals(5_000L, c.getReconnectDelayMs());
    }

    @Test
    void theLevelIsUpperCased() {
        assertEquals("WARN", JdbsClientConfig.builder().level("warn").build().getLevel());
    }

    @Test
    void toStringNamesEverySetting() {
        JdbsClientConfig c = JdbsClientConfig.builder()
                .host("dev-box").port(7000).level("info").reconnectDelayMs(250).build();
        assertEquals("JdbsClientConfig{host='dev-box', port=7000, level='INFO', reconnectDelayMs=250}",
                c.toString());
    }
}
