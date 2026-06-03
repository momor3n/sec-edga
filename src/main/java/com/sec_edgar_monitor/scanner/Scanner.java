package com.sec_edgar_monitor.scanner;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Scanner {
    private static final String TARGET_PHRASE = "publicly traded partnership";
    private static final Pattern CUSIP = Pattern.compile("\\bCUSIP(?:\\s+(?:No\\.?|Number))?\\s*[:#]?\\s*([0-9A-Z]{6,9})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern K1 = Pattern.compile("\\b(?:Schedule\\s+)?K-?1\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PARTNERSHIP = Pattern.compile("\\bpartnership\\b", Pattern.CASE_INSENSITIVE);
    private static final List<EntityPattern> ENTITY_PATTERNS = List.of(
            new EntityPattern("master limited partnership", Pattern.compile("\\bmaster limited partnership\\b", Pattern.CASE_INSENSITIVE)),
            new EntityPattern("limited partnership", Pattern.compile("\\blimited partnership\\b", Pattern.CASE_INSENSITIVE)),
            new EntityPattern("limited liability company", Pattern.compile("\\blimited liability company\\b", Pattern.CASE_INSENSITIVE))
    );

    private Scanner() {
    }

    public static ScanResult scanFilingText(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        int index = lower.indexOf(TARGET_PHRASE);
        if (index < 0) {
            return ScanResult.noMatch();
        }
        return new ScanResult(
                true,
                TARGET_PHRASE,
                snippet(text, index, TARGET_PHRASE.length()),
                cusip(text),
                legalEntityType(text),
                K1.matcher(text).find(),
                PARTNERSHIP.matcher(text).find()
        );
    }

    private static String snippet(String text, int start, int phraseLength) {
        int begin = Math.max(0, start - 180);
        int end = Math.min(text.length(), start + phraseLength + 180);
        return text.substring(begin, end).replaceAll("\\s+", " ").trim();
    }

    private static String cusip(String text) {
        Matcher matcher = CUSIP.matcher(text);
        return matcher.find() ? matcher.group(1).toUpperCase(Locale.ROOT) : null;
    }

    private static String legalEntityType(String text) {
        for (EntityPattern pattern : ENTITY_PATTERNS) {
            if (pattern.pattern().matcher(text).find()) {
                return pattern.label();
            }
        }
        return null;
    }

    private record EntityPattern(String label, Pattern pattern) {
    }
}
