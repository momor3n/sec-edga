package com.sec_edgar_monitor.indexes;

import java.time.LocalDate;

public record FilingIndexEntry(
        String cik,
        String companyName,
        String formType,
        LocalDate filedDate,
        String filename
) {
    public String accessionNumber() {
        String base = filename.substring(filename.lastIndexOf('/') + 1);
        return base.endsWith(".txt") ? base.substring(0, base.length() - 4) : base;
    }
}
