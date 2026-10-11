package com.pulseport.auth;

import com.pulseport.security.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:identifier) OR u.phone = :identifier")
    Optional<User> findByEmailOrPhone(@Param("identifier") String identifier);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    Optional<User> findByGymIdAndRole(Long gymId, Role role);

    java.util.List<User> findAllByPhone(String phone);

    long countByGymIdAndRoleAndStatus(Long gymId, Role role, String status);

    /**
     * Active members of the whole gym for the max_members check. Native SQL on purpose: Hibernate
     * filters do not apply, so a Branch Admin's branch filter cannot shrink the count to one branch.
     */
    @Query(value = "SELECT COUNT(*) FROM users WHERE gym_id = :gymId AND role = 'MEMBER' AND status = 'ACTIVE'", nativeQuery = true)
    long countActiveMembersOfGym(@Param("gymId") Long gymId);
}
