package com.pulseport.common;

/** Bean Validation patterns shared by request DTOs. */
public final class ValidationPatterns {

    /** 10-digit Indian mobile number. */
    public static final String INDIAN_MOBILE = "^[6-9]\\d{9}$";
    public static final String INDIAN_MOBILE_MESSAGE = "Must be a 10-digit Indian mobile number";

    private ValidationPatterns() {}
}
