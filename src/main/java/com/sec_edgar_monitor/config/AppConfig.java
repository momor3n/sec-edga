package com.sec_edgar_monitor.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AppConfig {
    public static final String DEFAULT_CONFIG_PATH = "config/edgar.properties";
    public static final String USER_AGENT_KEY = "sec.user_agent";
    public static final String RATE_LIMIT_KEY = "sec.rate_limit_per_second";
    public static final String CA_BUNDLE_KEY = "sec.ca_bundle";

    private AppConfig() {
    }

    public static Map<String, String> loadProperties(Path path) throws IOException {
        if (!Files.exists(path)) {
            return Map.of();
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String rawLine : Files.readAllLines(path)) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) {
                continue;
            }
            int index = separatorIndex(line);
            if (index < 0) {
                values.put(line, "");
            } else {
                values.put(line.substring(0, index).trim(), line.substring(index + 1).trim());
            }
        }
        return values;
    }

    public static String requireUserAgent(Map<String, String> properties) {
        String userAgent = properties.getOrDefault(USER_AGENT_KEY, "").trim();
        if (userAgent.isEmpty()) {
            throw new IllegalArgumentException(
                    "Missing required property '%s' in config file. Example: %s=Your Company Name admin@example.com"
                            .formatted(USER_AGENT_KEY, USER_AGENT_KEY)
            );
        }
        return userAgent;
    }

    public static int rateLimitPerSecond(Map<String, String> properties) {
        String value = properties.getOrDefault(RATE_LIMIT_KEY, "").trim();
        if (value.isEmpty()) {
            return 8;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(RATE_LIMIT_KEY + " must be an integer", error);
        }
        if (parsed <= 0 || parsed > 10) {
            throw new IllegalArgumentException(RATE_LIMIT_KEY + " must be between 1 and 10");
        }
        return parsed;
    }

    public static String caBundle(Map<String, String> properties) {
        String value = properties.getOrDefault(CA_BUNDLE_KEY, "").trim();
        return value.isEmpty() ? null : value;
    }

    private static int separatorIndex(String line) {
        int equals = line.indexOf('=');
        int colon = line.indexOf(':');
        if (equals < 0) {
            return colon;
        }
        if (colon < 0) {
            return equals;
        }
        return Math.min(equals, colon);
    }
}
