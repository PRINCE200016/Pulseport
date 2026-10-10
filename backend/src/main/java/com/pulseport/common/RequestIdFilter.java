package com.pulseport.common;

import com.pulseport.security.SecurityResponseUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * First filter of the security chain (see SecurityConfig). Assigns the correlation id returned in
 * X-Request-Id and, because everything else runs inside it, is also the last line of defence that
 * turns an exception escaping a later filter into the standard JSON error envelope.
 */
@Component
@Slf4j
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    private static final ThreadLocal<String> CURRENT_REQUEST_ID = new ThreadLocal<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = request.getHeader(REQUEST_ID_HEADER);
        if (!StringUtils.hasText(requestId) || requestId.length() > 64) {
            requestId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        }

        CURRENT_REQUEST_ID.set(requestId);
        MDC.put(MDC_KEY, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);

        try {
            filterChain.doFilter(request, response);
        } catch (Exception ex) {
            log.error("Unhandled exception in filter chain for requestId={}", requestId, ex);
            if (response.isCommitted()) {
                throw ex;
            }
            response.resetBuffer();
            SecurityResponseUtil.writeError(response, ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getDefaultMessage());
        } finally {
            CURRENT_REQUEST_ID.remove();
            MDC.remove(MDC_KEY);
        }
    }

    public static String getCurrentRequestId() {
        String id = CURRENT_REQUEST_ID.get();
        if (id == null) {
            id = MDC.get(MDC_KEY);
        }
        return id;
    }
}
