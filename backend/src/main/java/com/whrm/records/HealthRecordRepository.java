package com.whrm.records;

import com.whrm.records.HealthRecord.RecordType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Spring Data repository for HealthRecord entities. */
@Repository
public interface HealthRecordRepository extends JpaRepository<HealthRecord, UUID> {

    /** Paginated records for a patient. */
    @Query("SELECT r FROM HealthRecord r JOIN FETCH r.author WHERE r.patient.id = :patientId "
            + "ORDER BY r.recordDate DESC, r.createdAt DESC")
    Page<HealthRecord> findByPatientId(@Param("patientId") UUID patientId, Pageable pageable);

    /** Paginated records filtered by allowed record types (selective consent). */
    @Query("SELECT r FROM HealthRecord r JOIN FETCH r.author "
            + "WHERE r.patient.id = :patientId AND r.type IN :types "
            + "ORDER BY r.recordDate DESC, r.createdAt DESC")
    Page<HealthRecord> findByPatientIdAndTypeIn(
            @Param("patientId") UUID patientId,
            @Param("types") Collection<RecordType> types,
            Pageable pageable);

    /** Fetch single record eagerly loading patient and author. */
    @Query("SELECT r FROM HealthRecord r JOIN FETCH r.patient JOIN FETCH r.author WHERE r.id = :id")
    Optional<HealthRecord> findByIdWithDetails(@Param("id") UUID id);

    /** Recent records list for reports. */
    List<HealthRecord> findTop10ByPatientIdOrderByRecordDateDescCreatedAtDesc(UUID patientId);

    /** All records for CSV export. */
    List<HealthRecord> findByPatientIdOrderByRecordDateDescCreatedAtDesc(UUID patientId);

    /** All record IDs owned by a patient (for patient audit visibility). */
    @Query("SELECT r.id FROM HealthRecord r WHERE r.patient.id = :patientId")
    List<UUID> findIdsByPatientId(@Param("patientId") UUID patientId);
}
