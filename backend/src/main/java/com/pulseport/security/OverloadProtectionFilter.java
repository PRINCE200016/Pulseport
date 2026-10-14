package com.pulseport.security;

import com.pulseport.common.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Keeps the single small instance responsive under load instead of letting it run out of memory
 * or database connections (D24):
 * <ul>
 *   <li>At most {@code maxConcurrent} API requests are processed at the same time. A request that
 *       cannot start within {@code queueWait} is answered at once with RATE_LIMITED (429) and
 *       Retry-After, which the frontend already handles as "try again later" (spec 9.2).</li>
 *   <li>Request bodies larger than {@code maxBodyBytes} are rejected with VALIDATION_ERROR before
 *       they are read; bodies without a Content-Length are cut off at the same size.</li>
 * </ul>
 * The keep-alive ping GET /api/v1/health is exempt, so Render's health check keeps passing while
 * the app is busy.
 */
@Component
@Slf4j
public class OverloadProtectionFilter extends OncePerRequestFilter {

    static final int BUSY_RETRY_AFTER_SECONDS = 5;
    static final String BUSY_MESSAGE = "The server is busy. Please try again in a few seconds.";

    private final Semaphore permits;
    private final int maxConcurrent;
    private final Duration queueWait;
    private final long maxBodyBytes;
    private final long maxUploadBytes;

    public OverloadProtectionFilter(@Value("${app.overload.max-concurrent-requests:10}") int maxConcurrent,
                                    @Value("${app.overload.queue-wait:2s}") Duration queueWait,
                                    @Value("${app.overload.max-body-bytes:1048576}") long maxBodyBytes,
                                    @Value("${app.overload.max-upload-bytes:3145728}") long maxUploadBytes) {
        this.permits = new Semaphore(maxConcurrent, true);
        this.maxConcurrent = maxConcurrent;
        this.queueWait = queueWait;
        this.maxBodyBytes = maxBodyBytes;
        this.maxUploadBytes = maxUploadBytes;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = SecurityPaths.path(request);
        return !path.startsWith("/api/v1/") || path.equals(ApiRateLimitFilter.HEALTH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long limit = isUpload(request) ? maxUploadBytes : maxBodyBytes;
        if (request.getContentLengthLong() > limit) {
            SecurityResponseUtil.writeError(response, ErrorCode.VALIDATION_ERROR,
                    "Request body is too large (maximum " + limit / 1024 + " KB)");
            return;
        }

        boolean acquired;
        try {
            acquired = permits.tryAcquire(queueWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            acquired = false;
        }
        if (!acquired) {
            log.warn("Overload: {} requests already in progress; rejected {} {}", maxConcurrent,
                    request.getMethod(), SecurityPaths.path(request));
            response.addHeader("Retry-After", String.valueOf(BUSY_RETRY_AFTER_SECONDS));
            SecurityResponseUtil.writeError(response, ErrorCode.RATE_LIMITED, BUSY_MESSAGE);
            return;
        }
        try {
            filterChain.doFilter(request.getContentLengthLong() < 0 ? new LimitedBodyRequest(request, limit) : request,
                    response);
        } finally {
            permits.release();
        }
    }

    /** Multipart uploads to the member import, gym logo and gym page photo endpoints get the larger upload limit. */
    static boolean isUpload(HttpServletRequest request) {
        String contentType = request.getContentType();
        String path = SecurityPaths.path(request);
        return contentType != null && contentType.toLowerCase().startsWith("multipart/form-data")
                && (path.equals("/api/v1/manage/members/import") || path.equals("/api/v1/owner/gym/logo")
                        || path.equals("/api/v1/owner/gym-page/photos"));
    }

    /** Requests currently being processed; for tests and diagnostics. */
    int inFlight() {
        return maxConcurrent - permits.availablePermits();
    }

    /** Fails the read once more than {@code limit} bytes arrive (chunked bodies have no length). */
    static final class LimitedBodyRequest extends HttpServletRequestWrapper {

        private final long limit;
        private ServletInputStream stream;

        LimitedBodyRequest(HttpServletRequest request, long limit) {
            super(request);
            this.limit = limit;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (stream == null) {
                stream = new LimitedInputStream(super.getInputStream(), limit);
            }
            return stream;
        }
    }

    private static final class LimitedInputStream extends ServletInputStream {

        private final ServletInputStream delegate;
        private final long limit;
        private long read;

        LimitedInputStream(ServletInputStream delegate, long limit) {
            this.delegate = delegate;
            this.limit = limit;
        }

        @Override
        public int read() throws IOException {
            int b = delegate.read();
            if (b >= 0) {
                count(1);
            }
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int n = delegate.read(buffer, offset, length);
            if (n > 0) {
                count(n);
            }
            return n;
        }

        private void count(int n) throws IOException {
            read += n;
            if (read > limit) {
                throw new IOException("Request body is larger than " + limit + " bytes");
            }
        }

        @Override
        public boolean isFinished() {
            return delegate.isFinished();
        }

        @Override
        public boolean isReady() {
            return delegate.isReady();
        }

        @Override
        public void setReadListener(ReadListener readListener) {
            delegate.setReadListener(readListener);
        }
    }
}
