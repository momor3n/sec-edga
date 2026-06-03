package com.sec_edgar_monitor.scanner;

public record ScanResult(
        boolean matched,
        String phrase,
        String snippet,
        String cusip,
        String legalEntityType,
        boolean issuesK1,
        boolean partnership
) {
    public static ScanResult noMatch() {
        return new ScanResult(false, null, null, null, null, false, false);
    }
}
