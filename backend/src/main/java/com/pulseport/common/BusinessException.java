package com.pulseport.common;

import lombok.Getter;

import java.util.List;

@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ApiResponse.FieldErrorItem> fieldErrors;
    /** Optional details returned as the envelope data (D68: PHONE_IN_USE names the matching members). */
    private Object data;

    /** Adds details for the envelope data. */
    public BusinessException withData(Object data) {
        this.data = data;
        return this;
    }

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getDefaultMessage());
        this.errorCode = errorCode;
        this.fieldErrors = null;
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = null;
    }

    public BusinessException(ErrorCode errorCode, String message, List<ApiResponse.FieldErrorItem> fieldErrors) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = fieldErrors;
    }

    public BusinessException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.fieldErrors = null;
    }
}
