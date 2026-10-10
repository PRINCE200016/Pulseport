package com.pulseport.platform.dto;

import com.pulseport.gym.GymStatus;

/** Result of recording a subscription: the new period and the gym status afterwards. */
public record RecordSubscriptionResponse(GymSubscriptionDto subscription, GymStatus gymStatus) {}
