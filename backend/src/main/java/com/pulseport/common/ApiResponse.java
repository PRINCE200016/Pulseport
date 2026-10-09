package com.pulseport.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    private boolean success;
    private T data;
    private String message;
    private String errorCode;
    private List<FieldErrorItem> fieldErrors;
    private String requestId;

    public static <T> ApiResponse<T> success(T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .data(data)
                .requestId(RequestIdFilter.getCurrentRequestId())
                .build();
    }

    public static <T> ApiResponse<T> success(T data, String message) {
        return ApiResponse.<T>builder()
                .success(true)
                .data(data)
                .message(message)
                .requestId(RequestIdFilter.getCurrentRequestId())
                .build();
    }

    public static <T> ApiResponse<T> error(ErrorCode errorCode, String message, List<FieldErrorItem> fieldErrors) {
        return ApiResponse.<T>builder()
                .success(false)
                .errorCode(errorCode != null ? errorCode.name() : ErrorCode.INTERNAL_ERROR.name())
                .message(message != null ? message : (errorCode != null ? errorCode.getDefaultMessage() : null))
                .fieldErrors(fieldErrors)
                .requestId(RequestIdFilter.getCurrentRequestId())
                .build();
    }

    public static <T> ApiResponse<T> error(ErrorCode errorCode, String message) {
        return error(errorCode, message, null);
    }

    public static <T> ApiResponse<T> error(ErrorCode errorCode) {
        return error(errorCode, errorCode != null ? errorCode.getDefaultMessage() : null, null);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldErrorItem {
        private String field;
        private String message;
    }
}
