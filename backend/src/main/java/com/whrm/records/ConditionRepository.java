package com.whrm.records;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Spring Data repository for Condition entities. */
@Repository
public interface ConditionRepository extends JpaRepository<Condition, UUID> {

    /** Paginated conditions for a patient. */
    Page<Condition> findByPatientIdOrderByCreatedAtDesc(UUID patientId, Pageable pageable);

    /** All conditions for a patient. */
    List<Condition> findByPatientIdOrderByCreatedAtDesc(UUID patientId);

    /** Count active conditions for dashboard summary. */
    long countByPatientId(UUID patientId);
}
