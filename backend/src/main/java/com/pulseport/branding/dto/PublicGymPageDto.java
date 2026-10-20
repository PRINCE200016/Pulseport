package com.pulseport.branding.dto;

import com.pulseport.branding.OpeningDay;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The public welcome page a branch QR opens (W1): only what the owner published, the branch's own
 * address and phone, and the plans valid at the branch (prices only when the owner shows them).
 * offer is null when none is set or it ended before today in the gym's time zone.
 */
public record PublicGymPageDto(String gymCode, String logoUrl, String tagline, String about, String welcomeMessage,
                               List<String> facilities, List<OpeningDay> openingHours, String branchAddress,
                               String branchPhone, String whatsapp, String instagram, String website, Offer offer,
                               List<Photo> photos, List<Plan> plans) {

    @Schema(name = "PublicGymOffer")
    public record Offer(String title, String details, LocalDate endsOn) {}

    @Schema(name = "PublicGymPhoto")
    public record Photo(String url, String caption) {}

    /** price is null when the gym hides its prices. */
    @Schema(name = "PublicGymPlan")
    public record Plan(String name, int durationDays, BigDecimal price, String accessType, String description,
                       List<String> benefits) {}
}
