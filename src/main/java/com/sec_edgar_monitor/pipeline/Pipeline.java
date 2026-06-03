package com.sec_edgar_monitor.pipeline;

import com.sec_edgar_monitor.indexes.FilingIndexEntry;
import com.sec_edgar_monitor.indexes.Indexes;
import com.sec_edgar_monitor.scanner.ScanResult;
import com.sec_edgar_monitor.scanner.Scanner;
import com.sec_edgar_monitor.sec.SecClient;
import com.sec_edgar_monitor.sec.SecHttpException;
import com.sec_edgar_monitor.storage.EdgarStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.util.List;

public final class Pipeline {
    private static final Logger LOGGER = LoggerFactory.getLogger(Pipeline.class);

    private Pipeline() {
    }

    public static int runMonitor(EdgarStore store, SecClient client, LocalDate day, boolean rescan) throws Exception {
        store.initialize();
        String indexUrl = client.archiveUrl(Indexes.dailyMasterIndexPath(day));
        LOGGER.info("Loading daily SEC index date={} url={}", day, indexUrl);
        String indexText;
        try {
            indexText = client.fetchText(indexUrl);
        } catch (SecHttpException error) {
            if (isUnavailableSecIndex(error)) {
                LOGGER.warn("SEC daily index unavailable date={} url={}", day, indexUrl);
                return 0;
            }
            throw error;
        }
        return scanIndexText(store, client::fetchText, indexText, rescan);
    }

    public static int runBackfill(EdgarStore store, SecClient client, int years, LocalDate today, boolean rescan) throws Exception {
        store.initialize();
        LocalDate anchor = today == null ? LocalDate.now() : today;
        int startYear = anchor.getYear() - years + 1;
        int total = 0;
        for (int year = startYear; year <= anchor.getYear(); year++) {
            for (int quarter = 1; quarter <= 4; quarter++) {
                int currentQuarter = ((anchor.getMonthValue() - 1) / 3) + 1;
                if (year == anchor.getYear() && quarter > currentQuarter) {
                    continue;
                }
                String indexUrl = client.archiveUrl(Indexes.quarterlyMasterIndexPath(year, quarter));
                LOGGER.info("Loading quarterly SEC index year={} quarter={} url={}", year, quarter, indexUrl);
                total += scanIndexText(store, client::fetchText, client.fetchText(indexUrl), rescan);
            }
        }
        return total;
    }

    public static int runRecentDailyMonitor(EdgarStore store, SecClient client, int days, LocalDate today, boolean rescan) throws Exception {
        LocalDate anchor = today == null ? LocalDate.now() : today;
        int total = 0;
        for (int offset = 0; offset < days; offset++) {
            total += runMonitor(store, client, anchor.minusDays(offset), rescan);
        }
        return total;
    }

    public static int scanIndexText(EdgarStore store, TextFetcher client, String indexText, boolean rescan) throws Exception {
        int scanned = 0;
        List<FilingIndexEntry> entries = Indexes.parseMasterIndex(indexText);
        LOGGER.info("Parsed {} target filings from SEC index", entries.size());
        for (FilingIndexEntry entry : entries) {
            if (!rescan && store.alreadyScanned(entry.accessionNumber())) {
                LOGGER.debug("Skipping already-scanned filing {}", entry.accessionNumber());
                continue;
            }
            String url = Indexes.rawFilingUrl(entry);
            LOGGER.info(
                    "Scanning {} filing {} cik={} company={} filed_date={}",
                    entry.formType(),
                    entry.accessionNumber(),
                    entry.cik(),
                    entry.companyName(),
                    entry.filedDate()
            );
            ScanResult scan = Scanner.scanFilingText(client.fetchText(url));
            store.recordScan(entry, url, scan);
            if (scan.matched()) {
                LOGGER.info("Matched phrase in filing {} company={}", entry.accessionNumber(), entry.companyName());
            } else {
                LOGGER.debug("No match in filing {}", entry.accessionNumber());
            }
            scanned++;
        }
        LOGGER.info("Completed SEC index scan scanned={} skipped={}", scanned, entries.size() - scanned);
        return scanned;
    }

    public static boolean isUnavailableSecIndex(SecHttpException error) {
        return error.statusCode() == 403 && error.errorBody().contains("AccessDenied");
    }
}
