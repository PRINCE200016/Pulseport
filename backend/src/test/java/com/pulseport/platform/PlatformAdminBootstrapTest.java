package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.security.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Bootstrap credentials are pinned with test properties, which take precedence over environment
 * variables, so the test gives the same result on a developer machine and in CI.
 */
@SpringBootTest(properties = {
        "app.bootstrap.admin-email=bootstrap-admin@pulseport.com",
        "app.bootstrap.admin-password=Bootstrap-Test-Pass-1"
})
@ActiveProfiles("test")
class PlatformAdminBootstrapTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Bootstrap creates PLATFORM_ADMIN on startup if none exists with mustChangePassword=true")
    void bootstrapCreatesPlatformAdminAccount() {
        Optional<User> adminOpt = userRepository.findByEmailIgnoreCase("bootstrap-admin@pulseport.com");
        assertThat(adminOpt).isPresent();

        User admin = adminOpt.get();
        assertThat(admin.getRole()).isEqualTo(Role.PLATFORM_ADMIN);
        assertThat(admin.getStatus()).isEqualTo("ACTIVE");
        assertThat(admin.getMustChangePassword()).isTrue();
        assertThat(admin.getUserCode()).isEqualTo("ADMIN0001");
        assertThat(passwordEncoder.matches("Bootstrap-Test-Pass-1", admin.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("prod with no admin and no initial password refuses to start; elsewhere it only warns")
    void prodRequiresInitialPassword() {
        UserRepository emptyRepository = mock(UserRepository.class);
        when(emptyRepository.existsByRole(Role.PLATFORM_ADMIN)).thenReturn(false);

        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        assertThatThrownBy(() -> new PlatformAdminBootstrap(emptyRepository, passwordEncoder, "admin@pulseport.com", "", prod)
                .run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PLATFORM_ADMIN_INITIAL_PASSWORD");

        MockEnvironment dev = new MockEnvironment();
        dev.setActiveProfiles("dev");
        assertThatCode(() -> new PlatformAdminBootstrap(emptyRepository, passwordEncoder, "admin@pulseport.com", "", dev)
                .run(new DefaultApplicationArguments()))
                .doesNotThrowAnyException();

        UserRepository withAdmin = mock(UserRepository.class);
        when(withAdmin.existsByRole(Role.PLATFORM_ADMIN)).thenReturn(true);
        assertThatCode(() -> new PlatformAdminBootstrap(withAdmin, passwordEncoder, "admin@pulseport.com", "", prod)
                .run(new DefaultApplicationArguments()))
                .doesNotThrowAnyException();
    }
}
