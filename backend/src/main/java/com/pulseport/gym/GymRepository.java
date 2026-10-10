package com.pulseport.gym;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public interface GymRepository extends JpaRepository<Gym, Long>, JpaSpecificationExecutor<Gym> {

    Optional<Gym> findByGymCode(String gymCode);

    /** Row-locked read used by GymStatusService so concurrent status changes are serialised. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM Gym g WHERE g.id = :id")
    Optional<Gym> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT g.status, COUNT(g) FROM Gym g GROUP BY g.status")
    List<Object[]> countByStatus();

    /** Filters for the Platform Admin gym list; null or blank values are ignored. */
    static Specification<Gym> filter(GymStatus status, String city, String search) {
        Specification<Gym> spec = Specification.where(null);
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (city != null && !city.isBlank()) {
            String value = city.trim().toLowerCase(Locale.ROOT);
            spec = spec.and((root, query, cb) -> cb.equal(cb.lower(root.get("city")), value));
        }
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern, '\\'),
                    cb.like(cb.lower(root.get("ownerName")), pattern, '\\'),
                    cb.like(cb.lower(root.get("email")), pattern, '\\'),
                    cb.like(cb.lower(cb.coalesce(root.get("gymCode"), "")), pattern, '\\'),
                    cb.like(root.get("phone"), pattern, '\\')));
        }
        return spec;
    }
}
