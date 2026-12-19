package com.whrm.emergency;

import com.whrm.audit.AuditLog.Outcome;
import com.whrm.audit.AuditService;
import com.whrm.audit.AuditService.AuditEvent;
import com.whrm.consent.Consent;
import com.whrm.consent.Consent.Scope;
import com.whrm.consent.Consent.Status;
import com.whrm.consent.ConsentRepository;
import com.whrm.doctors.DoctorProfile;
import com.whrm.doctors.DoctorVerificationGuard;
import com.whrm.emergency.EmergencyAccessEvent.AccessType;
import com.whrm.emergency.EmergencyDtos.BreakGlassRequestDto;
import com.whrm.emergency.EmergencyDtos.BreakGlassResponseDto;
import com.whrm.emergency.EmergencyDtos.EmergencyEventDto;
import com.whrm.emergency.EmergencyDtos.EmergencyViewDto;
import com.whrm.notifications.OutboxService;
import com.whrm.patients.PatientProfile;
import com.whrm.patients.PatientProfileRepository;
import com.whrm.patients.PatientProfileService;
import com.whrm.records.Allergy;
import com.whrm.records.AllergyRepository;
import com.whrm.records.Condition;
import com.whrm.records.ConditionRepository;
import com.whrm.records.Medication;
import com.whrm.records.MedicationRepository;
import com.whrm.users.User;
import com.whrm.users.User.Role;
import com.whrm.users.UserRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for public QR emergency scans, break-glass access, and anomaly detection. */
@Service
@Transactional
public class EmergencyService {

    private static final int BREAK_GLASS_HOURS = 2;
    private static final long ANOMALY_THRESHOLD = 10L;

    private final EmergencyTokenService tokenService;
    private final EmergencyTokenRepository tokenRepo;
    private final EmergencyAccessEventRepository eventRepo;
    private final PatientProfileRepository patientRepo;
    private final PatientProfileService patientService;
    private final AllergyRepository allergyRepo;
    private final ConditionRepository conditionRepo;
    private final MedicationRepository medicationRepo;
    private final ConsentRepository consentRepo;
    private final UserRepository userRepo;
    private final DoctorVerificationGuard doctorVerificationGuard;
    private final OutboxService outboxService;
    private final AuditService auditService;

    private final Map<UUID, OffsetDateTime> lastAnomalyFlagged = new ConcurrentHashMap<>();

    /** Constructor injection. */
    public EmergencyService(
            EmergencyTokenService tokenService,
            EmergencyTokenRepository tokenRepo,
            EmergencyAccessEventRepository eventRepo,
            PatientProfileRepository patientRepo,
            PatientProfileService patientService,
            AllergyRepository allergyRepo,
            ConditionRepository conditionRepo,
            MedicationRepository medicationRepo,
            ConsentRepository consentRepo,
            UserRepository userRepo,
            DoctorVerificationGuard doctorVerificationGuard,
            OutboxService outboxService,
            AuditService auditService) {
        this.tokenService = tokenService;
        this.tokenRepo = tokenRepo;
        this.eventRepo = eventRepo;
        this.patientRepo = patientRepo;
        this.patientService = patientService;
        this.allergyRepo = allergyRepo;
        this.conditionRepo = conditionRepo;
        this.medicationRepo = medicationRepo;
        this.consentRepo = consentRepo;
        this.userRepo = userRepo;
        this.doctorVerificationGuard = doctorVerificationGuard;
        this.outboxService = outboxService;
        this.auditService = auditService;
    }

