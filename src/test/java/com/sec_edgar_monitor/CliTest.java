package com.sec_edgar_monitor;

import com.sec_edgar_monitor.cli.Main;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CliTest {
    @TempDir
    Path tempDir;

    @Test
    void initDbAndExportCommandsWorkAgainstTemporaryDatabase() throws Exception {
        Path db = tempDir.resolve("edgar.sqlite");
        Path csv = tempDir.resolve("flagged.csv");

        assertEquals(0, Main.run(new String[]{"--db", db.toString(), "init-db"}));
        assertTrue(Files.exists(db));

        assertEquals(0, Main.run(new String[]{"--db", db.toString(), "export", "--output", csv.toString()}));
        assertTrue(Files.readString(csv).startsWith("cik,entity_name,cusip,legal_entity_type,issues_k1,partnership"));
    }

    @Test
    void monitorRequiresConfigUserAgent() {
        Path db = tempDir.resolve("edgar.sqlite");
        Path missingConfig = tempDir.resolve("missing.properties");

        assertEquals(1, Main.run(new String[]{"--db", db.toString(), "--config", missingConfig.toString(), "monitor", "--date", "2026-05-30"}));
    }

    @Test
    void rejectsUnknownCommand() {
        assertEquals(1, Main.run(new String[]{"bogus"}));
    }
}
