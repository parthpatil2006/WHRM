package com.whrm.audit;

import com.whrm.audit.AuditLog.Outcome;
import java.time.OffsetDateTime;
import java.util.UUID;

/** DTO representing an audit log entry in API responses. */
public record AuditLogDto(
        UUID id,
        String eventType,
        UUID actorUserId,
        String targetResourceType,
        UUID targetResourceId,
        Outcome outcome,
        String ipAddress,
        String correlationId,
        String detail,
        OffsetDateTime createdAt
) {
    /** Map from AuditLog entity. */
    public static AuditLogDto from(AuditLog a) {
        return new AuditLogDto(
                a.getId(),
                a.getEventType(),
                a.getActorUserId(),
                a.getTargetResourceType(),
                a.getTargetResourceId(),
                a.getOutcome(),
                a.getIpAddress(),
                a.getCorrelationId(),
                a.getDetail(),
                a.getCreatedAt());
    }
}
