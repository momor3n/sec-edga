package com.sec_edgar_monitor.sec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

public class SecClient {
    public static final String SEC_ARCHIVE_ROOT = "https://www.sec.gov/Archives/";
    private static final Logger LOGGER = LoggerFactory.getLogger(SecClient.class);
    private static final int MAX_ERROR_BODY_CHARS = 4000;

    private final String userAgent;
    private final Duration delay;
    private final Duration timeout;
    private final int retries;
    private final HttpClient httpClient;
    private long lastRequestAtNanos;

    public SecClient(String userAgent, int rateLimitPerSecond, String caBundle) {
        this(userAgent, rateLimitPerSecond, Duration.ofSeconds(30), 3, buildClient(caBundle));
    }

    public SecClient(String userAgent, int rateLimitPerSecond, Duration timeout, int retries, HttpClient httpClient) {
        if (userAgent == null || userAgent.isBlank()) {
            throw new IllegalArgumentException("sec.user_agent is required, e.g. 'Company Name email@example.com'");
        }
        this.userAgent = userAgent;
        this.delay = Duration.ofNanos(1_000_000_000L / rateLimitPerSecond);
        this.timeout = timeout;
        this.retries = retries;
        this.httpClient = httpClient;
    }

    public String fetchText(String url) throws IOException, InterruptedException {
        byte[] body = fetchBytes(url);
        if (url.endsWith(".gz")) {
            body = gunzip(body);
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    public String archiveUrl(String path) {
        String cleaned = path;
        while (cleaned.startsWith("/")) {
            cleaned = cleaned.substring(1);
        }
        return SEC_ARCHIVE_ROOT + cleaned;
    }

    private byte[] fetchBytes(String url) throws IOException, InterruptedException {
        Exception lastError = null;
        for (int attempt = 0; attempt < retries; attempt++) {
            throttle();
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(timeout)
                    .header("User-Agent", userAgent)
                    .header("Accept-Encoding", "gzip, deflate")
                    .GET()
                    .build();
            try {
                LOGGER.info("SEC request GET {}", url);
                HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
                byte[] body = maybeGunzip(response.body(), response.headers().firstValue("Content-Encoding"));
                if (response.statusCode() >= 400) {
                    String errorBody = errorBody(body);
                    SecHttpException error = new SecHttpException(response.statusCode(), reason(response.statusCode()), errorBody, url);
                    LOGGER.warn("SEC HTTP error {} {} attempt={}/{} url={} body={}",
                            response.statusCode(), error.reason(), attempt + 1, retries, url, errorBody);
                    lastError = error;
                    if (attempt == retries - 1) {
                        break;
                    }
                    Thread.sleep((long) Math.pow(2, attempt) * 1000L);
                    continue;
                }
                LOGGER.info("SEC response {} {} url={} bytes={} encoding={}",
                        response.statusCode(), reason(response.statusCode()), url, body.length,
                        response.headers().firstValue("Content-Encoding").orElse(null));
                return body;
            } catch (IOException error) {
                lastError = error;
                LOGGER.warn("SEC request failed attempt={}/{} url={} error={}", attempt + 1, retries, url, error.toString());
                if (attempt == retries - 1) {
                    break;
                }
                Thread.sleep((long) Math.pow(2, attempt) * 1000L);
            }
        }
        if (lastError instanceof IOException io) {
            throw io;
        }
        if (lastError instanceof InterruptedException interrupted) {
            throw interrupted;
        }
        throw new IOException("SEC request failed");
    }

    private synchronized void throttle() throws InterruptedException {
        long now = System.nanoTime();
        long elapsed = now - lastRequestAtNanos;
        long wait = delay.toNanos() - elapsed;
        if (lastRequestAtNanos != 0 && wait > 0) {
            Thread.sleep(Duration.ofNanos(wait).toMillis());
        }
        lastRequestAtNanos = System.nanoTime();
    }

    private static HttpClient buildClient(String caBundle) {
        HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30));
        if (caBundle != null && !caBundle.isBlank()) {
            try {
                builder.sslContext(sslContext(caBundle));
            } catch (Exception error) {
                throw new IllegalArgumentException("Unable to load sec.ca_bundle " + caBundle, error);
            }
        }
        return builder.build();
    }

    private static SSLContext sslContext(String caBundle) throws Exception {
        CertificateFactory certificateFactory = CertificateFactory.getInstance("X.509");
        Collection<? extends java.security.cert.Certificate> certificates;
        try (var input = Files.newInputStream(Path.of(caBundle))) {
            certificates = certificateFactory.generateCertificates(input);
        }
        KeyStore keyStore = KeyStore.getInstance(KeyStore.getDefaultType());
        keyStore.load(null, null);
        int index = 0;
        for (java.security.cert.Certificate certificate : certificates) {
            keyStore.setCertificateEntry("ca-" + index++, (X509Certificate) certificate);
        }
        TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trustManagerFactory.init(keyStore);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trustManagerFactory.getTrustManagers(), null);
        return context;
    }

    private static byte[] maybeGunzip(byte[] body, Optional<String> encoding) throws IOException {
        if (encoding.map(value -> value.equalsIgnoreCase("gzip")).orElse(false)) {
            return gunzip(body);
        }
        return body;
    }

    private static byte[] gunzip(byte[] body) throws IOException {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(body))) {
            return gzip.readAllBytes();
        }
    }

    private static String errorBody(byte[] body) {
        if (body.length == 0) {
            return "<empty>";
        }
        String text = new String(body, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
        if (text.length() > MAX_ERROR_BODY_CHARS) {
            return text.substring(0, MAX_ERROR_BODY_CHARS) + "...<truncated>";
        }
        return text;
    }

    private static String reason(int statusCode) {
        return switch (statusCode) {
            case 200 -> "OK";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 429 -> "Too Many Requests";
            case 500 -> "Internal Server Error";
            case 503 -> "Service Unavailable";
            default -> "";
        };
    }
}
