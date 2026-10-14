package com.pulseport.branding;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GymPhotoRepository extends JpaRepository<GymPhoto, Long> {

    List<GymPhoto> findByGymIdOrderByPositionAscIdAsc(Long gymId);
}
