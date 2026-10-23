package com.pulseport.training;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PtPackageRepository extends JpaRepository<PtPackage, Long> {

    List<PtPackage> findAllByOrderByActiveDescNameAsc();
}
