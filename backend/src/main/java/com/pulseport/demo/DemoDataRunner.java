package com.pulseport.demo;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Loads the demo data at startup when started with --pulseport.seed-demo=true (scripts/seed-demo).
 * With --pulseport.seed-demo-exit=true the application stops after seeding. Never in production.
 */
@Component
@Profile("!prod")
@ConditionalOnProperty(name = "pulseport.seed-demo", havingValue = "true")
@RequiredArgsConstructor
public class DemoDataRunner implements ApplicationRunner {

    private final DemoData demoData;
    private final ApplicationContext context;

    @Value("${pulseport.seed-demo-exit:false}")
    private boolean exitAfterSeeding;

    @Override
    public void run(ApplicationArguments args) {
        demoData.seed();
        if (exitAfterSeeding) {
            System.exit(SpringApplication.exit(context, () -> 0));
        }
    }
}
