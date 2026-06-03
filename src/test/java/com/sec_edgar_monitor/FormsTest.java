package com.sec_edgar_monitor;

import com.sec_edgar_monitor.forms.Forms;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormsTest {
    @Test
    void targetFormIncludesRequestedFamilies() {
        assertTrue(Forms.isTargetForm("10-K"));
        assertTrue(Forms.isTargetForm("10-K/A"));
        assertTrue(Forms.isTargetForm("10-KT"));
        assertTrue(Forms.isTargetForm("S-1"));
        assertTrue(Forms.isTargetForm("S-1/A"));
        assertTrue(Forms.isTargetForm("424B2"));
        assertTrue(Forms.isTargetForm("424B5"));
    }

    @Test
    void targetFormExcludesUnrelatedForms() {
        assertFalse(Forms.isTargetForm("10-Q"));
        assertFalse(Forms.isTargetForm("8-K"));
        assertFalse(Forms.isTargetForm("S-3"));
        assertFalse(Forms.isTargetForm("424H"));
    }
}
