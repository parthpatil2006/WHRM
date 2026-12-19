package com.whrm.emergency;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Spring Data JPA repository for EmergencyToken entities. */
@Repository
public interface EmergencyTokenRepository extends JpaRepository<EmergencyToken, UUID> {

    /** Find active (non-revoked) token by its SHA-256 hash. */
    @Query("SELECT t FROM EmergencyToken t JOIN FETCH t.patient p JOIN FETCH p.user "
            + "WHERE t.tokenHash = :hash AND t.revoked = false")
    Optional<EmergencyToken> findActiveByTokenHash(@Param("hash") String hash);

    /** Find all active tokens for a patient. */
    List<EmergencyToken> findByPatientIdAndRevokedFalse(UUID patientId);
}
