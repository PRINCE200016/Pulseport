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
    private final String apiBase;

    public PublicUrls(@Value("${app.public-base-url}") String publicBaseUrl,
                      @Value("${app.api-public-url:${app.public-base-url}}") String apiPublicUrl) {
        this.base = trimSlash(publicBaseUrl);
        this.apiBase = trimSlash(apiPublicUrl);
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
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

    /**
     * A receipt PDF by signed link (D70), on app.api-public-url (env API_PUBLIC_URL): the backend host, so
     * the Android app hands it to the browser; by default the public site, which rewrites /api/v1 to the backend.
     */
    public String receipt(String token) {
        return apiBase + "/api/v1/public/receipts/" + token;
    }

    /** A member report PDF by signed link (D97), on the API host like receipts. */
    public String report(String token) {
        return apiBase + "/api/v1/public/reports/" + token;
    }

    /** Page that sets a password from a single-use link (imported members, staff). */
    public String setPassword(String token) {
        return base + "/set-password?token=" + token;
    }

    public String login() {
        return base + "/login";
    }
}
