package com.pulseport.welcome;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code pulseport.marketing.*} (W3, D44): where PulsePort's own ads in welcome kits, emails and gym
 * pages point, and the support contacts printed in them. Environment variables PULSEPORT_WEBSITE_URL,
 * PULSEPORT_SUPPORT_EMAIL and PULSEPORT_SUPPORT_PHONE; the website defaults to the public app URL.
 */
@ConfigurationProperties(prefix = "pulseport.marketing")
public record MarketingProperties(String website, String supportEmail, String supportPhone) {

    public MarketingProperties {
        website = website == null || website.isBlank() ? "https://pulseport.app" : website.replaceAll("/+$", "");
        supportEmail = supportEmail == null || supportEmail.isBlank() ? null : supportEmail.trim();
        supportPhone = supportPhone == null || supportPhone.isBlank() ? null : supportPhone.trim();
    }

    /** The PulsePort site with a gym's referral code (W2), e.g. https://pulseport.app/?ref=GYM0007. */
    public String referralUrl(String gymCode) {
        return gymCode == null || gymCode.isBlank() ? website : website + "/?ref=" + gymCode;
    }
}
