package com.pulseport.security;

import com.pulseport.common.RequestIdFilter;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

/**
 * Copies the caller's {@link TenantContext} and request id onto async executor threads, so work
 * submitted from a request stays tenant-filtered and traceable. Pool threads are reused, so both
 * are always cleared when the task ends.
 */
public class TenantContextTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        TenantContext.TenantData tenant = TenantContext.get();
        String requestId = RequestIdFilter.getCurrentRequestId();
        return () -> {
            try {
                if (tenant != null) {
                    TenantContext.set(tenant);
                }
                if (requestId != null) {
                    MDC.put(RequestIdFilter.MDC_KEY, requestId);
                }
                runnable.run();
            } finally {
                TenantContext.clear();
                MDC.remove(RequestIdFilter.MDC_KEY);
            }
        };
    }
}
