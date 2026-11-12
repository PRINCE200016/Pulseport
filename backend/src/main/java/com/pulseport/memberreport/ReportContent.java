package com.pulseport.memberreport;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Pulsy's text of a member report (D97), in the report's language: what went well, the mistakes,
 * what to fix next period and exactly three concrete actions. Stored as JSON.
 */
@Schema(name = "MemberReportContent")
public record ReportContent(String wentWell, String mistakes, String fixNext, List<String> actions) {

    static final int MAX_SECTION = 400;
    static final int MAX_ACTION = 140;

    /** The schema check for the AI's answer: every section present and short, exactly three short actions. */
    public boolean valid() {
        return ok(wentWell, MAX_SECTION) && ok(mistakes, MAX_SECTION) && ok(fixNext, MAX_SECTION)
                && actions != null && actions.size() == 3 && actions.stream().allMatch(a -> ok(a, MAX_ACTION));
    }

    private static boolean ok(String text, int max) {
        return text != null && !text.isBlank() && text.strip().length() <= max;
    }

    public ReportContent stripped() {
        return new ReportContent(wentWell.strip(), mistakes.strip(), fixNext.strip(), actions.stream().map(String::strip).toList());
    }
}
