package com.pulseport.common;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email, phone or password"),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Token has expired"),
    TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Token is invalid or has been revoked"),
    ACCOUNT_PENDING(HttpStatus.FORBIDDEN, "Account approval pending"),
    ACCOUNT_REJECTED(HttpStatus.FORBIDDEN, "Account registration was rejected"),
    ACCOUNT_INACTIVE(HttpStatus.FORBIDDEN, "Account is inactive"),
    GYM_BLOCKED(HttpStatus.FORBIDDEN, "Gym service is blocked"),
    GYM_ON_HOLD(HttpStatus.FORBIDDEN, "Gym service is currently on hold"),
    GYM_PENDING_DELETION(HttpStatus.FORBIDDEN, "Gym service is scheduled for deletion"),
    BRANCH_INACTIVE(HttpStatus.FORBIDDEN, "Branch is currently inactive"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Access denied"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Validation failed"),
    DUPLICATE(HttpStatus.CONFLICT, "Resource already exists"),
    /** Another member of the gym has this phone; data says who, the caller may repeat with a confirmation (D68). */
    PHONE_IN_USE(HttpStatus.CONFLICT, "This phone number already belongs to a member of this gym"),
    PLAN_LIMIT_REACHED(HttpStatus.UNPROCESSABLE_ENTITY, "Plan limit reached"),
    CONSENT_REQUIRED(HttpStatus.UNPROCESSABLE_ENTITY, "Consent required"),
    AI_DISABLED(HttpStatus.FORBIDDEN, "AI feature is disabled"),
    AI_LIMIT_REACHED(HttpStatus.TOO_MANY_REQUESTS, "Daily AI limit reached"),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later"),
    PASSWORD_CHANGE_REQUIRED(HttpStatus.FORBIDDEN, "Password change required before proceeding"),
    PHONE_LOGIN_AMBIGUOUS(HttpStatus.BAD_REQUEST, "Multiple accounts use this phone number. Please log in with your email."),
    INVALID_STATUS_TRANSITION(HttpStatus.UNPROCESSABLE_ENTITY, "This status change is not allowed"),
    /** Punch-in geofence (D69): no location sent, or too imprecise; the app offers the QR scan instead. */
    LOCATION_REQUIRED(HttpStatus.UNPROCESSABLE_ENTITY, "Your location is needed to punch in"),
    /** Punch-in geofence (D69): outside the branch radius; the app offers the QR scan instead. */
    LOCATION_TOO_FAR(HttpStatus.UNPROCESSABLE_ENTITY, "You are too far from the gym to punch in"),
    /** The geofence cannot be turned on for a branch without coordinates (D69). */
    BRANCH_LOCATION_MISSING(HttpStatus.UNPROCESSABLE_ENTITY, "The branch location is not set"),
    GYM_REJECTED(HttpStatus.FORBIDDEN, "Gym registration was rejected"),
    /** External storage (logo images) is not configured or did not answer (M6.3). */
    STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Image storage is unavailable. Please try again later"),
    /** A Phase 7 feature that the gym's current plan does not include (D48). */
    FEATURE_NOT_IN_PLAN(HttpStatus.FORBIDDEN, "This feature is not part of your plan"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected internal error occurred");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    ErrorCode(HttpStatus httpStatus, String defaultMessage) {
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
