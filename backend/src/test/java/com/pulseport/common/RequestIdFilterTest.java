package com.pulseport.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @Test
    @DisplayName("exception escaping a later filter becomes a 500 INTERNAL_ERROR JSON envelope")
    void unhandledExceptionBecomesJsonEnvelope() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/anything");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            throw new IllegalStateException("database unavailable");
        });

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString())
                .contains("\"success\":false")
                .contains("\"errorCode\":\"INTERNAL_ERROR\"")
                .contains("\"requestId\":\"" + response.getHeader(RequestIdFilter.REQUEST_ID_HEADER) + "\"")
                .doesNotContain("database unavailable");
    }

    @Test
    @DisplayName("incoming X-Request-Id is propagated; oversized ones are replaced")
    void requestIdPropagation() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/health");
        request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "abc123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> { });
        assertThat(response.getHeader(RequestIdFilter.REQUEST_ID_HEADER)).isEqualTo("abc123");

        MockHttpServletRequest huge = new MockHttpServletRequest("GET", "/api/v1/health");
        huge.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "x".repeat(500));
        MockHttpServletResponse hugeResponse = new MockHttpServletResponse();
        filter.doFilter(huge, hugeResponse, (req, res) -> { });
        assertThat(hugeResponse.getHeader(RequestIdFilter.REQUEST_ID_HEADER)).hasSize(12);
    }
}
