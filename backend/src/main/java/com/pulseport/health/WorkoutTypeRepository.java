package com.pulseport.health;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WorkoutTypeRepository extends JpaRepository<WorkoutType, Long> {

    List<WorkoutType> findByActiveTrueOrderByNameAsc();

    @Query("SELECT COUNT(w) > 0 FROM WorkoutType w WHERE LOWER(w.name) = LOWER(:name) AND (:excludeId IS NULL OR w.id <> :excludeId)")
    boolean nameTaken(@Param("name") String name, @Param("excludeId") Long excludeId);
}
