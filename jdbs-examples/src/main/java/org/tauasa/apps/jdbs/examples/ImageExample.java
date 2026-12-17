package org.tauasa.apps.jdbs.examples;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tauasa.apps.jdbs.client.JdbsClientConnection;
import org.tauasa.apps.jdbs.client.api.JdbsClient;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Sends a PNG with an event, two ways: with {@link JdbsClient}, and with a
 * logger through {@link JdbsClientConnection#attachImage}. The GUI shows the
 * image in the event's detail pane.
 *
 * <p>The logger half needs the Logback appender set up, as in
 * {@link LogbackAppenderExample}; this example loads that config itself.
 */
public class ImageExample {

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true"); // draw the chart without a window
        byte[] chart = barChart(new int[]{3, 7, 4, 9, 6});

        // 1. JdbsClient: pass the bytes and the format with the event.
        try (JdbsClient jdbs = JdbsClient.connect(Server.host(), Server.port())) {
            jdbs.info(ImageExample.class.getName(), "Weekly orders chart", chart, "PNG");
        }

        // 2. A logger: attach the image, then log. It goes with the next event
        //    from this thread only, and is cleared after that event.
        LogbackAppenderExample.configure("logback-jdbs.xml");
        Logger log = LoggerFactory.getLogger(ImageExample.class);
        JdbsClientConnection.attachImage(chart, "PNG");
        log.info("Weekly orders chart, through SLF4J");
        log.info("This event has no image");
        LogbackAppenderExample.stopLogging();
    }

    /** A small bar chart as PNG bytes. Any PNG or JPG bytes will do. */
    static byte[] barChart(int[] values) throws IOException {
        int w = 200, h = 120, bar = w / values.length;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(0x2F6FDE));
        for (int i = 0; i < values.length; i++) {
            int bh = values[i] * (h - 10) / 10;
            g.fillRect(i * bar + 4, h - bh, bar - 8, bh);
        }
        g.dispose();
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "PNG", png);
        return png.toByteArray();
    }
}
