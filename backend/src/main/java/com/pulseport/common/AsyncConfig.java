package com.pulseport.common;

import com.pulseport.security.TenantContextTaskDecorator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@Slf4j
public class AsyncConfig {

    /**
     * Small bounded pool for outgoing email. When the queue is full the task is dropped and logged
     * rather than rejected back to the caller: a rejection would turn into a 500 only for existing
     * accounts and reveal which emails are registered.
     */
    @Bean(name = "mailTaskExecutor")
    public Executor mailTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("mail-exec-");
        // Async work stays tenant-filtered and keeps the caller's request id in logs.
        executor.setTaskDecorator(new TenantContextTaskDecorator());
        executor.setRejectedExecutionHandler((task, pool) ->
                log.error("Mail executor saturated; dropping email task"));
        executor.initialize();
        return executor;
    }
}
