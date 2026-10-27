package com.pulseport.gym.dto;

import com.pulseport.gym.MapLinks;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Body of PUT /owner/branches/{id}/location (D52). latitude and longitude come together (from the
 * owner's phone) or not at all; mapUrl is an optional Google Maps link. Without coordinates, those
 * written in the link are used. Everything empty clears the location (and turns the geofence off).
 * geofenceEnabled and geofenceRadiusM (D69) are kept when null; turning the geofence on needs coordinates.
 */
public record BranchLocationRequest(
        @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
        @DecimalMax(value = "90", message = "Latitude must be between -90 and 90") BigDecimal latitude,
        @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
        @DecimalMax(value = "180", message = "Longitude must be between -180 and 180") BigDecimal longitude,
        @Size(max = 500)
        @Pattern(regexp = MapLinks.GOOGLE_MAPS_REGEX, message = "Paste a Google Maps link (https://maps.app.goo.gl/... or https://www.google.com/maps/...)")
        String mapUrl,
        Boolean geofenceEnabled,
        @Min(value = 50, message = "The radius must be 50 to 1000 metres")
        @Max(value = 1000, message = "The radius must be 50 to 1000 metres") Integer geofenceRadiusM
) {

    @AssertTrue(message = "Send both latitude and longitude, or neither")
    @Schema(hidden = true)
    public boolean isCoordinatesComplete() {
        return (latitude == null) == (longitude == null);
    }
}
