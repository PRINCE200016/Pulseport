package com.pulseport.welcome;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * Fetches a gym logo for a PDF (W3). Only HTTPS images on Cloudinary's delivery host are fetched,
 * never an arbitrary URL (no server-side request forgery); they are asked for as a 256 px PNG,
 * because the PDF library reads PNG and JPEG but not WebP. At most 2 MB, 5 s; any failure is just
 * "no logo".
 */
@Component
@Slf4j
public class RemoteImages {

    static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final String HOST = "res.cloudinary.com";

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    /** The Cloudinary delivery URL for a small PNG of the image, or empty for any other URL. */
    static Optional<URI> pngUrl(String url) {
        if (url == null) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || !HOST.equals(uri.getHost()) || !url.contains("/image/upload/")) {
                return Optional.empty();
            }
            return Optional.of(URI.create(url.replaceFirst("/image/upload/", "/image/upload/f_png,c_limit,w_256,h_256/")));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public Optional<byte[]> logo(String url) {
        Optional<URI> uri = pngUrl(url);
        if (uri.isEmpty()) {
            return Optional.empty();
        }
        try {
            HttpResponse<InputStream> response = client.send(HttpRequest.newBuilder(uri.get()).timeout(Duration.ofSeconds(5)).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                if (response.statusCode() != 200) {
                    return Optional.empty();
                }
                byte[] bytes = in.readNBytes(MAX_BYTES + 1);
                return bytes.length > MAX_BYTES ? Optional.empty() : Optional.of(bytes);
            }
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Logo for a welcome kit could not be fetched: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
