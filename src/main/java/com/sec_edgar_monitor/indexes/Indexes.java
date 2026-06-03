package com.sec_edgar_monitor.indexes;

import com.sec_edgar_monitor.forms.Forms;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class Indexes {
    public static final String ARCHIVE_ROOT = "https://www.sec.gov/Archives/";

    private Indexes() {
    }

    public static List<FilingIndexEntry> parseMasterIndex(String indexText) {
        List<FilingIndexEntry> entries = new ArrayList<>();
        for (String rawLine : indexText.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("Description:") || line.startsWith("CIK|")) {
                continue;
            }
            String[] parts = line.split("\\|", -1);
            if (parts.length != 5) {
                continue;
            }
            String cik = parts[0].trim();
            String companyName = parts[1].trim();
            String formType = parts[2].trim();
            if (!Forms.isTargetForm(formType)) {
                continue;
            }
            entries.add(new FilingIndexEntry(cik, companyName, formType, parseSecDate(parts[3].trim()), parts[4].trim()));
        }
        return entries;
    }

    public static LocalDate parseSecDate(String value) {
        String trimmed = value.trim();
        if (trimmed.length() == 8 && trimmed.chars().allMatch(Character::isDigit)) {
            return LocalDate.of(
                    Integer.parseInt(trimmed.substring(0, 4)),
                    Integer.parseInt(trimmed.substring(4, 6)),
                    Integer.parseInt(trimmed.substring(6, 8))
            );
        }
        return LocalDate.parse(trimmed);
    }

    public static String rawFilingUrl(FilingIndexEntry entry) {
        String filename = entry.filename();
        while (filename.startsWith("/")) {
            filename = filename.substring(1);
        }
        if (filename.startsWith("Archives/")) {
            filename = filename.substring("Archives/".length());
        }
        return ARCHIVE_ROOT + filename;
    }

    public static String dailyMasterIndexPath(LocalDate day) {
        int quarter = ((day.getMonthValue() - 1) / 3) + 1;
        return "edgar/daily-index/%d/QTR%d/master.%04d%02d%02d.idx".formatted(
                day.getYear(),
                quarter,
                day.getYear(),
                day.getMonthValue(),
                day.getDayOfMonth()
        );
    }

    public static String quarterlyMasterIndexPath(int year, int quarter) {
        return "edgar/full-index/%d/QTR%d/master.idx".formatted(year, quarter);
    }
}
