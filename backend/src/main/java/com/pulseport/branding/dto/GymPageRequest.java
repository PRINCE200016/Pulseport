package com.pulseport.branding.dto;

import com.pulseport.branding.OpeningDay;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Body of PUT /owner/gym-page (W1). Every field is optional; blank text clears it. facilities are
 * GymFacility codes; openingHours is empty or all seven days. instagram is a handle without "@";
 * whatsapp a 10-digit Indian mobile number; website an https:// address.
 */
public record GymPageRequest(
        @Size(max = 120) String tagline,
        @Size(max = 2000) String about,
        @Size(max = 500) String welcomeMessage,
        @Size(max = 14) List<String> facilities,
        @Size(max = 7) List<@Valid OpeningDay> openingHours,
        @Pattern(regexp = "^$|[6-9][0-9]{9}", message = "Enter a 10-digit mobile number") String whatsapp,
        @Pattern(regexp = "^$|@?[A-Za-z0-9._]{1,30}", message = "Enter an Instagram username") String instagram,
        @Size(max = 200) @Pattern(regexp = "^$|https://[^ <>\"]+", message = "Enter an address starting with https://") String website,
        @Size(max = 80) String offerTitle,
        @Size(max = 300) String offerDetails,
        LocalDate offerEndsOn,
        Boolean showPrices
) {}
