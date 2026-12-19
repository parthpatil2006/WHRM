package com.whrm.doctors;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Spring Data JPA repository for DoctorProfile entities. */
@Repository
public interface DoctorProfileRepository extends JpaRepository<DoctorProfile, UUID> {

    /** Find doctor profile by user UUID. */
    Optional<DoctorProfile> findByUserId(UUID userId);

    /** Find doctor profile eagerly fetching user. */
    @Query("SELECT d FROM DoctorProfile d JOIN FETCH d.user WHERE d.user.id = :userId")
    Optional<DoctorProfile> findByUserIdWithUser(@Param("userId") UUID userId);

    /** Find unverified, non-rejected doctors for admin queue. */
    @Query("SELECT d FROM DoctorProfile d JOIN FETCH d.user WHERE d.verified = false AND d.rejected = false")
    Page<DoctorProfile> findUnverified(Pageable pageable);

    /** Count verified doctors. */
    long countByVerifiedTrue();
}