    /** Public emergency scan: returns critical medical info only, logs event, queues alerts. */
    public EmergencyViewDto accessByToken(String plainToken, String ipAddress) {
        EmergencyToken token = tokenService.validatePlaintextToken(plainToken)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Invalid or revoked emergency token"));

        PatientProfile patient = token.getPatient();

        EmergencyAccessEvent event = new EmergencyAccessEvent();
        event.setToken(token);
        event.setPatient(patient);
        event.setAccessType(AccessType.QR_SCAN);
        event.setIpAddress(ipAddress);
        eventRepo.save(event);

        queueEmergencyAlerts(patient,
                "Emergency QR Card Scanned for " + patient.getFullName(),
                "An emergency QR scan occurred for " + patient.getFullName()
                        + " from IP " + (ipAddress != null ? ipAddress : "unknown") + ".");

        auditService.log(AuditEvent.of(
                "EMERGENCY_ACCESS", null, "PATIENT_PROFILE",
                patient.getId(), Outcome.SUCCESS,
                Map.of("accessType", "QR_SCAN")));

        return buildEmergencyView(patient);
    }

    /** Verified doctor break-glass access: 2h FULL consent, logged event, alerts queued. */
    public BreakGlassResponseDto breakGlass(
            UUID doctorUserId, BreakGlassRequestDto req, String ipAddress) {
        DoctorProfile doctor = doctorVerificationGuard.requireVerifiedDoctor(doctorUserId);
        PatientProfile patient = patientRepo.findByWhrmId(req.whrmId().trim().toUpperCase())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Patient not found"));
        User doctorUser = userRepo.findById(doctorUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Doctor not found"));

        EmergencyToken token = ensureActiveToken(patient);

        EmergencyAccessEvent event = new EmergencyAccessEvent();
        event.setToken(token);
        event.setPatient(patient);
        event.setAccessType(AccessType.BREAK_GLASS);
        event.setActorUser(doctorUser);
        event.setBreakGlassReason(req.reason().trim());
        event.setIpAddress(ipAddress);
        event.setReviewed(false);
        eventRepo.save(event);

        OffsetDateTime expiresAt = OffsetDateTime.now().plusHours(BREAK_GLASS_HOURS);
        Consent syntheticConsent = new Consent();
        syntheticConsent.setPatient(patient);
        syntheticConsent.setDoctorUser(doctorUser);
        syntheticConsent.setStatus(Status.ACTIVE);
        syntheticConsent.setScope(Scope.FULL);
        syntheticConsent.setRequestedAt(OffsetDateTime.now());
        syntheticConsent.setRespondedAt(OffsetDateTime.now());
        syntheticConsent.setExpiresAt(expiresAt);
        consentRepo.save(syntheticConsent);

        PatientProfile withUser = patientRepo.findByIdWithUser(patient.getId()).orElse(patient);
        String body = "Dr. " + doctor.getFullName() + " (Reg: " + doctor.getRegistrationNumber()
                + ") invoked EMERGENCY BREAK-GLASS access for " + patient.getFullName()
                + ". Reason: " + req.reason().trim() + ". Access expires at " + expiresAt + ".";
        outboxService.queue(withUser.getUser().getEmail(),
                "URGENT: Break-Glass Emergency Access Invoked", body);
        queueEmergencyAlerts(withUser,
                "URGENT: Break-Glass Emergency Access for " + patient.getFullName(), body);

        auditService.log(AuditEvent.of(
                "BREAK_GLASS", doctorUserId, "PATIENT_PROFILE",
                patient.getId(), Outcome.SUCCESS,
                Map.of("reason", req.reason().trim(), "expiresAt", expiresAt.toString())));

        return new BreakGlassResponseDto(
                patient.getId(), patient.getFullName(), patient.getWhrmId(), expiresAt);
    }

    /** Patient views last 10 emergency access events on their dashboard. */
    @Transactional(readOnly = true)
    public List<EmergencyEventDto> getMyRecentEvents(UUID patientUserId) {
        PatientProfile patient = patientService.requireProfileByUserId(patientUserId);
        return eventRepo.findRecentByPatientId(patient.getId(), PageRequest.of(0, 10))
                .stream()
                .map(EmergencyEventDto::from)
                .toList();
    }

    /** Scheduled anomaly detection (every 5 min): flags >10 scans in past 60 min. */
    @Scheduled(fixedRate = 300000)
    public int detectAnomalies() {
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime windowStart = now.minusMinutes(60);
        List<Object[]> hits = eventRepo.findTokensExceedingThreshold(windowStart, ANOMALY_THRESHOLD);

        int flaggedCount = 0;
        for (Object[] row : hits) {
            UUID tokenId = (UUID) row[0];
            long count = ((Number) row[1]).longValue();
            OffsetDateTime last = lastAnomalyFlagged.get(tokenId);
            if (last != null && last.isAfter(windowStart)) {
                continue;
            }
            lastAnomalyFlagged.put(tokenId, now);
            flaggedCount++;

            auditService.log(AuditEvent.of(
                    "EMERGENCY_ANOMALY", null, "EMERGENCY_TOKEN",
                    tokenId, Outcome.FAILURE,
                    Map.of("scanCount60m", count)));

            userRepo.findByRole(Role.ADMIN).forEach(admin ->
                    outboxService.queue(
                            admin.getEmail(),
                            "ALERT: Emergency QR Scan Anomaly Detected",
                            "Emergency token " + tokenId + " was accessed " + count
                                    + " times within the last 60 minutes."));
        }
        return flaggedCount;
    }

    private EmergencyToken ensureActiveToken(PatientProfile patient) {
        List<EmergencyToken> active = tokenRepo.findByPatientIdAndRevokedFalse(patient.getId());
        if (!active.isEmpty()) {
            return active.get(0);
        }
        tokenService.generateToken(patient.getId());
        return tokenRepo.findByPatientIdAndRevokedFalse(patient.getId()).get(0);
    }

    private EmergencyViewDto buildEmergencyView(PatientProfile patient) {
        int age = Period.between(patient.getDateOfBirth(), LocalDate.now()).getYears();

        List<String> allergies = allergyRepo.findByPatientIdOrderByCreatedAtDesc(patient.getId())
                .stream()
                .map(this::formatAllergy)
                .toList();

        List<String> conditions = conditionRepo.findByPatientIdOrderByCreatedAtDesc(patient.getId())
                .stream()
                .map(Condition::getName)
                .toList();

        List<String> criticalMeds = medicationRepo
                .findByPatientIdAndEndDateIsNullOrderByCreatedAtDesc(patient.getId())
                .stream()
                .map(this::formatMedication)
                .toList();

        return new EmergencyViewDto(
                patient.getFullName(),
                age,
                patient.getBloodGroup(),
                allergies,
                conditions,
                criticalMeds,
                patient.getEmergencyContactName(),
                patient.getEmergencyContactPhone());
    }

    private String formatAllergy(Allergy a) {
        if (a.getReaction() != null && !a.getReaction().isBlank()) {
            return a.getSubstance() + " - " + a.getReaction();
        }
        return a.getSubstance();
    }

    private String formatMedication(Medication m) {
        StringBuilder sb = new StringBuilder(m.getName());
        if (m.getDosage() != null && !m.getDosage().isBlank()) {
            sb.append(" ").append(m.getDosage());
        }
        if (m.getFrequency() != null && !m.getFrequency().isBlank()) {
            sb.append(" ").append(m.getFrequency());
        }
        return sb.toString();
    }

    private void queueEmergencyAlerts(PatientProfile patient, String subject, String body) {
        if (patient.getEmergencyContactEmail() != null
                && !patient.getEmergencyContactEmail().isBlank()) {
            outboxService.queue(patient.getEmergencyContactEmail(), subject, body);
        }
        if (patient.getInsurerEmail() != null && !patient.getInsurerEmail().isBlank()) {
            outboxService.queue(patient.getInsurerEmail(), subject, body);
        }
        if (patient.getUser() != null && patient.getUser().getEmail() != null) {
            outboxService.queue(patient.getUser().getEmail(), subject, body);
        }
    }
}
