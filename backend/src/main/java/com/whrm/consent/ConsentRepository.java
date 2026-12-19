package com.whrm.consent;

import com.whrm.consent.Consent.Status;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Spring Data repository for Consent entities. */
@Repository
public interface ConsentRepository extends JpaRepository<Consent, UUID> {

    /** Find consents for a patient filtered by status. */
    @Query("SELECT c FROM Consent c JOIN FETCH c.patient JOIN FETCH c.doctorUser "
            + "WHERE c.patient.id = :patientId AND c.status = :status "
            + "ORDER BY c.requestedAt DESC")
    List<Consent> findByPatientIdAndStatus(
            @Param("patientId") UUID patientId,
            @Param("status") Status status);

    /** Find all consents for a patient across all statuses. */
    @Query("SELECT c FROM Consent c JOIN FETCH c.patient JOIN FETCH c.doctorUser "
            + "WHERE c.patient.id = :patientId ORDER BY c.requestedAt DESC")
    List<Consent> findAllByPatientId(@Param("patientId") UUID patientId);

    /** Find all consents requested by a doctor. */
    @Query("SELECT c FROM Consent c JOIN FETCH c.patient JOIN FETCH c.doctorUser "
            + "WHERE c.doctorUser.id = :doctorUserId ORDER BY c.requestedAt DESC")
    List<Consent> findByDoctorUserId(@Param("doctorUserId") UUID doctorUserId);

    /** Find active non-expired consents between a doctor and patient. */
    @Query("SELECT c FROM Consent c WHERE c.patient.id = :patientId "
            + "AND c.doctorUser.id = :doctorUserId AND c.status = 'ACTIVE' "
            + "AND (c.expiresAt IS NULL OR c.expiresAt > :now)")
    List<Consent> findActiveConsents(
            @Param("patientId") UUID patientId,
            @Param("doctorUserId") UUID doctorUserId,
            @Param("now") OffsetDateTime now);

    /** Find active consents whose expiry timestamp has passed. */
    @Query("SELECT c FROM Consent c WHERE c.status = 'ACTIVE' "
            + "AND c.expiresAt IS NOT NULL AND c.expiresAt < :now")
    List<Consent> findExpiredActive(@Param("now") OffsetDateTime now);

    /** Check whether a non-expired active consent already exists for this pair. */
    @Query("SELECT COUNT(c) > 0 FROM Consent c WHERE c.patient.id = :patientId "
            + "AND c.doctorUser.id = :doctorUserId AND c.status = 'ACTIVE' "
            + "AND (c.expiresAt IS NULL OR c.expiresAt > :now)")
    boolean existsActiveConsent(
            @Param("patientId") UUID patientId,
            @Param("doctorUserId") UUID doctorUserId,
            @Param("now") OffsetDateTime now);
}
