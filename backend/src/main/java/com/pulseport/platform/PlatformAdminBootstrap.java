package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.security.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Component
public class PlatformAdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformAdminBootstrap.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final Environment environment;

    public PlatformAdminBootstrap(UserRepository userRepository,
                                  PasswordEncoder passwordEncoder,
                                  @Value("${app.bootstrap.admin-email:admin@pulseport.com}") String adminEmail,
                                  @Value("${app.bootstrap.admin-password:}") String adminPassword,
                                  Environment environment) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.environment = environment;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean adminExists = userRepository.existsByRole(Role.PLATFORM_ADMIN);

        if (!StringUtils.hasText(adminEmail) || !StringUtils.hasText(adminPassword)) {
            if (!adminExists && environment.matchesProfiles("prod")) {
                // Without this the platform would have no administrator at all.
                throw new IllegalStateException("No PLATFORM_ADMIN exists and PLATFORM_ADMIN_EMAIL / "
                        + "PLATFORM_ADMIN_INITIAL_PASSWORD are not set. Set them for the first production start.");
            }
            log.warn("Bootstrap admin credentials not fully specified. Skipping PLATFORM_ADMIN creation.");
            return;
        }

        if (adminExists) {
            log.info("PLATFORM_ADMIN account already exists. Bootstrap check complete.");
            return;
        }

        log.info("No PLATFORM_ADMIN found. Bootstrapping initial platform admin: {}", adminEmail);

        User adminUser = User.builder()
                .role(Role.PLATFORM_ADMIN)
                .email(adminEmail.trim().toLowerCase())
                .fullName("Platform Administrator")
                .userCode("ADMIN0001")
                .passwordHash(passwordEncoder.encode(adminPassword))
                .status("ACTIVE")
                .mustChangePassword(true)
                .uiLanguage("en")
                .build();

        userRepository.save(adminUser);
        log.info("Bootstrap successfully created initial PLATFORM_ADMIN: {}", adminEmail);
    }
}
