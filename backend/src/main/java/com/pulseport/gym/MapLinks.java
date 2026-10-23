package com.pulseport.gym;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Google Maps links for branch directions (D52). Only Google Maps addresses are accepted, so the
 * Directions button on a public page never sends members to an arbitrary site. Coordinates are read
 * from the link text only, never by fetching it: a short maps.app.goo.gl link has none and is kept
 * as a link.
 */
public final class MapLinks {

    /** Google Maps link: maps.app.goo.gl, goo.gl/maps, google.com|co.in/maps, maps.google.com|co.in. */
    public static final String GOOGLE_MAPS_REGEX =
            "^$|https://(maps\\.app\\.goo\\.gl/|goo\\.gl/maps/|(www\\.)?google\\.(com|co\\.in)/maps|maps\\.google\\.(com|co\\.in)/)[^ <>\"]*";

    private static final String NUMBER = "(-?\\d{1,3}\\.\\d+)";
    // In order of precision: the dropped pin, an explicit query or destination, then the map's centre
    private static final Pattern[] COORDINATES = {
            Pattern.compile("!3d" + NUMBER + "!4d" + NUMBER),
            Pattern.compile("[?&](?:q|query|destination|ll|daddr)=(?:loc:)?" + NUMBER + ",\\s*" + NUMBER),
            Pattern.compile("@" + NUMBER + "," + NUMBER),
    };

    private MapLinks() {}

    /** The coordinates written in a Google Maps link, if any and in range. */
    public static Optional<BigDecimal[]> coordinates(String url) {
        if (url == null || url.isBlank()) {
            return Optional.empty();
        }
        String text = URLDecoder.decode(url.replace("+", "%2B"), StandardCharsets.UTF_8);
        for (Pattern pattern : COORDINATES) {
            Matcher m = pattern.matcher(text);
            if (m.find()) {
                BigDecimal lat = new BigDecimal(m.group(1)).setScale(6, RoundingMode.HALF_UP);
                BigDecimal lng = new BigDecimal(m.group(2)).setScale(6, RoundingMode.HALF_UP);
                if (inRange(lat, lng)) {
                    return Optional.of(new BigDecimal[] {lat, lng});
                }
            }
        }
        return Optional.empty();
    }

    static boolean inRange(BigDecimal lat, BigDecimal lng) {
        return lat.abs().compareTo(BigDecimal.valueOf(90)) <= 0 && lng.abs().compareTo(BigDecimal.valueOf(180)) <= 0;
    }
}
