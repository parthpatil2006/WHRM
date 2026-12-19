package com.whrm.config;

import com.whrm.doctors.DoctorProfile;
import com.whrm.doctors.DoctorProfileRepository;
import com.whrm.patients.PatientProfileRepository;
import com.whrm.patients.PatientProfileService;
import com.whrm.patients.dto.PatientProfileCreateDto;
import com.whrm.records.Allergy.Severity;
import com.whrm.records.HealthRecord.RecordType;
import com.whrm.records.HealthRecordService;
import com.whrm.records.MedicalDataService;
import com.whrm.records.dto.AllergyDtos.AllergyRequestDto;
import com.whrm.records.dto.ConditionDtos.ConditionRequestDto;
import com.whrm.records.dto.MedicationDtos.MedicationRequestDto;
import com.whrm.users.User;
import com.whrm.users.User.Role;
import com.whrm.users.UserRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Seeds demo accounts and sample clinical data when the 'seed' Spring profile is active. */
@Component
@Profile("seed")
public class DataSeeder implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepo;
    private final DoctorProfileRepository doctorProfileRepo;
    private final PatientProfileRepository patientProfileRepo;
    private final PatientProfileService patientProfileService;
    private final MedicalDataService medicalDataService;
    private final HealthRecordService healthRecordService;
    private final PasswordEncoder passwordEncoder;

    /** Constructor injection. */
    public DataSeeder(
            UserRepository userRepo,
            DoctorProfileRepository doctorProfileRepo,
            PatientProfileRepository patientProfileRepo,
            PatientProfileService patientProfileService,
            MedicalDataService medicalDataService,
            HealthRecordService healthRecordService,
            PasswordEncoder passwordEncoder) {
        this.userRepo = userRepo;
        this.doctorProfileRepo = doctorProfileRepo;
        this.patientProfileRepo = patientProfileRepo;
        this.patientProfileService = patientProfileService;
        this.medicalDataService = medicalDataService;
        this.healthRecordService = healthRecordService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        User patientUser = ensureUser("patient@demo.whrm", "Demo@Patient123", Role.PATIENT);
        User unverifiedDoc = ensureUser("doctor.unverified@demo.whrm", "Demo@Doctor123", Role.DOCTOR);
        User verifiedDoc = ensureUser("doctor.verified@demo.whrm", "Demo@Doctor123", Role.DOCTOR);
        User adminUser = ensureUser("admin@demo.whrm", "Demo@Admin123", Role.ADMIN);

        ensureDoctorProfile(unverifiedDoc, "Dr. Ananya Verma", "MCI-2024-88412",
                "General Medicine", false, null);
        ensureDoctorProfile(verifiedDoc, "Dr. Vikram Mehta", "MCI-2019-44105",
                "Internal Medicine", true, adminUser);
        ensureSamplePatientData(patientUser);

        logger.info("Demo seed complete");
    }

    private User ensureUser(String email, String rawPassword, Role role) {
        return userRepo.findByEmail(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            u.setRole(role);
            u.setEmailVerified(true);
            u.setFailedLoginAttempts(0);
            logger.info("Seeded user: {}", email);
            return userRepo.save(u);
        });
    }

    private void ensureDoctorProfile(
            User docUser,
            String fullName,
            String regNumber,
            String specialisation,
            boolean verified,
            User verifiedBy) {
        if (doctorProfileRepo.findByUserId(docUser.getId()).isPresent()) {
            return;
        }
        DoctorProfile dp = new DoctorProfile();
        dp.setUser(docUser);
        dp.setFullName(fullName);
        dp.setRegistrationNumber(regNumber);
        dp.setSpecialisation(specialisation);
        dp.setVerified(verified);
        if (verified) {
            dp.setVerifiedAt(OffsetDateTime.now());
            dp.setVerifiedBy(verifiedBy);
        }
        doctorProfileRepo.save(dp);
    }

    private void ensureSamplePatientData(User patientUser) {
        if (patientProfileRepo.findByUserId(patientUser.getId()).isPresent()) {
            return;
        }
        patientProfileService.createProfile(
                patientUser.getId(),
                new PatientProfileCreateDto(
                        "Priya Sharma",
                        LocalDate.of(1992, 5, 14),
                        "FEMALE",
                        "B+",
                        "42 MG Road, Bengaluru, Karnataka 560001",
                        "Rahul Sharma",
                        "+91-98765-43210",
                        "rahul.sharma@demo.whrm",
                        "Star Health India",
                        "SH-2026-998811",
                        "claims@starhealth.demo.whrm"));

        medicalDataService.createAllergy(patientUser.getId(),
                new AllergyRequestDto("Penicillin", "Anaphylaxis / hives", Severity.SEVERE));
        medicalDataService.createCondition(patientUser.getId(),
                new ConditionRequestDto("Type 2 Diabetes", "E11",
                        LocalDate.of(2022, 3, 10), "Managed with diet and Metformin"));
        medicalDataService.createMedication(patientUser.getId(),
                new MedicationRequestDto("Metformin", "500mg", "Twice daily",
                        LocalDate.of(2022, 3, 12), null, "Dr. Vikram Mehta"));
        healthRecordService.createForSelf(
                patientUser.getId(),
                RecordType.REPORT,
                "Annual HbA1c & Lipid Panel",
                LocalDate.now().minusDays(14),
                "HbA1c 6.4%, fasting glucose 112 mg/dL. Continue current regimen.",
                null);
    }
}
