package com.pulseport.member.dto;

import com.pulseport.member.BuddyLanguage;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /me/settings. Every field is optional; only the fields sent are changed. Giving a
 * consent records the time; withdrawing it keeps existing data but stops new health logging (D17)
 * or Pulse Buddy.
 */
public record MySettingsRequest(
        @Pattern(regexp = "en|hi", message = "uiLanguage must be en or hi") String uiLanguage,
        BuddyLanguage buddyLanguage,
        @Size(min = 1, max = 30, message = "Buddy name must be 1 to 30 characters") String buddyName,
        Boolean healthDataConsent,
        Boolean aiConsent
) {}
