package com.pulseport.member.importing;

import java.util.List;

/** Columns of the member import file (spec Appendix D), in template order. */
public final class ImportColumns {

    public static final String FULL_NAME = "full_name";
    public static final String PHONE = "phone";
    public static final String EMAIL = "email";
    public static final String GENDER = "gender";
    public static final String DATE_OF_BIRTH = "date_of_birth";
    public static final String MEMBERSHIP_PLAN = "membership_plan";
    public static final String MEMBERSHIP_START = "membership_start";
    public static final String MEMBERSHIP_END = "membership_end";
    public static final String AMOUNT_PAID = "amount_paid";
    public static final String NOTES = "notes";

    public static final List<String> ALL = List.of(FULL_NAME, PHONE, EMAIL, GENDER, DATE_OF_BIRTH, MEMBERSHIP_PLAN,
            MEMBERSHIP_START, MEMBERSHIP_END, AMOUNT_PAID, NOTES);
    public static final List<String> REQUIRED = List.of(FULL_NAME, PHONE, EMAIL, MEMBERSHIP_PLAN, MEMBERSHIP_START);

    private static final List<String> LABELS = List.of("Full name", "Phone", "Email", "Gender", "Date of birth", "Membership plan",
            "Membership start", "Membership end", "Amount paid", "Notes");

    /** The columns with their labels, in template order (D82). */
    public static List<com.pulseport.member.dto.ImportCheckDto.Column> columns() {
        java.util.ArrayList<com.pulseport.member.dto.ImportCheckDto.Column> out = new java.util.ArrayList<>();
        for (int i = 0; i < ALL.size(); i++) out.add(new com.pulseport.member.dto.ImportCheckDto.Column(ALL.get(i), LABELS.get(i)));
        return List.copyOf(out);
    }

    /** Rule shown on the instructions sheet of the template, per column. */
    public static final List<String> RULES = List.of(
            "Required. 2 to 120 characters",
            "Required. 10-digit Indian mobile number (+91 or 0 in front is fine); a phone another member uses needs confirmation",
            "Required. Valid email; unique across SYNO",
            "Optional. MALE, FEMALE or OTHER",
            "Optional. YYYY-MM-DD",
            "Required. Exact name of an active membership plan valid at the branch",
            "Required. YYYY-MM-DD",
            "Optional. YYYY-MM-DD; if empty, calculated from the plan duration",
            "Optional. Number, for example 1500 or 1500.50",
            "Optional. Up to 500 characters");

    public static final int MAX_ROWS = 1000;

    private ImportColumns() {}
}
