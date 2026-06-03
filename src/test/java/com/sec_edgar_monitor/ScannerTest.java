package com.sec_edgar_monitor;

import com.sec_edgar_monitor.scanner.ScanResult;
import com.sec_edgar_monitor.scanner.Scanner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScannerTest {
    @Test
    void scanFilingTextFindsPhraseAndExtractsAttributes() {
        String text = """
                ACME ENERGY LP is a Delaware limited partnership.
                The common units are identified by CUSIP 00123A456.
                Investors in this publicly traded partnership should expect to receive
                a Schedule K-1 after the end of the taxable year.
                """;

        ScanResult result = Scanner.scanFilingText(text);

        assertTrue(result.matched());
        assertEquals("publicly traded partnership", result.phrase());
        assertTrue(result.snippet().toLowerCase().contains("publicly traded partnership"));
        assertEquals("00123A456", result.cusip());
        assertEquals("limited partnership", result.legalEntityType());
        assertTrue(result.issuesK1());
        assertTrue(result.partnership());
    }

    @Test
    void scanFilingTextLeavesUnknownAttributesEmpty() {
        ScanResult result = Scanner.scanFilingText("The issuer mentions a PUBLICLY TRADED PARTNERSHIP risk factor.");

        assertTrue(result.matched());
        assertNull(result.cusip());
        assertNull(result.legalEntityType());
        assertFalse(result.issuesK1());
        assertTrue(result.partnership());
    }

    @Test
    void scanFilingTextIgnoresAbsentPhrase() {
        assertFalse(Scanner.scanFilingText("This filing discusses tax risks without the target phrase.").matched());
    }
}
