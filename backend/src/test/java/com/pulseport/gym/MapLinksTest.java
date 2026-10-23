package com.pulseport.gym;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** D52: which links count as Google Maps links, and which coordinates are read from them. */
class MapLinksTest {

    private static final Pattern GOOGLE_MAPS = Pattern.compile(MapLinks.GOOGLE_MAPS_REGEX);

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "https://maps.app.goo.gl/Ab12Cd34Ef56Gh78",
            "https://goo.gl/maps/xyz123",
            "https://www.google.com/maps/place/Iron+Temple/@18.5204,73.8567,17z",
            "https://google.com/maps?q=18.5204,73.8567",
            "https://www.google.co.in/maps/dir//18.5,73.8",
            "https://maps.google.com/?q=18.5204,73.8567"})
    void acceptsGoogleMapsLinks(String url) {
        assertThat(GOOGLE_MAPS.matcher(url).matches()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://maps.app.goo.gl/Ab12",
            "https://evil.example/maps",
            "https://www.google.com.evil.example/maps",
            "https://www.google.com/search?q=gym",
            "https://maps.app.goo.gl.evil.example/x",
            "javascript:alert(1)",
            "https://www.google.com/maps/<script>"})
    void refusesOtherLinks(String url) {
        assertThat(GOOGLE_MAPS.matcher(url).matches()).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // the dropped pin wins over the map's centre
            "https://www.google.com/maps/place/Iron+Temple/@18.52,73.85,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d18.5204303!4d73.8567437|18.520430|73.856744",
            "https://www.google.com/maps/@18.5204,73.8567,15z|18.520400|73.856700",
            "https://maps.google.com/?q=18.5204,73.8567|18.520400|73.856700",
            "https://www.google.com/maps/dir/?api=1&destination=18.5204%2C73.8567|18.520400|73.856700",
            "https://www.google.com/maps/search/?api=1&query=-33.8688,151.2093|-33.868800|151.209300"})
    void readsCoordinates(String url, String lat, String lng) {
        assertThat(MapLinks.coordinates(url)).hasValueSatisfying(c -> {
            assertThat(c[0]).isEqualByComparingTo(new BigDecimal(lat));
            assertThat(c[1]).isEqualByComparingTo(new BigDecimal(lng));
        });
    }

    @Test
    void shortLinksAndOutOfRangeValuesHaveNoCoordinates() {
        assertThat(MapLinks.coordinates("https://maps.app.goo.gl/Ab12Cd34Ef56Gh78")).isEmpty();
        assertThat(MapLinks.coordinates("https://www.google.com/maps/@95.1,73.8,15z")).isEmpty();
        assertThat(MapLinks.coordinates(null)).isEmpty();
    }
}
