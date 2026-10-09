package com.pulseport.gym;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface GymRepository extends JpaRepository<Gym, Long> {

    Optional<Gym> findByGymCode(String gymCode);

    @Query("SELECT g FROM Gym g WHERE " +
           "(:status IS NULL OR g.status = :status) AND " +
           "(:city IS NULL OR LOWER(g.city) = LOWER(:city)) AND " +
           "(:search IS NULL OR LOWER(g.name) LIKE LOWER(CONCAT('%', :search, '%')) OR LOWER(g.ownerName) LIKE LOWER(CONCAT('%', :search, '%')) OR LOWER(g.email) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<Gym> findWithFilters(@Param("status") String status,
                              @Param("city") String city,
                              @Param("search") String search,
                              Pageable pageable);
}
