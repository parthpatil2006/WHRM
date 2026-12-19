package com.whrm.audit;

import com.whrm.common.CursorResponseDto;
import com.whrm.common.CursorResponseDto.CursorPoint;
import com.whrm.patients.PatientProfileRepository;
import com.whrm.records.HealthRecordRepository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Cursor-paged query service for patient and admin audit log views. */
@Service
@Transactional(readOnly = true)
public class AuditQueryService {

    private static final int MAX_LIMIT = 100;

    private final AuditLogRepository auditRepo;
    private final PatientProfileRepository patientRepo;
    private final HealthRecordRepository healthRecordRepo;

    /** Constructor injection. */
    public AuditQueryService(
            AuditLogRepository auditRepo,
            PatientProfileRepository patientRepo,
            HealthRecordRepository healthRecordRepo) {
        this.auditRepo = auditRepo;
        this.patientRepo = patientRepo;
        this.healthRecordRepo = healthRecordRepo;
    }

    /** Patient audit query: returns only entries where actor is self or target is own profile/record. */
    public CursorResponseDto<AuditLogDto> getPatientAudit(
            UUID patientUserId, String cursor, int limit) {
        int safeLimit = Math.min(MAX_LIMIT, Math.max(1, limit));
        CursorPoint point = parseCursor(cursor);

        List<UUID> ownedResourceIds = new ArrayList<>();
        ownedResourceIds.add(patientUserId);
        patientRepo.findByUserId(patientUserId).ifPresent(profile -> {
            ownedResourceIds.add(profile.getId());
            ownedResourceIds.addAll(healthRecordRepo.findIdsByPatientId(profile.getId()));
        });

        List<AuditLog> rows = auditRepo.findPatientAudit(
                patientUserId,
                ownedResourceIds,
                point != null ? point.createdAt() : null,
                point != null ? point.id() : null,
                PageRequest.of(0, safeLimit + 1));

        return toCursorResponse(rows, safeLimit);
    }

    /** Admin audit query with optional filters and cursor pagination. */
    public CursorResponseDto<AuditLogDto> getAdminAudit(
            UUID userId,
            String eventType,
            OffsetDateTime from,
            OffsetDateTime to,
            String cursor,
            int limit) {
        int safeLimit = Math.min(MAX_LIMIT, Math.max(1, limit));
        CursorPoint point = parseCursor(cursor);
        String cleanEventType = (eventType != null && !eventType.isBlank())
                ? eventType.trim() : null;

        List<AuditLog> rows = auditRepo.findAdminAudit(
                userId,
                cleanEventType,
                from,
                to,
                point != null ? point.createdAt() : null,
                point != null ? point.id() : null,
                PageRequest.of(0, safeLimit + 1));

        return toCursorResponse(rows, safeLimit);
    }

    private CursorPoint parseCursor(String cursor) {
        try {
            return CursorResponseDto.decodeCursor(cursor);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        }
    }

    private CursorResponseDto<AuditLogDto> toCursorResponse(List<AuditLog> rows, int limit) {
        boolean hasMore = rows.size() > limit;
        List<AuditLog> slice = hasMore ? rows.subList(0, limit) : rows;
        String nextCursor = null;
        if (hasMore && !slice.isEmpty()) {
            AuditLog last = slice.get(slice.size() - 1);
            nextCursor = CursorResponseDto.encodeCursor(last.getCreatedAt(), last.getId());
        }
        return new CursorResponseDto<>(
                slice.stream().map(AuditLogDto::from).toList(),
                nextCursor,
                hasMore);
    }
}
