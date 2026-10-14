package com.pulseport.branding.dto;

import com.pulseport.branding.GymPhoto;

/** A welcome-page photo, in display order. */
public record GymPhotoDto(Long id, String url, String caption, int position) {

    public static GymPhotoDto from(GymPhoto photo) {
        return new GymPhotoDto(photo.getId(), photo.getUrl(), photo.getCaption(), photo.getPosition());
    }
}
