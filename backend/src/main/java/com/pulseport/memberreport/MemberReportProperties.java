package com.pulseport.memberreport;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits of the member reports job (D97), to stay inside the free tiers.
 *
 * @param aiPerRun          reports the AI may write per job run (also within the platform AI daily cap); the
 *                          rest wait for the next run, and on the last catch-up day get the rules text
 * @param emailsPerRun      report emails sent per job run (within the mail provider's free quota); the rest go
 *                          out on later runs
 * @param aiMaxOutputTokens the AI's output limit for one report (Hindi needs more tokens than English)
 */
@ConfigurationProperties(prefix = "pulseport.member-reports")
public record MemberReportProperties(Integer aiPerRun, Integer emailsPerRun, Integer aiMaxOutputTokens) {

    public MemberReportProperties {
        if (aiPerRun == null) aiPerRun = 30;
        if (emailsPerRun == null) emailsPerRun = 100;
        if (aiMaxOutputTokens == null) aiMaxOutputTokens = 700;
    }
}
