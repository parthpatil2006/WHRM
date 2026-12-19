package com.whrm.records;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Spring Data repository for Medication entities. */
@Repository
public interface MedicationRepository extends JpaRepository<Medication, UUID> {

    /** Paginated medications for a patient. */
    Page<Medication> findByPatientIdOrderByCreatedAtDesc(UUID patientId, Pageable pageable);

    /** All medications for a patient. */
    List<Medication> findByPatientIdOrderByCreatedAtDesc(UUID patientId);

    /** Ongoing medications (endDate is null) for emergency view and summary count. */
    List<Medication> findByPatientIdAndEndDateIsNullOrderByCreatedAtDesc(UUID patientId);

    /** Count active (ongoing) medications for a patient. */
    long countByPatientIdAndEndDateIsNull(UUID patientId);
}
