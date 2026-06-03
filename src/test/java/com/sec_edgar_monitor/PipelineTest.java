package com.sec_edgar_monitor;

import com.sec_edgar_monitor.pipeline.Pipeline;
import com.sec_edgar_monitor.sec.SecHttpException;
import com.sec_edgar_monitor.storage.EdgarStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PipelineTest {
    @TempDir
    Path tempDir;

    @Test
    void scanIndexTextScansAndSkipsAlreadyScannedFilings() throws Exception {
        String indexText = """
                CIK|Company Name|Form Type|Date Filed|Filename
                1000045|ACME ENERGY LP|10-K|2026-03-31|edgar/data/1000045/0000950170-26-040123.txt
                """;
        EdgarStore store = new EdgarStore(tempDir.resolve("edgar.sqlite"));
        store.initialize();
        Map<String, String> responses = new HashMap<>();
        responses.put("https://www.sec.gov/Archives/edgar/data/1000045/0000950170-26-040123.txt", "This filing mentions publicly traded partnership.");

        assertEquals(1, Pipeline.scanIndexText(store, responses::get, indexText, false));
        assertEquals(0, Pipeline.scanIndexText(store, responses::get, indexText, false));
        assertEquals(1, Pipeline.scanIndexText(store, responses::get, indexText, true));
    }

    @Test
    void unavailableDailyIndexDetectionRequiresAccessDenied() {
        assertEquals(true, Pipeline.isUnavailableSecIndex(new SecHttpException(403, "Forbidden", "<Code>AccessDenied</Code>", "url")));
        assertEquals(false, Pipeline.isUnavailableSecIndex(new SecHttpException(403, "Forbidden", "Request Rate Threshold Exceeded", "url")));
        assertEquals(false, Pipeline.isUnavailableSecIndex(new SecHttpException(404, "Not Found", "<Code>AccessDenied</Code>", "url")));
    }
}
