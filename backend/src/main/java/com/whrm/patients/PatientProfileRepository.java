package com.whrm.patients;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Spring Data JPA repository for PatientProfile entities. */
@Repository
public interface PatientProfileRepository extends JpaRepository<PatientProfile, UUID> {

    /** Find profile by owning user UUID. */
    Optional<PatientProfile> findByUserId(UUID userId);

    /** Find profile by lifetime WHRM ID. */
    Optional<PatientProfile> findByWhrmId(String whrmId);

    /** Find profile eagerly fetching the user entity. */
    @Query("SELECT p FROM PatientProfile p JOIN FETCH p.user WHERE p.id = :id")
    Optional<PatientProfile> findByIdWithUser(@Param("id") UUID id);
}
