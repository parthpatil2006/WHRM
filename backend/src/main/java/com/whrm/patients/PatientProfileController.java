package com.whrm.patients;

import com.whrm.patients.dto.EmergencyTokenResponseDto;
import com.whrm.patients.dto.PatientLookupDto;
import com.whrm.patients.dto.PatientProfileCreateDto;
import com.whrm.patients.dto.PatientProfileDto;
import com.whrm.patients.dto.PatientProfileUpdateDto;
import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for patient profile, QR card, emergency token, and doctor lookup. */
@RestController
@RequestMapping("/api/v1/patients")
@Tag(name = "Patients", description = "Patient profile, WHRM ID lookup, emergency token, and QR card")
public class PatientProfileController {

    private final PatientProfileService service;

    /** Constructor injection. */
    public PatientProfileController(PatientProfileService service) {
        this.service = service;
    }

    /** POST /api/v1/patients/me/profile — create patient profile and WHRM ID. */
    @PostMapping("/me/profile")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<PatientProfileDto> createProfile(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody PatientProfileCreateDto req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createProfile(user.getId(), req));
    }

    /** GET /api/v1/patients/me/profile — fetch authenticated patient's profile. */
    @GetMapping("/me/profile")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<PatientProfileDto> getMyProfile(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.getMyProfile(user.getId()));
    }

    /** PUT /api/v1/patients/me/profile — update demographic fields. */
    @PutMapping("/me/profile")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<PatientProfileDto> updateMyProfile(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody PatientProfileUpdateDto req) {
        return ResponseEntity.ok(service.updateMyProfile(user.getId(), req));
    }

    /** GET /api/v1/patients/me/emergency-token — masked token indicator. */
    @GetMapping("/me/emergency-token")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<EmergencyTokenResponseDto> getEmergencyToken(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.getEmergencyTokenStatus(user.getId()));
    }

    /** POST /api/v1/patients/me/emergency-token/regenerate — revoke old & issue new token. */
    @PostMapping("/me/emergency-token/regenerate")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<EmergencyTokenResponseDto> regenerateEmergencyToken(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.regenerateEmergencyToken(user.getId()));
    }

    /** GET /api/v1/patients/me/qr-card — QR code PNG encoding emergency URL. */
    @GetMapping(value = "/me/qr-card", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<byte[]> getQrCard(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) String token) {
        byte[] png = service.getQrCardPng(user.getId(), token);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(png);
    }

    /** GET /api/v1/patients/lookup/{whrmId} — verified doctor lookup (no medical data). */
    @GetMapping("/lookup/{whrmId}")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<PatientLookupDto> lookupByWhrmId(
            @AuthenticationPrincipal User user,
            @PathVariable String whrmId) {
        return ResponseEntity.ok(service.lookupByWhrmId(user.getId(), whrmId));
    }
}
