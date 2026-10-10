package com.pulseport.security;

import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.transaction.TransactionManagerCustomizers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionManager;

/** Replaces Spring Boot's default JpaTransactionManager with the tenant-aware one. */
@Configuration
public class TenantTransactionConfig {

    @Bean
    public PlatformTransactionManager transactionManager(EntityManagerFactory entityManagerFactory,
                                                         ObjectProvider<TransactionManagerCustomizers> customizers) {
        TenantAwareJpaTransactionManager transactionManager = new TenantAwareJpaTransactionManager(entityManagerFactory);
        customizers.ifAvailable(c -> c.customize((TransactionManager) transactionManager));
        return transactionManager;
    }
}
