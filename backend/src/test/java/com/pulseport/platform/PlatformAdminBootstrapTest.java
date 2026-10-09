package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.security.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class PlatformAdminBootstrapTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Bootstrap creates PLATFORM_ADMIN on startup if none exists with mustChangePassword=true")
    void bootstrapCreatesPlatformAdminAccount() {
        Optional<User> adminOpt = userRepository.findByEmailIgnoreCase("admin@pulseport.com");
        assertThat(adminOpt).isPresent();

        User admin = adminOpt.get();
        assertThat(admin.getRole()).isEqualTo(Role.PLATFORM_ADMIN);
        assertThat(admin.getStatus()).isEqualTo("ACTIVE");
        assertThat(admin.getMustChangePassword()).isTrue();
        assertThat(admin.getUserCode()).isEqualTo("ADMIN0001");
        assertThat(passwordEncoder.matches("Admin@PulsePort2026!", admin.getPasswordHash())).isTrue();
    }
}
