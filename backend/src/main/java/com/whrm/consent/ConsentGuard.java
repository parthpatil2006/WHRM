package com.whrm.consent;

import com.whrm.consent.Consent.Scope;
import com.whrm.doctors.DoctorVerificationGuard;
import com.whrm.records.HealthRecord.RecordType;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Server-side consent guard invoked before returning or writing patient medical records for a doctor. */
@Component
public class ConsentGuard {

    private final ConsentRepository consentRepository;
    private final DoctorVerificationGuard doctorVerificationGuard;

    /** Constructor injection. */
    public ConsentGuard(
            ConsentRepository consentRepository,
            DoctorVerificationGuard doctorVerificationGuard) {
        this.consentRepository = consentRepository;
        this.doctorVerificationGuard = doctorVerificationGuard;
    }

    /**
     * Verify the doctor is verified and holds an active, non-expired consent
     * covering the requested record type (or any type when recordType is null).
     */
    @Transactional(readOnly = true)
    public Consent requireActiveConsent(
            UUID doctorUserId, UUID patientId, RecordType recordType) {
        doctorVerificationGuard.requireVerifiedDoctor(doctorUserId);
        List<Consent> active = consentRepository.findActiveConsents(
                patientId, doctorUserId, OffsetDateTime.now());
        if (active.isEmpty()) {
            throw new ConsentViolationException(
                    "No active consent exists for this patient");
        }

        for (Consent consent : active) {
            if (consent.getScope() == Scope.FULL || recordType == null) {
                return consent;
            }
            if (parseRecordTypes(consent.getScopeRecordTypes()).contains(recordType)) {
                return consent;
            }
        }
        throw new ConsentViolationException(
                "Active consent scope does not permit access to " + recordType);
    }

    /** Extract allowed record types for a consent. */
    public Set<RecordType> allowedTypes(Consent consent) {
        if (consent.getScope() == Scope.FULL) {
            return Set.of(RecordType.values());
        }
        return parseRecordTypes(consent.getScopeRecordTypes());
    }

    private Set<RecordType> parseRecordTypes(String csv) {
        if (csv == null || csv.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(RecordType::valueOf)
                .collect(Collectors.toSet());
    }
}
