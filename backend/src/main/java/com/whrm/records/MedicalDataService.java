package com.whrm.records;

import com.whrm.audit.AuditLog.Outcome;
import com.whrm.audit.AuditService;
import com.whrm.audit.AuditService.AuditEvent;
import com.whrm.common.PageResponseDto;
import com.whrm.patients.PatientProfile;
import com.whrm.patients.PatientProfileService;
import com.whrm.records.dto.AllergyDtos.AllergyDto;
import com.whrm.records.dto.AllergyDtos.AllergyRequestDto;
import com.whrm.records.dto.ConditionDtos.ConditionDto;
import com.whrm.records.dto.ConditionDtos.ConditionRequestDto;
import com.whrm.records.dto.MedicationDtos.MedicationDto;
import com.whrm.records.dto.MedicationDtos.MedicationRequestDto;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for patient allergies, chronic conditions, and medications CRUD. */
@Service
@Transactional
public class MedicalDataService {

    private final AllergyRepository allergyRepo;
    private final ConditionRepository conditionRepo;
    private final MedicationRepository medicationRepo;
    private final PatientProfileService patientProfileService;
    private final AuditService auditService;

    /** Constructor injection. */
    public MedicalDataService(
            AllergyRepository allergyRepo,
            ConditionRepository conditionRepo,
            MedicationRepository medicationRepo,
            PatientProfileService patientProfileService,
            AuditService auditService) {
        this.allergyRepo = allergyRepo;
        this.conditionRepo = conditionRepo;
        this.medicationRepo = medicationRepo;
        this.patientProfileService = patientProfileService;
        this.auditService = auditService;
    }

    // ── Allergies ───────────────────────────────────────────────────────────

