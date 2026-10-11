package com.pulseport.report;

/**
 * Text written into generated spreadsheets. A cell starting with =, +, - or @ (or a tab or
 * carriage return) is prefixed with an apostrophe so Excel shows it as text instead of running it
 * as a formula (CSV/formula injection).
 */
public final class SpreadsheetText {

    private SpreadsheetText() {}

    public static String safe(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r'
                ? "'" + value : value;
    }
}
