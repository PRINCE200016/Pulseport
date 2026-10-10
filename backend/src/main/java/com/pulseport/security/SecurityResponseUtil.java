package com.pulseport.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class SecurityResponseUtil {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private SecurityResponseUtil() {}

    public static void writeError(HttpServletResponse response, ErrorCode errorCode, String message) throws IOException {
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiResponse<Void> body = ApiResponse.error(errorCode, message);
        OBJECT_MAPPER.writeValue(response.getWriter(), body);
    }
}
