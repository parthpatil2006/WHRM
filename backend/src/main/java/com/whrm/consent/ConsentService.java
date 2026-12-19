package com.whrm.consent;

import com.whrm.audit.AuditLog.Outcome;
import com.whrm.audit.AuditService;
import com.whrm.audit.AuditService.AuditEvent;
import com.whrm.consent.Consent.Scope;
import com.whrm.consent.Consent.Status;
import com.whrm.consent.ConsentDtos.ConsentDto;
import com.whrm.consent.ConsentDtos.ConsentRequestDto;
import com.whrm.doctors.DoctorProfile;
import com.whrm.doctors.DoctorProfileRepository;
import com.whrm.doctors.DoctorVerificationGuard;
import com.whrm.notifications.OutboxService;
import com.whrm.patients.PatientProfile;
import com.whrm.patients.PatientProfileRepository;
import com.whrm.patients.PatientProfileService;
import com.whrm.records.HealthRecord.RecordType;
import com.whrm.users.User;
import com.whrm.users.UserRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for consent requests, approvals, rejections, revocations, and expiry. */
@Service
@Transactional
public class ConsentService {

    private static final int DEFAULT_DURATION_HOURS = 168; // 7 days

    private final ConsentRepository consentRepo;
    private final PatientProfileRepository patientRepo;
    private final PatientProfileService patientService;
    private final DoctorProfileRepository doctorProfileRepo;
    private final DoctorVerificationGuard doctorVerificationGuard;
    private final UserRepository userRepo;
    private final OutboxService outboxService;
    private final AuditService auditService;

    /** Constructor injection. */
    public ConsentService(
            ConsentRepository consentRepo,
            PatientProfileRepository patientRepo,
            PatientProfileService patientService,
            DoctorProfileRepository doctorProfileRepo,
            DoctorVerificationGuard doctorVerificationGuard,
            UserRepository userRepo,
            OutboxService outboxService,
            AuditService auditService) {
        this.consentRepo = consentRepo;
        this.patientRepo = patientRepo;
        this.patientService = patientService;
        this.doctorProfileRepo = doctorProfileRepo;
        this.doctorVerificationGuard = doctorVerificationGuard;
        this.userRepo = userRepo;
        this.outboxService = outboxService;
        this.auditService = auditService;
    }

    /** Verified doctor submits a consent request for a patient identified by WHRM ID. */
    public ConsentDto requestConsent(UUID doctorUserId, ConsentRequestDto req) {
        DoctorProfile doctorProfile = doctorVerificationGuard.requireVerifiedDoctor(doctorUserId);

        if (req.scope() == Scope.SELECTIVE
                && (req.recordTypes() == null || req.recordTypes().isEmpty())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "SELECTIVE consent requires at least one record type");
        }

        PatientProfile patient = patientRepo.findByWhrmId(req.whrmId().trim().toUpperCase())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Patient not found"));

