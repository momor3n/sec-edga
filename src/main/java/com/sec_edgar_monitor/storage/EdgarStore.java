package com.sec_edgar_monitor.storage;

import com.sec_edgar_monitor.indexes.FilingIndexEntry;
import com.sec_edgar_monitor.scanner.ScanResult;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

public class EdgarStore {
    private final Path dbPath;

    public EdgarStore(Path dbPath) {
        this.dbPath = dbPath;
    }

    public void initialize() throws SQLException, IOException {
        Path parent = dbPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (Connection conn = connect(); Statement statement = conn.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS filings (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        accession_number TEXT NOT NULL UNIQUE,
                        cik TEXT NOT NULL,
                        company_name TEXT NOT NULL,
                        form_type TEXT NOT NULL,
                        filed_date TEXT NOT NULL,
                        filename TEXT NOT NULL,
                        archive_url TEXT NOT NULL,
                        scanned_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        matched INTEGER NOT NULL DEFAULT 0
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS matches (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        filing_id INTEGER NOT NULL UNIQUE,
                        phrase TEXT NOT NULL,
                        snippet TEXT NOT NULL,
                        cusip TEXT,
                        legal_entity_type TEXT,
                        issues_k1 INTEGER NOT NULL,
                        partnership INTEGER NOT NULL,
                        FOREIGN KEY (filing_id) REFERENCES filings(id)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS companies (
                        cik TEXT PRIMARY KEY,
                        entity_name TEXT NOT NULL,
                        cusip TEXT,
                        legal_entity_type TEXT,
                        issues_k1 INTEGER NOT NULL DEFAULT 0,
                        partnership INTEGER NOT NULL DEFAULT 0,
                        first_filed_date TEXT NOT NULL,
                        last_filed_date TEXT NOT NULL
                    )
                    """);
        }
    }

    public void recordScan(FilingIndexEntry entry, String archiveUrl, ScanResult scan) throws SQLException {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement insert = conn.prepareStatement("""
                        INSERT OR IGNORE INTO filings (
                            accession_number, cik, company_name, form_type, filed_date,
                            filename, archive_url, matched
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """)) {
                    bindFiling(insert, entry, archiveUrl, scan.matched());
                    insert.executeUpdate();
                }
                try (PreparedStatement update = conn.prepareStatement("""
                        UPDATE filings SET
                            cik = ?,
                            company_name = ?,
                            form_type = ?,
                            filed_date = ?,
                            filename = ?,
                            archive_url = ?,
                            scanned_at = CURRENT_TIMESTAMP,
                            matched = ?
                        WHERE accession_number = ?
                        """)) {
                    update.setString(1, entry.cik());
                    update.setString(2, entry.companyName());
                    update.setString(3, entry.formType());
                    update.setString(4, entry.filedDate().toString());
                    update.setString(5, entry.filename());
                    update.setString(6, archiveUrl);
                    update.setInt(7, scan.matched() ? 1 : 0);
                    update.setString(8, entry.accessionNumber());
                    update.executeUpdate();
                }
                long filingId = filingId(conn, entry.accessionNumber());
                if (!scan.matched()) {
                    try (PreparedStatement delete = conn.prepareStatement("DELETE FROM matches WHERE filing_id = ?")) {
                        delete.setLong(1, filingId);
                        delete.executeUpdate();
                    }
                    conn.commit();
                    return;
                }
                try (PreparedStatement insert = conn.prepareStatement("""
                        INSERT OR IGNORE INTO matches (
                            filing_id, phrase, snippet, cusip, legal_entity_type, issues_k1, partnership
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """)) {
                    bindMatch(insert, filingId, scan);
                    insert.executeUpdate();
                }
                try (PreparedStatement update = conn.prepareStatement("""
                        UPDATE matches SET
                            phrase = ?,
                            snippet = ?,
                            cusip = ?,
                            legal_entity_type = ?,
                            issues_k1 = ?,
                            partnership = ?
                        WHERE filing_id = ?
                        """)) {
                    update.setString(1, scan.phrase());
                    update.setString(2, scan.snippet());
                    update.setString(3, scan.cusip());
                    update.setString(4, scan.legalEntityType());
                    update.setInt(5, scan.issuesK1() ? 1 : 0);
                    update.setInt(6, scan.partnership() ? 1 : 0);
                    update.setLong(7, filingId);
                    update.executeUpdate();
                }
                upsertCompany(conn, entry, scan);
                conn.commit();
            } catch (SQLException error) {
                conn.rollback();
                throw error;
            }
        }
    }

    public boolean alreadyScanned(String accessionNumber) throws SQLException {
        try (Connection conn = connect();
             PreparedStatement statement = conn.prepareStatement("SELECT 1 FROM filings WHERE accession_number = ?")) {
            statement.setString(1, accessionNumber);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    public List<Map<String, Object>> flaggedCompanies() throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = connect();
             Statement statement = conn.createStatement();
             ResultSet rs = statement.executeQuery("""
                     SELECT
                         c.cik, c.entity_name, c.cusip, c.legal_entity_type,
                         c.issues_k1, c.partnership, c.first_filed_date, c.last_filed_date,
                         f.form_type, f.archive_url, m.snippet
                     FROM companies c
                     JOIN filings f ON f.cik = c.cik
                     JOIN matches m ON m.filing_id = f.id
                     WHERE f.filed_date = (
                         SELECT MAX(f2.filed_date)
                         FROM filings f2
                         WHERE f2.cik = c.cik AND f2.matched = 1
                     )
                     ORDER BY c.last_filed_date DESC, c.entity_name ASC
                     """)) {
            ResultSetMetaData metaData = rs.getMetaData();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= metaData.getColumnCount(); i++) {
                    row.put(metaData.getColumnLabel(i), rs.getObject(i));
                }
                rows.add(row);
            }
        }
        return rows;
    }

    public void exportFlaggedCompanies(Path outputPath) throws SQLException, IOException {
        Path parent = outputPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        List<String> fieldNames = List.of(
                "cik", "entity_name", "cusip", "legal_entity_type", "issues_k1", "partnership",
                "first_filed_date", "last_filed_date", "form_type", "archive_url", "snippet"
        );
        try (BufferedWriter writer = Files.newBufferedWriter(outputPath)) {
            writer.write(String.join(",", fieldNames));
            writer.newLine();
            for (Map<String, Object> row : flaggedCompanies()) {
                StringJoiner joiner = new StringJoiner(",");
                for (String field : fieldNames) {
                    joiner.add(csv(row.get(field)));
                }
                writer.write(joiner.toString());
                writer.newLine();
            }
        }
    }

    public Connection connect() throws SQLException {
        Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
        try (Statement statement = conn.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
        }
        return conn;
    }

    private static void bindFiling(PreparedStatement statement, FilingIndexEntry entry, String archiveUrl, boolean matched) throws SQLException {
        statement.setString(1, entry.accessionNumber());
        statement.setString(2, entry.cik());
        statement.setString(3, entry.companyName());
        statement.setString(4, entry.formType());
        statement.setString(5, entry.filedDate().toString());
        statement.setString(6, entry.filename());
        statement.setString(7, archiveUrl);
        statement.setInt(8, matched ? 1 : 0);
    }

    private static void bindMatch(PreparedStatement statement, long filingId, ScanResult scan) throws SQLException {
        statement.setLong(1, filingId);
        statement.setString(2, scan.phrase());
        statement.setString(3, scan.snippet());
        statement.setString(4, scan.cusip());
        statement.setString(5, scan.legalEntityType());
        statement.setInt(6, scan.issuesK1() ? 1 : 0);
        statement.setInt(7, scan.partnership() ? 1 : 0);
    }

    private static long filingId(Connection conn, String accessionNumber) throws SQLException {
        try (PreparedStatement statement = conn.prepareStatement("SELECT id FROM filings WHERE accession_number = ?")) {
            statement.setString(1, accessionNumber);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("Missing filing " + accessionNumber);
                }
                return rows.getLong(1);
            }
        }
    }

    private static void upsertCompany(Connection conn, FilingIndexEntry entry, ScanResult scan) throws SQLException {
        try (PreparedStatement existing = conn.prepareStatement("SELECT 1 FROM companies WHERE cik = ?")) {
            existing.setString(1, entry.cik());
            try (ResultSet rows = existing.executeQuery()) {
                if (!rows.next()) {
                    try (PreparedStatement insert = conn.prepareStatement("""
                            INSERT INTO companies (
                                cik, entity_name, cusip, legal_entity_type, issues_k1, partnership,
                                first_filed_date, last_filed_date
                            )
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                            """)) {
                        insert.setString(1, entry.cik());
                        insert.setString(2, entry.companyName());
                        insert.setString(3, scan.cusip());
                        insert.setString(4, scan.legalEntityType());
                        insert.setInt(5, scan.issuesK1() ? 1 : 0);
                        insert.setInt(6, scan.partnership() ? 1 : 0);
                        insert.setString(7, entry.filedDate().toString());
                        insert.setString(8, entry.filedDate().toString());
                        insert.executeUpdate();
                    }
                    return;
                }
            }
        }
        try (PreparedStatement update = conn.prepareStatement("""
                UPDATE companies SET
                    entity_name = ?,
                    cusip = COALESCE(?, cusip),
                    legal_entity_type = COALESCE(?, legal_entity_type),
                    issues_k1 = CASE WHEN ? = 1 THEN 1 ELSE issues_k1 END,
                    partnership = CASE WHEN ? = 1 THEN 1 ELSE partnership END,
                    first_filed_date = MIN(first_filed_date, ?),
                    last_filed_date = MAX(last_filed_date, ?)
                WHERE cik = ?
                """)) {
            update.setString(1, entry.companyName());
            update.setString(2, scan.cusip());
            update.setString(3, scan.legalEntityType());
            update.setInt(4, scan.issuesK1() ? 1 : 0);
            update.setInt(5, scan.partnership() ? 1 : 0);
            update.setString(6, entry.filedDate().toString());
            update.setString(7, entry.filedDate().toString());
            update.setString(8, entry.cik());
            update.executeUpdate();
        }
    }

    private static String csv(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
