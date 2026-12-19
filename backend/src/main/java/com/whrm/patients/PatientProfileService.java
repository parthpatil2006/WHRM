package com.whrm.patients;

import com.whrm.audit.AuditLog.Outcome;
import com.whrm.audit.AuditService;
import com.whrm.audit.AuditService.AuditEvent;
import com.whrm.doctors.DoctorVerificationGuard;
import com.whrm.emergency.EmergencyTokenService;
import com.whrm.patients.dto.EmergencyTokenResponseDto;
import com.whrm.patients.dto.PatientLookupDto;
import com.whrm.patients.dto.PatientProfileCreateDto;
import com.whrm.patients.dto.PatientProfileDto;
import com.whrm.patients.dto.PatientProfileUpdateDto;
import com.whrm.users.User;
import com.whrm.users.UserRepository;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for patient profile lifecycle, lookup, and emergency QR tokens. */
@Service
@Transactional
public class PatientProfileService {

    private final PatientProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final WhrmIdGenerator whrmIdGenerator;
    private final EmergencyTokenService emergencyTokenService;
    private final DoctorVerificationGuard doctorVerificationGuard;
    private final AuditService auditService;

    /** Constructor injection. */
    public PatientProfileService(
            PatientProfileRepository profileRepository,
            UserRepository userRepository,
            WhrmIdGenerator whrmIdGenerator,
            EmergencyTokenService emergencyTokenService,
            DoctorVerificationGuard doctorVerificationGuard,
            AuditService auditService) {
        this.profileRepository = profileRepository;
        this.userRepository = userRepository;
        this.whrmIdGenerator = whrmIdGenerator;
        this.emergencyTokenService = emergencyTokenService;
        this.doctorVerificationGuard = doctorVerificationGuard;
        this.auditService = auditService;
    }

    /** Create the single lifetime profile for the authenticated patient. */
    public PatientProfileDto createProfile(UUID userId, PatientProfileCreateDto req) {
        if (profileRepository.findByUserId(userId).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Patient profile already exists");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "User not found"));

        PatientProfile profile = new PatientProfile();
        profile.setUser(user);
        profile.setWhrmId(whrmIdGenerator.nextId());
        profile.setFullName(req.fullName().trim());
        profile.setDateOfBirth(req.dateOfBirth());
        profile.setGender(req.gender());
        profile.setBloodGroup(req.bloodGroup());
        profile.setAddress(req.address());
        profile.setEmergencyContactName(req.emergencyContactName());
        profile.setEmergencyContactPhone(req.emergencyContactPhone());
        profile.setEmergencyContactEmail(req.emergencyContactEmail());
        profile.setInsurerName(req.insurerName());
        profile.setInsurerPolicyNumber(req.insurerPolicyNumber());
        profile.setInsurerEmail(req.insurerEmail());

        profileRepository.save(profile);
        String plainToken = emergencyTokenService.generateToken(profile.getId());

        auditService.log(AuditEvent.of(
                "PATIENT_PROFILE_CREATED", userId, "PATIENT_PROFILE",
                profile.getId(), Outcome.SUCCESS));

        return toDto(profile, plainToken);
    }

    /** Return the authenticated patient's profile. */
    @Transactional(readOnly = true)
    public PatientProfileDto getMyProfile(UUID userId) {
        PatientProfile profile = requireProfileByUserId(userId);
        return toDto(profile, null);
    }

    /** Update mutable demographic fields on the patient's profile. */
    public PatientProfileDto updateMyProfile(UUID userId, PatientProfileUpdateDto req) {
        PatientProfile profile = requireProfileByUserId(userId);
        profile.setFullName(req.fullName().trim());
        profile.setDateOfBirth(req.dateOfBirth());
        profile.setGender(req.gender());
        profile.setBloodGroup(req.bloodGroup());
        profile.setAddress(req.address());
        profile.setEmergencyContactName(req.emergencyContactName());
        profile.setEmergencyContactPhone(req.emergencyContactPhone());
        profile.setEmergencyContactEmail(req.emergencyContactEmail());
        profile.setInsurerName(req.insurerName());
        profile.setInsurerPolicyNumber(req.insurerPolicyNumber());
        profile.setInsurerEmail(req.insurerEmail());
        profileRepository.save(profile);

        auditService.log(AuditEvent.of(
                "PATIENT_PROFILE_UPDATED", userId, "PATIENT_PROFILE",
                profile.getId(), Outcome.SUCCESS));

        return toDto(profile, null);
    }

    /** Verified doctor lookup by WHRM ID — returns only whrmId and fullName. */
    @Transactional(readOnly = true)
    public PatientLookupDto lookupByWhrmId(UUID doctorUserId, String whrmId) {
        doctorVerificationGuard.requireVerifiedDoctor(doctorUserId);
        PatientProfile profile = profileRepository.findByWhrmId(whrmId.trim().toUpperCase())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Patient not found"));
        return new PatientLookupDto(profile.getWhrmId(), profile.getFullName());
    }

    /** Return a masked indicator confirming an emergency token exists (never exposes plaintext). */
    @Transactional(readOnly = true)
    public EmergencyTokenResponseDto getEmergencyTokenStatus(UUID userId) {
        PatientProfile profile = requireProfileByUserId(userId);
        boolean active = emergencyTokenService.hasActiveToken(profile.getId());
        return new EmergencyTokenResponseDto(
                active ? "****-ACTIVE-TOKEN-****" : null,
                active,
                active ? "Emergency token is active. Regenerate to obtain a new plaintext token."
                        : "No active emergency token. Regenerate to issue one.");
    }

    /** Revoke current emergency token and issue a new plaintext token once. */
    public EmergencyTokenResponseDto regenerateEmergencyToken(UUID userId) {
        PatientProfile profile = requireProfileByUserId(userId);
        String newToken = emergencyTokenService.regenerateToken(profile.getId());
        auditService.log(AuditEvent.of(
                "EMERGENCY_TOKEN_REGENERATED", userId, "PATIENT_PROFILE",
                profile.getId(), Outcome.SUCCESS));
        return new EmergencyTokenResponseDto(
                newToken, true, "New emergency token generated. Save or print your QR card now.");
    }

    /** Render QR card PNG for the authenticated patient. */
    @Transactional(readOnly = true)
    public byte[] getQrCardPng(UUID userId, String optionalToken) {
        PatientProfile profile = requireProfileByUserId(userId);
        return emergencyTokenService.generateQrCardPng(profile.getId(), optionalToken);
    }

    /** Resolve the PatientProfile for a user, throwing 404 if not yet created. */
    @Transactional(readOnly = true)
    public PatientProfile requireProfileByUserId(UUID userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Patient profile not created yet"));
    }

    private PatientProfileDto toDto(PatientProfile p, String emergencyToken) {
        return new PatientProfileDto(
                p.getId(),
                p.getUser().getId(),
                p.getWhrmId(),
                p.getFullName(),
                p.getDateOfBirth(),
                p.getGender(),
                p.getBloodGroup(),
                p.getAddress(),
                p.getEmergencyContactName(),
                p.getEmergencyContactPhone(),
                p.getEmergencyContactEmail(),
                p.getInsurerName(),
                p.getInsurerPolicyNumber(),
                p.getInsurerEmail(),
                emergencyToken,
                p.getCreatedAt(),
                p.getUpdatedAt());
    }
}
