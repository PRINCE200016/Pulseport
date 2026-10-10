package com.pulseport.security;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.Session;
import org.springframework.orm.jpa.JpaTransactionManager;

/**
 * JpaTransactionManager that enables the tenant filters on every EntityManager it creates.
 *
 * <p>The request EntityManager bound by {@link TenantFilterEnabler} covers ordinary transactions.
 * A transaction that does not use it (REQUIRES_NEW, which suspends the bound EntityManager, or any
 * transaction on an async thread) gets a fresh EntityManager from this method, and without this
 * override that EntityManager would run unfiltered.</p>
 */
public class TenantAwareJpaTransactionManager extends JpaTransactionManager {

    public TenantAwareJpaTransactionManager(EntityManagerFactory entityManagerFactory) {
        super(entityManagerFactory);
    }

    @Override
    protected EntityManager createEntityManagerForTransaction() {
        EntityManager entityManager = super.createEntityManagerForTransaction();
        TenantHibernateFilters.apply(entityManager.unwrap(Session.class), TenantContext.get());
        return entityManager;
    }
}
