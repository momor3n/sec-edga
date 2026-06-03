package com.sec_edgar_monitor;

import com.sec_edgar_monitor.config.AppConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConfigTest {
    @TempDir
    Path tempDir;

    @Test
    void loadPropertiesReadsSecUserAgent() throws Exception {
        Path configPath = tempDir.resolve("edgar.properties");
        Files.writeString(configPath, """
                # SEC access configuration
                sec.user_agent = Example Capital ops@example.com
                sec.rate_limit_per_second=7
                sec.ca_bundle=/tmp/cacert.pem
                """);

        Map<String, String> config = AppConfig.loadProperties(configPath);

        assertEquals("Example Capital ops@example.com", config.get("sec.user_agent"));
        assertEquals("7", config.get("sec.rate_limit_per_second"));
        assertEquals("/tmp/cacert.pem", config.get("sec.ca_bundle"));
    }

    @Test
    void loadPropertiesSupportsColonSeparator() throws Exception {
        Path configPath = tempDir.resolve("edgar.properties");
        Files.writeString(configPath, "sec.user_agent: Example Capital ops@example.com\n");

        assertEquals("Example Capital ops@example.com", AppConfig.loadProperties(configPath).get("sec.user_agent"));
    }

    @Test
    void requireUserAgentFailsWhenMissing() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> AppConfig.requireUserAgent(Map.of()));
        assertTrue(error.getMessage().contains("sec.user_agent"));
    }

    @Test
    void rateLimitMustBeBetweenOneAndTen() {
        assertEquals(8, AppConfig.rateLimitPerSecond(Map.of()));
        assertEquals(6, AppConfig.rateLimitPerSecond(Map.of("sec.rate_limit_per_second", "6")));
        assertThrows(IllegalArgumentException.class, () -> AppConfig.rateLimitPerSecond(Map.of("sec.rate_limit_per_second", "11")));
        assertThrows(IllegalArgumentException.class, () -> AppConfig.rateLimitPerSecond(Map.of("sec.rate_limit_per_second", "abc")));
    }
}
