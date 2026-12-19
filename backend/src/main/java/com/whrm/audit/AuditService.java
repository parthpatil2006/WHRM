package com.whrm.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whrm.audit.AuditLog.Outcome;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Service for recording immutable audit log entries. */
@Service
public class AuditService {

    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;

    /** Constructor injection. */
    public AuditService(AuditLogRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    /** Record an audit event in its own or existing transaction. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(AuditEvent event) {
        AuditLog entry = new AuditLog();
        entry.setEventType(event.eventType());
        entry.setActorUserId(event.actorUserId());
        entry.setTargetResourceType(event.targetResourceType());
        entry.setTargetResourceId(event.targetResourceId());
        entry.setOutcome(event.outcome());
        entry.setIpAddress(event.ipAddress() != null ? event.ipAddress() : resolveRequestIp());
        entry.setCorrelationId(MDC.get("correlationId"));
        if (event.detail() != null && !event.detail().isEmpty()) {
            try {
                entry.setDetail(objectMapper.writeValueAsString(event.detail()));
            } catch (JsonProcessingException ignored) {
                entry.setDetail(null);
            }
        }
        repository.save(entry);
    }

    private String resolveRequestIp() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            HttpServletRequest req = servletAttrs.getRequest();
            String forwarded = req.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return req.getRemoteAddr();
        }
        return null;
    }

    /** Value object representing an event to audit. */
    public record AuditEvent(
            String eventType,
            UUID actorUserId,
            String targetResourceType,
            UUID targetResourceId,
            Outcome outcome,
            String ipAddress,
            Map<String, Object> detail
    ) {
        /** Convenience factory with auto-resolved IP and null detail. */
        public static AuditEvent of(
                String eventType,
                UUID actorUserId,
                String targetResourceType,
                UUID targetResourceId,
                Outcome outcome) {
            return new AuditEvent(eventType, actorUserId, targetResourceType,
                    targetResourceId, outcome, null, null);
        }

        /** Convenience factory with detail map. */
        public static AuditEvent of(
                String eventType,
                UUID actorUserId,
                String targetResourceType,
                UUID targetResourceId,
                Outcome outcome,
                Map<String, Object> detail) {
            return new AuditEvent(eventType, actorUserId, targetResourceType,
                    targetResourceId, outcome, null, detail);
        }
    }
}
