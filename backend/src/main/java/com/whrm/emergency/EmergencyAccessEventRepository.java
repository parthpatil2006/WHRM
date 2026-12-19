package com.whrm.emergency;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Spring Data repository for EmergencyAccessEvent entities. */
@Repository
public interface EmergencyAccessEventRepository extends JpaRepository<EmergencyAccessEvent, UUID> {

    /** Last 10 emergency access events for a patient dashboard. */
    @Query("SELECT e FROM EmergencyAccessEvent e LEFT JOIN FETCH e.actorUser "
            + "WHERE e.patient.id = :patientId ORDER BY e.createdAt DESC")
    List<EmergencyAccessEvent> findRecentByPatientId(
            @Param("patientId") UUID patientId, Pageable pageable);

    /** Cursor-paged emergency events for admin review table. */
    @Query("SELECT e FROM EmergencyAccessEvent e JOIN FETCH e.patient "
            + "LEFT JOIN FETCH e.actorUser "
            + "WHERE (:reviewed IS NULL OR e.reviewed = :reviewed) "
            + "AND (:cursorTime IS NULL OR e.createdAt < :cursorTime "
            + "     OR (e.createdAt = :cursorTime AND e.id < :cursorId)) "
            + "ORDER BY e.createdAt DESC, e.id DESC")
    List<EmergencyAccessEvent> findAdminEvents(
            @Param("reviewed") Boolean reviewed,
            @Param("cursorTime") OffsetDateTime cursorTime,
            @Param("cursorId") UUID cursorId,
            Pageable pageable);

    /** Count emergency access events per token since a cutoff timestamp (anomaly detection). */
    @Query("SELECT e.token.id, COUNT(e) FROM EmergencyAccessEvent e "
            + "WHERE e.createdAt >= :since GROUP BY e.token.id HAVING COUNT(e) > :threshold")
    List<Object[]> findTokensExceedingThreshold(
            @Param("since") OffsetDateTime since,
            @Param("threshold") long threshold);

    /** Count events created since a given timestamp (admin summary card). */
    long countByCreatedAtAfter(OffsetDateTime since);

    /** Unpaged filtered events for admin emergency reports. */
    @Query("SELECT e FROM EmergencyAccessEvent e JOIN FETCH e.patient "
            + "LEFT JOIN FETCH e.actorUser "
            + "WHERE (:fromTime IS NULL OR e.createdAt >= :fromTime) "
            + "AND (:toTime IS NULL OR e.createdAt <= :toTime) "
            + "ORDER BY e.createdAt DESC")
    List<EmergencyAccessEvent> findForReport(
            @Param("fromTime") OffsetDateTime fromTime,
            @Param("toTime") OffsetDateTime toTime);
}
