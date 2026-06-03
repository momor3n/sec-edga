package com.sec_edgar_monitor;

import com.sec_edgar_monitor.indexes.FilingIndexEntry;
import com.sec_edgar_monitor.indexes.Indexes;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IndexParserTest {
    @Test
    void parseMasterIndexFiltersTargetFormsAndDates() {
        String indexText = """
                Description:           Master Index of EDGAR Dissemination Feed
                CIK|Company Name|Form Type|Date Filed|Filename
                1000045|NICHOLAS FINANCIAL INC|10-K|2026-03-31|edgar/data/1000045/0000950170-26-040123.txt
                1000046|OTHER CO|10-Q|2026-03-31|edgar/data/1000046/0000950170-26-040124.txt
                1000047|IPO CO|S-1/A|2026-04-01|edgar/data/1000047/0000950170-26-040125.txt
                """;

        List<FilingIndexEntry> entries = Indexes.parseMasterIndex(indexText);

        assertEquals(List.of(
                new FilingIndexEntry("1000045", "NICHOLAS FINANCIAL INC", "10-K", LocalDate.of(2026, 3, 31), "edgar/data/1000045/0000950170-26-040123.txt"),
                new FilingIndexEntry("1000047", "IPO CO", "S-1/A", LocalDate.of(2026, 4, 1), "edgar/data/1000047/0000950170-26-040125.txt")
        ), entries);
    }

    @Test
    void parseMasterIndexAcceptsCompactSecDates() {
        String indexText = """
                CIK|Company Name|Form Type|Date Filed|Filename
                1000045|NICHOLAS FINANCIAL INC|10-K|20260529|edgar/data/1000045/0000950170-26-040123.txt
                """;

        assertEquals(LocalDate.of(2026, 5, 29), Indexes.parseMasterIndex(indexText).getFirst().filedDate());
    }

    @Test
    void rawFilingUrlUsesSecArchiveRoot() {
        FilingIndexEntry entry = new FilingIndexEntry(
                "1000045",
                "NICHOLAS FINANCIAL INC",
                "10-K",
                LocalDate.of(2026, 3, 31),
                "edgar/data/1000045/0000950170-26-040123.txt"
        );

        assertEquals("https://www.sec.gov/Archives/edgar/data/1000045/0000950170-26-040123.txt", Indexes.rawFilingUrl(entry));
    }
}