    /** List patient's allergies (1-based page). */
    @Transactional(readOnly = true)
    public PageResponseDto<AllergyDto> listAllergies(UUID userId, int page, int size) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        var pageable = PageRequest.of(Math.max(0, page - 1), Math.min(100, Math.max(1, size)));
        var result = allergyRepo.findByPatientIdOrderByCreatedAtDesc(patient.getId(), pageable)
                .map(AllergyDto::from);
        auditService.log(AuditEvent.of(
                "RECORD_READ", userId, "ALLERGY", patient.getId(), Outcome.SUCCESS));
        return PageResponseDto.from(result);
    }

    /** Create a new allergy entry for the patient. */
    public AllergyDto createAllergy(UUID userId, AllergyRequestDto req) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Allergy entity = new Allergy();
        entity.setPatient(patient);
        entity.setSubstance(req.substance().trim());
        entity.setReaction(req.reaction());
        entity.setSeverity(req.severity());
        allergyRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "ALLERGY", entity.getId(), Outcome.SUCCESS));
        return AllergyDto.from(entity);
    }

    /** Update an existing allergy owned by the patient. */
    public AllergyDto updateAllergy(UUID userId, UUID id, AllergyRequestDto req) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Allergy entity = allergyRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Allergy not found"));
        enforceOwnership(entity.getPatient().getId(), patient.getId());
        entity.setSubstance(req.substance().trim());
        entity.setReaction(req.reaction());
        entity.setSeverity(req.severity());
        allergyRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "ALLERGY", entity.getId(), Outcome.SUCCESS));
        return AllergyDto.from(entity);
    }

    /** Soft-delete an allergy owned by the patient. */
    public void deleteAllergy(UUID userId, UUID id) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Allergy entity = allergyRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Allergy not found"));
        enforceOwnership(entity.getPatient().getId(), patient.getId());
        entity.setDeletedAt(OffsetDateTime.now());
        allergyRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "ALLERGY", entity.getId(), Outcome.SUCCESS));
    }

    // ── Conditions ──────────────────────────────────────────────────────────

    /** List patient's chronic conditions (1-based page). */
    @Transactional(readOnly = true)
    public PageResponseDto<ConditionDto> listConditions(UUID userId, int page, int size) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        var pageable = PageRequest.of(Math.max(0, page - 1), Math.min(100, Math.max(1, size)));
        var result = conditionRepo.findByPatientIdOrderByCreatedAtDesc(patient.getId(), pageable)
                .map(ConditionDto::from);
        auditService.log(AuditEvent.of(
                "RECORD_READ", userId, "CONDITION", patient.getId(), Outcome.SUCCESS));
        return PageResponseDto.from(result);
    }

    /** Create a new chronic condition entry for the patient. */
    public ConditionDto createCondition(UUID userId, ConditionRequestDto req) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Condition entity = new Condition();
        entity.setPatient(patient);
        entity.setName(req.name().trim());
        entity.setIcdCode(req.icdCode());
        entity.setDiagnosedAt(req.diagnosedAt());
        entity.setNotes(req.notes());
        conditionRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "CONDITION", entity.getId(), Outcome.SUCCESS));
        return ConditionDto.from(entity);
    }

    /** Update an existing condition owned by the patient. */
    public ConditionDto updateCondition(UUID userId, UUID id, ConditionRequestDto req) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Condition entity = conditionRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Condition not found"));
        enforceOwnership(entity.getPatient().getId(), patient.getId());
        entity.setName(req.name().trim());
        entity.setIcdCode(req.icdCode());
        entity.setDiagnosedAt(req.diagnosedAt());
        entity.setNotes(req.notes());
        conditionRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "CONDITION", entity.getId(), Outcome.SUCCESS));
        return ConditionDto.from(entity);
    }

    /** Soft-delete a condition owned by the patient. */
    public void deleteCondition(UUID userId, UUID id) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Condition entity = conditionRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Condition not found"));
        enforceOwnership(entity.getPatient().getId(), patient.getId());
        entity.setDeletedAt(OffsetDateTime.now());
        conditionRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "CONDITION", entity.getId(), Outcome.SUCCESS));
    }

    // ── Medications ─────────────────────────────────────────────────────────

    /** List patient's medications (1-based page). */
    @Transactional(readOnly = true)
    public PageResponseDto<MedicationDto> listMedications(UUID userId, int page, int size) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        var pageable = PageRequest.of(Math.max(0, page - 1), Math.min(100, Math.max(1, size)));
        var result = medicationRepo.findByPatientIdOrderByCreatedAtDesc(patient.getId(), pageable)
                .map(MedicationDto::from);
        auditService.log(AuditEvent.of(
                "RECORD_READ", userId, "MEDICATION", patient.getId(), Outcome.SUCCESS));
        return PageResponseDto.from(result);
    }

    /** Create a new medication entry for the patient. */
    public MedicationDto createMedication(UUID userId, MedicationRequestDto req) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Medication entity = new Medication();
        entity.setPatient(patient);
        entity.setName(req.name().trim());
        entity.setDosage(req.dosage());
        entity.setFrequency(req.frequency());
        entity.setStartDate(req.startDate());
        entity.setEndDate(req.endDate());
        entity.setPrescribingDoctor(req.prescribingDoctor());
        medicationRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "MEDICATION", entity.getId(), Outcome.SUCCESS));
        return MedicationDto.from(entity);
    }

    /** Update an existing medication owned by the patient. */
    public MedicationDto updateMedication(UUID userId, UUID id, MedicationRequestDto req) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Medication entity = medicationRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Medication not found"));
        enforceOwnership(entity.getPatient().getId(), patient.getId());
        entity.setName(req.name().trim());
        entity.setDosage(req.dosage());
        entity.setFrequency(req.frequency());
        entity.setStartDate(req.startDate());
        entity.setEndDate(req.endDate());
        entity.setPrescribingDoctor(req.prescribingDoctor());
        medicationRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "MEDICATION", entity.getId(), Outcome.SUCCESS));
        return MedicationDto.from(entity);
    }

    /** Soft-delete a medication owned by the patient. */
    public void deleteMedication(UUID userId, UUID id) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(userId);
        Medication entity = medicationRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Medication not found"));
        enforceOwnership(entity.getPatient().getId(), patient.getId());
        entity.setDeletedAt(OffsetDateTime.now());
        medicationRepo.save(entity);
        auditService.log(AuditEvent.of(
                "RECORD_WRITE", userId, "MEDICATION", entity.getId(), Outcome.SUCCESS));
    }

    private void enforceOwnership(UUID ownerPatientId, UUID requesterPatientId) {
        if (!ownerPatientId.equals(requesterPatientId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }
}
