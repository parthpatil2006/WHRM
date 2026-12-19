package com.whrm.consent;

import com.whrm.consent.ConsentDtos.ConsentDto;
import com.whrm.consent.ConsentDtos.ConsentRequestDto;
import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for consent request, approval, rejection, revocation, and listing. */
@RestController
@RequestMapping("/api/v1/consent")
@Tag(name = "Consent", description = "Doctor consent requests and patient approve/reject/revoke lifecycle")
public class ConsentController {

    private final ConsentService service;

    /** Constructor injection. */
    public ConsentController(ConsentService service) {
        this.service = service;
    }

    /** Doctor requests consent to access a patient's records. */
    @PostMapping("/request")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<ConsentDto> requestConsent(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ConsentRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.requestConsent(user.getId(), req));
    }

    /** Patient lists pending consent requests. */
    @GetMapping("/patient/pending")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<List<ConsentDto>> getPatientPending(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.listPatientPending(user.getId()));
    }

    /** Patient lists active consents. */
    @GetMapping("/patient/active")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<List<ConsentDto>> getPatientActive(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.listPatientActive(user.getId()));
    }

    /** Patient lists full consent history across all statuses. */
    @GetMapping("/patient/history")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<List<ConsentDto>> getPatientHistory(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.listPatientHistory(user.getId()));
    }

    /** Patient approves a pending consent request. */
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<ConsentDto> approve(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.approve(user.getId(), id));
    }

    /** Patient rejects a pending consent request. */
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<ConsentDto> reject(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.reject(user.getId(), id));
    }

    /** Patient revokes an active consent. */
    @PostMapping("/{id}/revoke")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<ConsentDto> revoke(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.revoke(user.getId(), id));
    }

    /** Doctor views all consent requests they have sent. */
    @GetMapping("/doctor/my-requests")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<List<ConsentDto>> getDoctorRequests(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.listDoctorRequests(user.getId()));
    }
}
