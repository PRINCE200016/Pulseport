package com.pulseport.branding.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body of PUT /owner/gym-page/photos/order: every photo id of the gym, in the new order. */
public record PhotoOrderRequest(@NotNull @Size(max = 6) List<@NotNull Long> photoIds) {}
