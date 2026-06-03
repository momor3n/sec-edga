package com.sec_edgar_monitor;

import com.sec_edgar_monitor.indexes.FilingIndexEntry;
import com.sec_edgar_monitor.scanner.ScanResult;
import com.sec_edgar_monitor.storage.EdgarStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StorageExportTest {
    @TempDir
    Path tempDir;

    @Test
    void storeUpsertsFilingAndMatchIdempotently() throws Exception {
        EdgarStore store = new EdgarStore(tempDir.resolve("edgar.sqlite"));
        store.initialize();
        FilingIndexEntry entry = entry("10-K", LocalDate.of(2026, 3, 31), "0000950170-26-040123.txt");
        ScanResult scan = new ScanResult(
                true,
                "publicly traded partnership",
                "ACME is a publicly traded partnership.",
                "00123A456",
                "limited partnership",
                true,
                true
        );

        store.recordScan(entry, "https://www.sec.gov/Archives/example.txt", scan);
        store.recordScan(entry, "https://www.sec.gov/Archives/example.txt", scan);

        List<Map<String, Object>> rows = store.flaggedCompanies();
        assertEquals(1, rows.size());
        assertEquals("1000045", rows.getFirst().get("cik"));
        assertEquals("ACME ENERGY LP", rows.getFirst().get("entity_name"));
        assertEquals("00123A456", rows.getFirst().get("cusip"));
        assertEquals(1, rows.getFirst().get("issues_k1"));
        assertEquals(1, rows.getFirst().get("partnership"));
    }

    @Test
    void exportFlaggedCompaniesWritesCsv() throws Exception {
        EdgarStore store = new EdgarStore(tempDir.resolve("edgar.sqlite"));
        store.initialize();
        store.recordScan(
                entry("424B5", LocalDate.of(2026, 4, 1), "0000950170-26-040124.txt"),
                "https://www.sec.gov/Archives/example.txt",
                new ScanResult(true, "publicly traded partnership", "ACME is a publicly traded partnership.", null, null, false, true)
        );

        Path csvPath = tempDir.resolve("flagged.csv");
        store.exportFlaggedCompanies(csvPath);

        String content = Files.readString(csvPath);
        assertTrue(content.contains("cik,entity_name,cusip,legal_entity_type,issues_k1,partnership"));
        assertTrue(content.contains("1000045,ACME ENERGY LP"));
    }

    @Test
    void storeEnforcesMatchForeignKey() throws Exception {
        EdgarStore store = new EdgarStore(tempDir.resolve("edgar.sqlite"));
        store.initialize();

        try (var conn = store.connect(); var statement = conn.createStatement()) {
            try (var rs = statement.executeQuery("PRAGMA foreign_keys")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1));
            }
            SQLException error = assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO matches (
                        filing_id, phrase, snippet, issues_k1, partnership
                    )
                    VALUES (999, 'publicly traded partnership', 'snippet', 0, 1)
                    """));
            assertTrue(error.getMessage().contains("FOREIGN KEY"));
        }
    }

    private static FilingIndexEntry entry(String form, LocalDate date, String file) {
        return new FilingIndexEntry("1000045", "ACME ENERGY LP", form, date, "edgar/data/1000045/" + file);
    }
}
