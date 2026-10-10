package com.pulseport.security;

import com.pulseport.audit.AuditAspect;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.transaction.TransactionManagerCustomizers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * Transaction setup:
 * <ul>
 *   <li>replaces Spring Boot's default JpaTransactionManager with the tenant-aware one;</li>
 *   <li>gives the transaction advice an explicit order ahead of {@link AuditAspect}, so audit rows
 *       are written inside the audited transaction.</li>
 * </ul>
 */
@Configuration
@EnableTransactionManagement(proxyTargetClass = true, order = AuditAspect.TRANSACTION_ORDER)
public class TenantTransactionConfig {

    @Bean
    public PlatformTransactionManager transactionManager(EntityManagerFactory entityManagerFactory,
                                                         ObjectProvider<TransactionManagerCustomizers> customizers) {
        TenantAwareJpaTransactionManager transactionManager = new TenantAwareJpaTransactionManager(entityManagerFactory);
        customizers.ifAvailable(c -> c.customize((TransactionManager) transactionManager));
        return transactionManager;
    }
}
