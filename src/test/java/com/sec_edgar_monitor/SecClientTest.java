package com.sec_edgar_monitor;

import com.sec_edgar_monitor.sec.SecClient;
import com.sec_edgar_monitor.sec.SecHttpException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class SecClientTest {
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void fetchTextDecodesGzipResponseBody() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/gzip", exchange -> {
            byte[] body;
            try {
                body = gzip("ok");
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        SecClient client = new SecClient("Example Capital ops@example.com", 10, Duration.ofSeconds(5), 1, HttpClient.newHttpClient());

        assertEquals("ok", client.fetchText(url("/gzip")));
    }

    @Test
    void fetchTextThrowsHttpErrorWithReadableBody() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/forbidden", exchange -> {
            byte[] body = "<html>Request Rate Threshold Exceeded</html>".getBytes();
            exchange.sendResponseHeaders(403, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        SecClient client = new SecClient("Example Capital ops@example.com", 10, Duration.ofSeconds(5), 1, HttpClient.newHttpClient());

        SecHttpException error = assertThrows(SecHttpException.class, () -> client.fetchText(url("/forbidden")));
        assertEquals(403, error.statusCode());
        assertTrue(error.errorBody().contains("Request Rate Threshold Exceeded"));
    }

    @Test
    void archiveUrlUsesSecArchiveRoot() {
        SecClient client = new SecClient("Example Capital ops@example.com", 10, Duration.ofSeconds(5), 1, HttpClient.newHttpClient());

        assertEquals("https://www.sec.gov/Archives/edgar/data/example.txt", client.archiveUrl("/edgar/data/example.txt"));
    }

    private String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private static byte[] gzip(String text) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(output)) {
            gzip.write(text.getBytes());
        }
        return output.toByteArray();
    }
}
