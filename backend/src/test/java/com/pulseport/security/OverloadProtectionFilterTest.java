package com.pulseport.security;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OverloadProtectionFilterTest {

    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    @AfterEach
    void shutdown() {
        pool.shutdownNow();
    }

    private static MockHttpServletRequest get(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRequestURI(path);
        return request;
    }

    @Test
    void rejectsQuicklyWhenAllSlotsAreBusyAndRecoversAfterwards() throws Exception {
        OverloadProtectionFilter filter = new OverloadProtectionFilter(2, Duration.ofMillis(100), 1024, 4096);
        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        FilterChain slow = (req, res) -> {
            started.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        for (int i = 0; i < 2; i++) {
            pool.submit(() -> {
                filter.doFilter(get("/api/v1/platform/dashboard"), new MockHttpServletResponse(), slow);
                return null;
            });
        }
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(filter.inFlight()).isEqualTo(2);

        MockHttpServletResponse rejected = new MockHttpServletResponse();
        AtomicInteger reached = new AtomicInteger();
        long start = System.nanoTime();
        filter.doFilter(get("/api/v1/platform/dashboard"), rejected, (req, res) -> reached.incrementAndGet());
        long waitedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        assertThat(reached).hasValue(0);
        assertThat(rejected.getStatus()).isEqualTo(429);
        assertThat(rejected.getHeader("Retry-After")).isEqualTo("5");
        assertThat((String) JsonPath.read(rejected.getContentAsString(), "$.errorCode")).isEqualTo("RATE_LIMITED");
        assertThat(waitedMs).isLessThan(2_000);

        // The health ping is never queued, even at full load
        MockHttpServletResponse health = new MockHttpServletResponse();
        filter.doFilter(get("/api/v1/health"), health, (req, res) -> reached.incrementAndGet());
        assertThat(reached).hasValue(1);

        release.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        assertThat(filter.inFlight()).isZero();

        MockHttpServletResponse later = new MockHttpServletResponse();
        filter.doFilter(get("/api/v1/platform/dashboard"), later, (req, res) -> reached.incrementAndGet());
        assertThat(reached).hasValue(2);
        assertThat(later.getStatus()).isEqualTo(200);
    }

    @Test
    void releasesTheSlotWhenTheRequestFails() throws Exception {
        OverloadProtectionFilter filter = new OverloadProtectionFilter(1, Duration.ofMillis(50), 1024, 4096);

        assertThatThrownBy(() -> filter.doFilter(get("/api/v1/auth/me"), new MockHttpServletResponse(),
                (req, res) -> { throw new IllegalStateException("boom"); }))
                .hasMessage("boom");
        assertThat(filter.inFlight()).isZero();
    }

    @Test
    void rejectsADeclaredBodyAboveTheLimitWithoutReadingIt() throws Exception {
        OverloadProtectionFilter filter = new OverloadProtectionFilter(2, Duration.ofMillis(50), 1024, 4096);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRequestURI("/api/v1/auth/login");
        request.setContent(new byte[2048]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicInteger reached = new AtomicInteger();

        filter.doFilter(request, response, (req, res) -> reached.incrementAndGet());

        assertThat(reached).hasValue(0);
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat((String) JsonPath.read(response.getContentAsString(), "$.errorCode")).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void cutsOffABodyWithoutContentLengthAtTheLimit() throws Exception {
        OverloadProtectionFilter.LimitedBodyRequest limited =
                new OverloadProtectionFilter.LimitedBodyRequest(chunked(new byte[2048]), 1024);

        assertThatThrownBy(() -> limited.getInputStream().readAllBytes())
                .isInstanceOf(IOException.class)
                .hasMessageContaining("larger than 1024 bytes");

        OverloadProtectionFilter.LimitedBodyRequest small =
                new OverloadProtectionFilter.LimitedBodyRequest(chunked(new byte[512]), 1024);
        assertThat(small.getInputStream().readAllBytes()).hasSize(512);
    }

    /** A request whose body has no declared length, like a chunked upload. */
    private static MockHttpServletRequest chunked(byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContent(body);
        return request;
    }
}
