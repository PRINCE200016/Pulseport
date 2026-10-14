package com.pulseport.branding.dto;

import com.pulseport.branding.GymPage;
import com.pulseport.branding.OpeningDay;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** The owner's view of the gym welcome page (GET/PUT /owner/gym-page). updatedAt is null before the first save. */
public record GymPageDto(String tagline, String about, String welcomeMessage, List<String> facilities,
                         List<OpeningDay> openingHours, String whatsapp, String instagram, String website,
                         String offerTitle, String offerDetails, LocalDate offerEndsOn, boolean showPrices,
                         List<GymPhotoDto> photos, int maxPhotos, Instant updatedAt) {

    public static GymPageDto from(GymPage page, List<GymPhotoDto> photos, int maxPhotos) {
        return new GymPageDto(page.getTagline(), page.getAbout(), page.getWelcomeMessage(), List.copyOf(page.getFacilities()),
                List.copyOf(page.getOpeningHours()), page.getWhatsapp(), page.getInstagram(), page.getWebsite(),
                page.getOfferTitle(), page.getOfferDetails(), page.getOfferEndsOn(), page.isShowPrices(), photos, maxPhotos,
                page.getUpdatedAt());
    }
}
