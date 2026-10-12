package com.pulseport.report;

import java.util.Arrays;
import java.util.Optional;

/** The owner reports (spec 9.6: members, renewals, branch-summary, activity) by their URL slug. */
public enum ReportType {
    MEMBERS("members", "Members"),
    RENEWALS("renewals", "Renewals due"),
    BRANCH_SUMMARY("branch-summary", "Branch summary"),
    ACTIVITY("activity", "Member activity");

    private final String slug;
    private final String title;

    ReportType(String slug, String title) {
        this.slug = slug;
        this.title = title;
    }

    public String slug() {
        return slug;
    }

    public String title() {
        return title;
    }

    public static Optional<ReportType> fromSlug(String slug) {
        return Arrays.stream(values()).filter(t -> t.slug.equals(slug)).findFirst();
    }
}
