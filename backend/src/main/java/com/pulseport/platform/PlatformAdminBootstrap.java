package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.security.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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

    public PlatformAdminBootstrap(UserRepository userRepository,
                                  PasswordEncoder passwordEncoder,
                                  @Value("${app.bootstrap.admin-email:admin@pulseport.com}") String adminEmail,
                                  @Value("${app.bootstrap.admin-password:Admin@PulsePort2026!}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(adminEmail) || !StringUtils.hasText(adminPassword)) {
            log.warn("Bootstrap admin credentials not fully specified. Skipping PLATFORM_ADMIN creation.");
            return;
        }

        boolean adminExists = userRepository.existsByRole(Role.PLATFORM_ADMIN);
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
