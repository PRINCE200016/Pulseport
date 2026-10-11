package com.pulseport.member;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Queries are tenant-filtered by Hibernate; never add a gym or branch condition by hand. */
@Repository
public interface MemberProfileRepository extends JpaRepository<MemberProfile, Long> {
}
