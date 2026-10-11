package com.pulseport.common;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks how the real application YAML resolves the Flyway connection in the prod profile, without
 * a database: the application pool uses the pooled DATABASE_URL and migrations use FLYWAY_URL (Neon's
 * direct endpoint) when it is set.
 */
class FlywayConnectionConfigTest {

    private static final String POOLED = "jdbc:postgresql://ep-x-pooler.ap-southeast-1.aws.neon.tech/neondb?sslmode=require";
    private static final String DIRECT = "jdbc:postgresql://ep-x.ap-southeast-1.aws.neon.tech/neondb?sslmode=require";

    @Configuration(proxyBeanMethods = false)
    static class Empty {
    }

    private static Environment prodEnvironment(String... extra) {
        List<String> properties = new ArrayList<>(List.of(
                "DATABASE_URL=" + POOLED, "DATABASE_USERNAME=neondb_owner", "DATABASE_PASSWORD=secret",
                "JWT_SECRET=x", "OTP_SECRET=x", "CRON_SECRET=x"));
        properties.addAll(List.of(extra));
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(Empty.class)
                .web(WebApplicationType.NONE)
                .profiles("prod")
                .properties(properties.toArray(String[]::new))
                .run()) {
            return context.getEnvironment();
        }
    }

    @Test
    void migrationsUseTheDirectUrlWhenGiven() {
        Environment env = prodEnvironment("FLYWAY_URL=" + DIRECT);

        assertThat(env.getProperty("spring.flyway.url")).isEqualTo(DIRECT);
        assertThat(env.getProperty("spring.datasource.url")).isEqualTo(POOLED);
        assertThat(env.getProperty("spring.flyway.user")).isEqualTo("neondb_owner");
        assertThat(env.getProperty("spring.flyway.password")).isEqualTo("secret");
    }

    @Test
    void migrationsFallBackToThePooledUrlWithATransactionalLock() {
        Environment env = prodEnvironment();

        assertThat(env.getProperty("spring.flyway.url")).isEqualTo(POOLED);
        assertThat(env.getProperty("spring.flyway.postgresql.transactional-lock", Boolean.class)).isTrue();
    }
}
