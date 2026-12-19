package com.whrm.audit;

import com.whrm.common.CursorResponseDto;
import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for patient and admin audit log endpoints. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Audit Log", description = "Patient and admin cursor-paged immutable audit trail")
public class AuditController {

    private final AuditQueryService queryService;

    /** Constructor injection. */
    public AuditController(AuditQueryService queryService) {
        this.queryService = queryService;
    }

    /** Patient views their own cursor-paged audit log. */
    @GetMapping("/patients/me/audit")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<CursorResponseDto<AuditLogDto>> getMyAudit(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(queryService.getPatientAudit(user.getId(), cursor, limit));
    }

    /** Admin searches cursor-paged audit log across all users. */
    @GetMapping("/admin/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CursorResponseDto<AuditLogDto>> getAdminAudit(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(
                queryService.getAdminAudit(userId, eventType, from, to, cursor, limit));
    }
}
