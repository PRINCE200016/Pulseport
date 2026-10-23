package com.pulseport.health;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HealthSyncDeviceRepository extends JpaRepository<HealthSyncDevice, Long> {

    Optional<HealthSyncDevice> findByTokenHashAndRevokedAtIsNull(String tokenHash);

    List<HealthSyncDevice> findByMemberIdAndRevokedAtIsNull(Long memberId);
}
