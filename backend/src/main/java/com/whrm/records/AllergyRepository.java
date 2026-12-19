package com.whrm.records;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Spring Data repository for Allergy entities. */
@Repository
public interface AllergyRepository extends JpaRepository<Allergy, UUID> {

    /** Paginated allergies for a patient. */
    Page<Allergy> findByPatientIdOrderByCreatedAtDesc(UUID patientId, Pageable pageable);

    /** All allergies for a patient (used for reports and emergency view). */
    List<Allergy> findByPatientIdOrderByCreatedAtDesc(UUID patientId);
}
