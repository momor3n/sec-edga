package com.sec_edgar_monitor.forms;

import java.util.Locale;
import java.util.Set;

public final class Forms {
    private static final Set<String> TEN_K_FORMS = Set.of("10-K", "10-K/A", "10-KT", "10-KT/A", "10-K405", "10-K405/A");

    private Forms() {
    }

    public static String normalizeForm(String formType) {
        return formType == null ? "" : formType.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean isTargetForm(String formType) {
        String form = normalizeForm(formType);
        return TEN_K_FORMS.contains(form) || form.equals("S-1") || form.equals("S-1/A") || form.startsWith("424B");
    }
}
