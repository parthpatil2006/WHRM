package com.whrm.audit;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Append-only repository for AuditLog: only save and read operations are exposed. */
@org.springframework.stereotype.Repository
public interface AuditLogRepository extends Repository<AuditLog, UUID> {

    /** Persist a new immutable audit log row. */
    AuditLog save(AuditLog entry);

    /** Find audit entries visible to a patient (actor or target resource owned by them). */
    @Query("SELECT a FROM AuditLog a WHERE (a.actorUserId = :userId OR a.targetResourceId IN :resourceIds) "
            + "AND (:cursorTime IS NULL OR a.createdAt < :cursorTime "
            + "     OR (a.createdAt = :cursorTime AND a.id < :cursorId)) "
            + "ORDER BY a.createdAt DESC, a.id DESC")
    List<AuditLog> findPatientAudit(
            @Param("userId") UUID userId,
            @Param("resourceIds") Collection<UUID> resourceIds,
            @Param("cursorTime") OffsetDateTime cursorTime,
            @Param("cursorId") UUID cursorId,
            Pageable pageable);

    /** Admin filtered cursor-paged audit query. */
    @Query("SELECT a FROM AuditLog a WHERE "
            + "(:userId IS NULL OR a.actorUserId = :userId) "
            + "AND (:eventType IS NULL OR a.eventType = :eventType) "
            + "AND (:fromTime IS NULL OR a.createdAt >= :fromTime) "
            + "AND (:toTime IS NULL OR a.createdAt <= :toTime) "
            + "AND (:cursorTime IS NULL OR a.createdAt < :cursorTime "
            + "     OR (a.createdAt = :cursorTime AND a.id < :cursorId)) "
            + "ORDER BY a.createdAt DESC, a.id DESC")
    List<AuditLog> findAdminAudit(
            @Param("userId") UUID userId,
            @Param("eventType") String eventType,
            @Param("fromTime") OffsetDateTime fromTime,
            @Param("toTime") OffsetDateTime toTime,
            @Param("cursorTime") OffsetDateTime cursorTime,
            @Param("cursorId") UUID cursorId,
            Pageable pageable);

    /** Admin unpaged filtered export query. */
    @Query("SELECT a FROM AuditLog a WHERE "
            + "(:fromTime IS NULL OR a.createdAt >= :fromTime) "
            + "AND (:toTime IS NULL OR a.createdAt <= :toTime) "
            + "ORDER BY a.createdAt DESC")
    List<AuditLog> findForReport(
            @Param("fromTime") OffsetDateTime fromTime,
            @Param("toTime") OffsetDateTime toTime);
}
