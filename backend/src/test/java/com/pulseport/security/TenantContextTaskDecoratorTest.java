package com.pulseport.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class TenantContextTaskDecoratorTest {

    private final TenantContextTaskDecorator decorator = new TenantContextTaskDecorator();
    private final ExecutorService pool = Executors.newSingleThreadExecutor();

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        pool.shutdownNow();
    }

    @Test
    @DisplayName("task sees the submitting thread's tenant context")
    void propagatesTenantContext() throws Exception {
        TenantContext.set(7L, Role.BRANCH_ADMIN, 3L, 9L);
        AtomicReference<TenantContext.TenantData> seen = new AtomicReference<>();

        pool.submit(decorator.decorate(() -> seen.set(TenantContext.get()))).get(5, TimeUnit.SECONDS);

        assertThat(seen.get()).isEqualTo(new TenantContext.TenantData(7L, Role.BRANCH_ADMIN, 3L, 9L));
    }

    @Test
    @DisplayName("context is cleared after the task, so a reused pool thread never leaks a tenant")
    void clearsContextAfterTask() throws Exception {
        TenantContext.set(7L, Role.GYM_OWNER, 3L, null);
        pool.submit(decorator.decorate(() -> { })).get(5, TimeUnit.SECONDS);

        TenantContext.clear();
        AtomicReference<TenantContext.TenantData> seenLater = new AtomicReference<>(new TenantContext.TenantData(0L, null, 0L, 0L));
        pool.submit(decorator.decorate(() -> seenLater.set(TenantContext.get()))).get(5, TimeUnit.SECONDS);

        assertThat(seenLater.get()).isNull();
    }
}
