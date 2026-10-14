package com.pulseport.branding;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * {@code pulseport.cloudinary.*} (M6.3). Credentials come only from the CLOUDINARY_CLOUD_NAME,
 * CLOUDINARY_API_KEY and CLOUDINARY_API_SECRET environment variables; without them the app starts
 * and logo uploads answer STORAGE_UNAVAILABLE. The secret signs requests and is never sent or logged.
 *
 * @param folder    prefix of every public id, e.g. pulseport/gyms/12/logo
 * @param maxPixels incoming transformation: the stored logo fits in maxPixels x maxPixels
 */
@ConfigurationProperties(prefix = "pulseport.cloudinary")
public record CloudinaryProperties(
        String cloudName,
        String apiKey,
        String apiSecret,
        String baseUrl,
        String folder,
        Integer maxPixels,
        Duration timeout
) {
    public CloudinaryProperties {
        if (baseUrl == null || baseUrl.isBlank()) baseUrl = "https://api.cloudinary.com";
        if (folder == null || folder.isBlank()) folder = "pulseport";
        if (maxPixels == null) maxPixels = 512;
        if (timeout == null) timeout = Duration.ofSeconds(10);
    }

    public boolean configured() {
        return notBlank(cloudName) && notBlank(apiKey) && notBlank(apiSecret);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    /** Keeps the key and secret out of toString(), so they can never reach a log line by accident. */
    @Override
    public String toString() {
        return "CloudinaryProperties[cloudName=" + cloudName + ", credentials=" + (configured() ? "<set>" : "<missing>")
                + ", baseUrl=" + baseUrl + ", folder=" + folder + ", maxPixels=" + maxPixels + ", timeout=" + timeout + "]";
    }
}
