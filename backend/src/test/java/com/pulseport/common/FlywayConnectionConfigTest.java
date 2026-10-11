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
import static org.junit.jupiter.api.Assumptions.assumeTrue;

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

    /**
     * Values are passed as command-line arguments, which outrank OS environment variables, so the
     * result does not depend on DATABASE_URL or FLYWAY_URL being set on the machine (CI sets
     * DATABASE_URL).
     */
    private static Environment prodEnvironment(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "--DATABASE_URL=" + POOLED, "--DATABASE_USERNAME=neondb_owner", "--DATABASE_PASSWORD=secret",
                "--JWT_SECRET=x", "--OTP_SECRET=x", "--CRON_SECRET=x"));
        for (String property : extra) {
            args.add("--" + property);
        }
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(Empty.class)
                .web(WebApplicationType.NONE)
                .profiles("prod")
                .run(args.toArray(String[]::new))) {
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
        // An argument cannot unset an environment variable, so the fallback is only observable without it
        assumeTrue(System.getenv("FLYWAY_URL") == null, "FLYWAY_URL is set in this environment");
        Environment env = prodEnvironment();

        assertThat(env.getProperty("spring.flyway.url")).isEqualTo(POOLED);
        assertThat(env.getProperty("spring.flyway.postgresql.transactional-lock", Boolean.class)).isTrue();
    }
}