        if (consentRepo.existsActiveConsent(patient.getId(), doctorUserId, OffsetDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Active consent already exists for this patient");
        }

        User doctorUser = userRepo.findById(doctorUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Doctor user not found"));

        OffsetDateTime expiresAt = resolveExpiry(req);
        if (expiresAt.isBefore(OffsetDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Expiry timestamp must be in the future");
        }

        Consent consent = new Consent();
        consent.setPatient(patient);
        consent.setDoctorUser(doctorUser);
        consent.setStatus(Status.PENDING);
        consent.setScope(req.scope());
        if (req.scope() == Scope.SELECTIVE && req.recordTypes() != null) {
            consent.setScopeRecordTypes(req.recordTypes().stream()
                    .map(RecordType::name)
                    .distinct()
                    .collect(Collectors.joining(",")));
        }
        consent.setRequestedAt(OffsetDateTime.now());
        consent.setExpiresAt(expiresAt);

        consentRepo.save(consent);

        PatientProfile withUser = patientRepo.findByIdWithUser(patient.getId()).orElse(patient);
        outboxService.queue(
                withUser.getUser().getEmail(),
                "New consent request from Dr. " + doctorProfile.getFullName(),
                "Dr. " + doctorProfile.getFullName() + " (Reg: "
                        + doctorProfile.getRegistrationNumber()
                        + ") requested " + req.scope() + " access to your WHRM records. "
                        + "Review this request in your Patient Dashboard.");

        auditService.log(AuditEvent.of(
                "CONSENT_REQUESTED", doctorUserId, "CONSENT",
                consent.getId(), Outcome.SUCCESS,
                Map.of("patientId", patient.getId().toString())));

        return ConsentDto.from(consent, doctorProfile);
    }

    /** Patient lists pending consent requests. */
    @Transactional(readOnly = true)
    public List<ConsentDto> listPatientPending(UUID patientUserId) {
        PatientProfile patient = patientService.requireProfileByUserId(patientUserId);
        return toDtos(consentRepo.findByPatientIdAndStatus(patient.getId(), Status.PENDING));
    }

    /** Patient lists active non-expired consents. */
    @Transactional(readOnly = true)
    public List<ConsentDto> listPatientActive(UUID patientUserId) {
        PatientProfile patient = patientService.requireProfileByUserId(patientUserId);
        OffsetDateTime now = OffsetDateTime.now();
        List<Consent> active = consentRepo.findByPatientIdAndStatus(patient.getId(), Status.ACTIVE)
                .stream()
                .filter(c -> c.getExpiresAt() == null || c.getExpiresAt().isAfter(now))
                .toList();
        return toDtos(active);
    }

    /** Patient lists full consent history across all statuses. */
    @Transactional(readOnly = true)
    public List<ConsentDto> listPatientHistory(UUID patientUserId) {
        PatientProfile patient = patientService.requireProfileByUserId(patientUserId);
        return toDtos(consentRepo.findAllByPatientId(patient.getId()));
    }

    /** Patient approves a pending consent request. */
    public ConsentDto approve(UUID patientUserId, UUID consentId) {
        PatientProfile patient = patientService.requireProfileByUserId(patientUserId);
        Consent consent = requireOwnedConsent(consentId, patient.getId());
        if (consent.getStatus() != Status.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Only PENDING consent requests can be approved");
        }
        consent.setStatus(Status.ACTIVE);
        consent.setRespondedAt(OffsetDateTime.now());
        if (consent.getExpiresAt() == null) {
            consent.setExpiresAt(OffsetDateTime.now().plusHours(DEFAULT_DURATION_HOURS));
        }
        consentRepo.save(consent);

        outboxService.queue(
                consent.getDoctorUser().getEmail(),
                "Consent approved by " + patient.getFullName(),
                patient.getFullName() + " (" + patient.getWhrmId()
                        + ") approved your consent request.");

        auditService.log(AuditEvent.of(
                "CONSENT_GRANTED", patientUserId, "CONSENT",
                consent.getId(), Outcome.SUCCESS));

        return toDto(consent);
    }

    /** Patient rejects a pending consent request. */
    public ConsentDto reject(UUID patientUserId, UUID consentId) {
        PatientProfile patient = patientService.requireProfileByUserId(patientUserId);
        Consent consent = requireOwnedConsent(consentId, patient.getId());
        if (consent.getStatus() != Status.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Only PENDING consent requests can be rejected");
        }
        consent.setStatus(Status.REJECTED);
        consent.setRespondedAt(OffsetDateTime.now());
        consentRepo.save(consent);

        outboxService.queue(
                consent.getDoctorUser().getEmail(),
                "Consent request rejected",
                patient.getFullName() + " (" + patient.getWhrmId()
                        + ") rejected your consent request.");

        auditService.log(AuditEvent.of(
                "CONSENT_REJECTED", patientUserId, "CONSENT",
                consent.getId(), Outcome.SUCCESS));

        return toDto(consent);
    }

    /** Patient revokes an active consent immediately. */
    public ConsentDto revoke(UUID patientUserId, UUID consentId) {
        PatientProfile patient = patientService.requireProfileByUserId(patientUserId);
        Consent consent = requireOwnedConsent(consentId, patient.getId());
        if (consent.getStatus() != Status.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Only ACTIVE consents can be revoked");
        }
        consent.setStatus(Status.REVOKED);
        consent.setRevokedAt(OffsetDateTime.now());
        consentRepo.save(consent);

        outboxService.queue(
                consent.getDoctorUser().getEmail(),
                "Consent revoked by " + patient.getFullName(),
                patient.getFullName() + " (" + patient.getWhrmId()
                        + ") revoked your access consent.");

        auditService.log(AuditEvent.of(
                "CONSENT_REVOKED", patientUserId, "CONSENT",
                consent.getId(), Outcome.SUCCESS));

        return toDto(consent);
    }

    /** Doctor lists all consent requests they have submitted (all statuses). */
    @Transactional(readOnly = true)
    public List<ConsentDto> listDoctorRequests(UUID doctorUserId) {
        return toDtos(consentRepo.findByDoctorUserId(doctorUserId));
    }

    /** Scheduled job (every 60s) expiring overdue ACTIVE consents and auditing each expiry. */
    @Scheduled(fixedRate = 60000)
    public int expireOverdueConsents() {
        List<Consent> expired = consentRepo.findExpiredActive(OffsetDateTime.now());
        for (Consent c : expired) {
            c.setStatus(Status.EXPIRED);
            consentRepo.save(c);
            auditService.log(AuditEvent.of(
                    "CONSENT_EXPIRED", null, "CONSENT",
                    c.getId(), Outcome.SUCCESS));
        }
        return expired.size();
    }

    private Consent requireOwnedConsent(UUID consentId, UUID patientId) {
        Consent consent = consentRepo.findById(consentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Consent not found"));
        if (!consent.getPatient().getId().equals(patientId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "You do not own this consent");
        }
        return consent;
    }

    private OffsetDateTime resolveExpiry(ConsentRequestDto req) {
        if (req.expiresAt() != null) {
            return req.expiresAt();
        }
        int hours = req.durationHours() != null ? req.durationHours() : DEFAULT_DURATION_HOURS;
        return OffsetDateTime.now().plusHours(hours);
    }

    private List<ConsentDto> toDtos(List<Consent> list) {
        return list.stream().map(this::toDto).toList();
    }

    private ConsentDto toDto(Consent c) {
        DoctorProfile dp = doctorProfileRepo.findByUserId(c.getDoctorUser().getId()).orElse(null);
        return ConsentDto.from(c, dp);
    }
}
