package com.pulseport.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Links to frontend pages that the backend puts into QR codes and emails, built from
 * {@code app.public-base-url} (env PUBLIC_BASE_URL). Paths match the frontend routes in spec 10.
 */
@Component
public class PublicUrls {

    private final String base;

    public PublicUrls(@Value("${app.public-base-url}") String publicBaseUrl) {
        this.base = publicBaseUrl.endsWith("/") ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
    }

    /** Platform gym registration page (fixed QR, BR-01). */
    public String gymRegistration(String token) {
        return base + "/register-gym/" + token;
    }

    /** Member self-registration page of one branch (fixed branch QR, BR-02). */
    public String branchJoin(String memberQrToken) {
        return base + "/join/" + memberQrToken;
    }

    /** Member self check-in at one branch (M7.3): opened by scanning the branch check-in QR. */
    public String checkIn(String checkinToken) {
        return base + "/app/check-in/" + checkinToken;
    }

    /** A receipt PDF by signed link (D70); /api/v1 on the public site is rewritten to the backend. */
    public String receipt(String token) {
        return base + "/api/v1/public/receipts/" + token;
    }

    /** Page that sets a password from a single-use link (imported members, staff). */
    public String setPassword(String token) {
        return base + "/set-password?token=" + token;
    }

    public String login() {
        return base + "/login";
    }
}
