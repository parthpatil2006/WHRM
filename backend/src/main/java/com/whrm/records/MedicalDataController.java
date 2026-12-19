package com.whrm.records;

import com.whrm.common.PageResponseDto;
import com.whrm.records.dto.AllergyDtos.AllergyDto;
import com.whrm.records.dto.AllergyDtos.AllergyRequestDto;
import com.whrm.records.dto.ConditionDtos.ConditionDto;
import com.whrm.records.dto.ConditionDtos.ConditionRequestDto;
import com.whrm.records.dto.MedicationDtos.MedicationDto;
import com.whrm.records.dto.MedicationDtos.MedicationRequestDto;
import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for patient allergies, chronic conditions, and medications. */
@RestController
@RequestMapping("/api/v1/patients/me")
@PreAuthorize("hasRole('PATIENT')")
@Tag(name = "Medical Data", description = "Allergies, chronic conditions, and medications CRUD")
public class MedicalDataController {

    private final MedicalDataService service;

    /** Constructor injection. */
    public MedicalDataController(MedicalDataService service) {
        this.service = service;
    }

    // ── Allergies ───────────────────────────────────────────────────────────

    /** List patient allergies. */
    @GetMapping("/allergies")
    public ResponseEntity<PageResponseDto<AllergyDto>> listAllergies(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listAllergies(user.getId(), page, size));
    }

    /** Create allergy. */
    @PostMapping("/allergies")
    public ResponseEntity<AllergyDto> createAllergy(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody AllergyRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createAllergy(user.getId(), req));
    }

    /** Update allergy. */
    @PutMapping("/allergies/{id}")
    public ResponseEntity<AllergyDto> updateAllergy(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @Valid @RequestBody AllergyRequestDto req) {
        return ResponseEntity.ok(service.updateAllergy(user.getId(), id, req));
    }

    /** Soft-delete allergy. */
    @DeleteMapping("/allergies/{id}")
    public ResponseEntity<Void> deleteAllergy(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        service.deleteAllergy(user.getId(), id);
        return ResponseEntity.noContent().build();
    }

    // ── Conditions ──────────────────────────────────────────────────────────

    /** List patient chronic conditions. */
    @GetMapping("/conditions")
    public ResponseEntity<PageResponseDto<ConditionDto>> listConditions(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listConditions(user.getId(), page, size));
    }

    /** Create chronic condition. */
    @PostMapping("/conditions")
    public ResponseEntity<ConditionDto> createCondition(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ConditionRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createCondition(user.getId(), req));
    }

    /** Update chronic condition. */
    @PutMapping("/conditions/{id}")
    public ResponseEntity<ConditionDto> updateCondition(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @Valid @RequestBody ConditionRequestDto req) {
        return ResponseEntity.ok(service.updateCondition(user.getId(), id, req));
    }

    /** Soft-delete chronic condition. */
    @DeleteMapping("/conditions/{id}")
    public ResponseEntity<Void> deleteCondition(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        service.deleteCondition(user.getId(), id);
        return ResponseEntity.noContent().build();
    }

    // ── Medications ─────────────────────────────────────────────────────────

    /** List patient medications. */
    @GetMapping("/medications")
    public ResponseEntity<PageResponseDto<MedicationDto>> listMedications(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listMedications(user.getId(), page, size));
    }

    /** Create medication. */
    @PostMapping("/medications")
    public ResponseEntity<MedicationDto> createMedication(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody MedicationRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createMedication(user.getId(), req));
    }

    /** Update medication. */
    @PutMapping("/medications/{id}")
    public ResponseEntity<MedicationDto> updateMedication(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @Valid @RequestBody MedicationRequestDto req) {
        return ResponseEntity.ok(service.updateMedication(user.getId(), id, req));
    }

    /** Soft-delete medication. */
    @DeleteMapping("/medications/{id}")
    public ResponseEntity<Void> deleteMedication(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        service.deleteMedication(user.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
