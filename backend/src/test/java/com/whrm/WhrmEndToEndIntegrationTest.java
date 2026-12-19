package com.whrm;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whrm.config.RateLimitFilter;
import com.whrm.consent.Consent;
import com.whrm.consent.Consent.Scope;
import com.whrm.consent.Consent.Status;
import com.whrm.consent.ConsentRepository;
import com.whrm.consent.ConsentService;
import com.whrm.doctors.DoctorProfile;
import com.whrm.doctors.DoctorProfileRepository;
import com.whrm.emergency.EmergencyAccessEventRepository;
import com.whrm.emergency.EmergencyService;
import com.whrm.notifications.OutboxNotificationRepository;
import com.whrm.patients.PatientProfile;
import com.whrm.patients.PatientProfileRepository;
import com.whrm.users.User;
import com.whrm.users.User.Role;
import com.whrm.users.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** End-to-end integration tests covering Phases 3, 4, 5, 6, 8, and 9. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WhrmEndToEndIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private DoctorProfileRepository doctorProfileRepo;

    @Autowired
    private PatientProfileRepository patientProfileRepo;

    @Autowired
    private ConsentRepository consentRepo;

    @Autowired
    private ConsentService consentService;

    @Autowired
    private EmergencyService emergencyService;

    @Autowired
    private EmergencyAccessEventRepository emergencyEventRepo;

    @Autowired
    private OutboxNotificationRepository outboxRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        rateLimitFilter.clearBuckets();
        rest.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            h.setBearerAuth(token);
        }
        return h;
    }

    private String registerVerifyAndLogin(String email, Role role) throws Exception {
        if (userRepo.findByEmail(email).isEmpty()) {
            String regJson = """
                    {"email":"%s","password":"Str0ng@Pass!1","role":"%s","fullName":"Dr. Test User","registrationNumber":"MCI-%s"}
                    """.formatted(email, role.name(), UUID.randomUUID().toString().substring(0, 8));
            ResponseEntity<String> regResp = rest.exchange(
                    url("/api/v1/auth/register"), HttpMethod.POST,
                    new HttpEntity<>(regJson, authHeaders(null)), String.class);
            assertThat(regResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }
        User u = userRepo.findByEmail(email).orElseThrow();
        u.setEmailVerified(true);
        userRepo.save(u);

        String loginJson = """
                {"email":"%s","password":"Str0ng@Pass!1"}
                """.formatted(email);
        ResponseEntity<String> loginResp = rest.exchange(
                url("/api/v1/auth/login"), HttpMethod.POST,
                new HttpEntity<>(loginJson, authHeaders(null)), String.class);
        assertThat(loginResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return mapper.readTree(loginResp.getBody()).get("accessToken").asText();
    }

    private String createAdminAndLogin(String email) throws Exception {
        if (userRepo.findByEmail(email).isEmpty()) {
            User admin = new User();
            admin.setEmail(email);
            admin.setPasswordHash(passwordEncoder.encode("Str0ng@Pass!1"));
            admin.setRole(Role.ADMIN);
            admin.setEmailVerified(true);
            userRepo.save(admin);
        }
        String loginJson = """
                {"email":"%s","password":"Str0ng@Pass!1"}
                """.formatted(email);
        ResponseEntity<String> resp = rest.exchange(
                url("/api/v1/auth/login"), HttpMethod.POST,
                new HttpEntity<>(loginJson, authHeaders(null)), String.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return mapper.readTree(resp.getBody()).get("accessToken").asText();
    }

    private JsonNode createPatientProfile(String token, String fullName) throws Exception {
        String body = """
                {
                  "fullName": "%s",
                  "dateOfBirth": "1990-06-15",
                  "gender": "FEMALE",
                  "bloodGroup": "O+",
                  "address": "123 Park Street, Kolkata",
                  "emergencyContactName": "Amit Roy",
                  "emergencyContactPhone": "+91-99887-76655",
                  "emergencyContactEmail": "amit@example.com",
                  "insurerName": "HDFC Ergo",
                  "insurerPolicyNumber": "POL-998877",
                  "insurerEmail": "claims@hdfc.example.com"
                }
                """.formatted(fullName);
        ResponseEntity<String> resp = rest.exchange(
                url("/api/v1/patients/me/profile"), HttpMethod.POST,
                new HttpEntity<>(body, authHeaders(token)), String.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return mapper.readTree(resp.getBody());
    }

    private ResponseEntity<String> uploadRecord(
            String token, String path, String title, byte[] fileBytes,
            String filename, String contentType) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("type", "REPORT");
        parts.add("title", title);
        parts.add("recordDate", "2026-01-10");
        parts.add("notes", "Clinical note");
        if (fileBytes != null) {
            ByteArrayResource resource = new ByteArrayResource(fileBytes) {
                @Override
                public String getFilename() {
                    return filename;
                }
            };
            HttpHeaders fileHeaders = new HttpHeaders();
            fileHeaders.setContentType(MediaType.parseMediaType(contentType));
            parts.add("file", new HttpEntity<>(resource, fileHeaders));
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(token);
        return rest.exchange(url(path), HttpMethod.POST, new HttpEntity<>(parts, headers), String.class);
    }

    @Test
    void phase3_profileEncryptionAllergyRecordsAndOwnership() throws Exception {
        String patientAToken = registerVerifyAndLogin("p3a@test.com", Role.PATIENT);
        String patientBToken = registerVerifyAndLogin("p3b@test.com", Role.PATIENT);

        JsonNode profile = createPatientProfile(patientAToken, "Asha Nair");
        String whrmId = profile.get("whrmId").asText();
        assertThat(whrmId).matches("WHRM-\\d{4}-\\d{6}");

        // Second profile create -> 409
        ResponseEntity<String> dupProfile = rest.exchange(
                url("/api/v1/patients/me/profile"), HttpMethod.POST,
                new HttpEntity<>("""
                        {"fullName":"Dup","dateOfBirth":"1990-01-01"}
                        """, authHeaders(patientAToken)), String.class);
        assertThat(dupProfile.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Verify AES-256-GCM encrypted column in DB is not plaintext
        String rawDbPhone = jdbcTemplate.queryForObject(
                "SELECT emergency_contact_phone FROM patient_profiles WHERE whrm_id = ?",
                String.class, whrmId);
        assertThat(rawDbPhone).isNotBlank();
        assertThat(rawDbPhone).doesNotContain("99887");

        // Allergy CRUD + soft-delete
        ResponseEntity<String> createAllergy = rest.exchange(
                url("/api/v1/patients/me/allergies"), HttpMethod.POST,
                new HttpEntity<>("""
                        {"substance":"Penicillin","reaction":"Hives","severity":"SEVERE"}
                        """, authHeaders(patientAToken)), String.class);
        assertThat(createAllergy.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String allergyId = mapper.readTree(createAllergy.getBody()).get("id").asText();

        ResponseEntity<Void> delAllergy = rest.exchange(
                url("/api/v1/patients/me/allergies/" + allergyId), HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(patientAToken)), Void.class);
        assertThat(delAllergy.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> listAllergies = rest.exchange(
                url("/api/v1/patients/me/allergies"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(patientAToken)), String.class);
        assertThat(mapper.readTree(listAllergies.getBody()).get("totalElements").asInt()).isZero();

        // Health record upload: PDF -> 201, invalid MIME -> 400
        byte[] pdfBytes = "%PDF-1.4 sample".getBytes(StandardCharsets.UTF_8);
        ResponseEntity<String> recResp = uploadRecord(
                patientAToken, "/api/v1/patients/me/records", "CBC Report",
                pdfBytes, "cbc.pdf", "application/pdf");
        assertThat(recResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String recordId = mapper.readTree(recResp.getBody()).get("id").asText();

        ResponseEntity<String> badMimeResp = uploadRecord(
                patientAToken, "/api/v1/patients/me/records", "Bad File",
                "exec".getBytes(StandardCharsets.UTF_8), "bad.exe", "application/octet-stream");
        assertThat(badMimeResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // Version history v1 present
        ResponseEntity<String> versionsResp = rest.exchange(
                url("/api/v1/patients/me/records/" + recordId + "/versions"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(patientAToken)), String.class);
        assertThat(versionsResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(mapper.readTree(versionsResp.getBody()).get(0).get("versionNumber").asInt())
                .isEqualTo(1);

        // Ownership: Patient B cannot read Patient A's record -> 403
        createPatientProfile(patientBToken, "Patient B");
        ResponseEntity<String> forbidden = rest.exchange(
                url("/api/v1/patients/me/records/" + recordId), HttpMethod.GET,
                new HttpEntity<>(authHeaders(patientBToken)), String.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void phase4And5_doctorVerificationConsentExpiryAndAuditIsolation() throws Exception {
        String patientToken = registerVerifyAndLogin("p4@test.com", Role.PATIENT);
        String doctorToken = registerVerifyAndLogin("d4@test.com", Role.DOCTOR);
        String adminToken = createAdminAndLogin("a4@test.com");

        JsonNode profile = createPatientProfile(patientToken, "Rohan Kapoor");
        String whrmId = profile.get("whrmId").asText();
        UUID patientId = UUID.fromString(profile.get("id").asText());

        // Unverified doctor cannot lookup patient -> 403
        ResponseEntity<String> unverifiedLookup = rest.exchange(
                url("/api/v1/patients/lookup/" + whrmId), HttpMethod.GET,
                new HttpEntity<>(authHeaders(doctorToken)), String.class);
        assertThat(unverifiedLookup.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Patient cannot call admin endpoint -> 403
        ResponseEntity<String> patientAdmin = rest.exchange(
                url("/api/v1/admin/doctors/unverified"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(patientToken)), String.class);
        assertThat(patientAdmin.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Admin approves doctor
        User docUser = userRepo.findByEmail("d4@test.com").orElseThrow();
        DoctorProfile dp = doctorProfileRepo.findByUserId(docUser.getId()).orElseThrow();
        ResponseEntity<String> approveDoc = rest.exchange(
                url("/api/v1/admin/doctors/" + dp.getId() + "/approve"), HttpMethod.POST,
                new HttpEntity<>(authHeaders(adminToken)), String.class);
        assertThat(approveDoc.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(mapper.readTree(approveDoc.getBody()).get("verified").asBoolean()).isTrue();

        // Verified doctor lookup -> 200
        ResponseEntity<String> lookup = rest.exchange(
                url("/api/v1/patients/lookup/" + whrmId), HttpMethod.GET,
                new HttpEntity<>(authHeaders(doctorToken)), String.class);
        assertThat(lookup.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(mapper.readTree(lookup.getBody()).get("fullName").asText()).isEqualTo("Rohan Kapoor");

        // Doctor requests consent
        ResponseEntity<String> reqConsent = rest.exchange(
                url("/api/v1/consent/request"), HttpMethod.POST,
                new HttpEntity<>("""
                        {"whrmId":"%s","scope":"FULL","durationHours":24}
                        """.formatted(whrmId), authHeaders(doctorToken)), String.class);
        assertThat(reqConsent.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String consentId = mapper.readTree(reqConsent.getBody()).get("id").asText();

        // Patient approves consent
        ResponseEntity<String> approveConsent = rest.exchange(
                url("/api/v1/consent/" + consentId + "/approve"), HttpMethod.POST,
                new HttpEntity<>(authHeaders(patientToken)), String.class);
        assertThat(approveConsent.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Doctor reads records -> 200
        ResponseEntity<String> docRead = rest.exchange(
                url("/api/v1/patients/" + patientId + "/records"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(doctorToken)), String.class);
        assertThat(docRead.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Patient revokes consent -> doctor read returns 403
        ResponseEntity<String> revoke = rest.exchange(
                url("/api/v1/consent/" + consentId + "/revoke"), HttpMethod.POST,
                new HttpEntity<>(authHeaders(patientToken)), String.class);
        assertThat(revoke.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> afterRevoke = rest.exchange(
                url("/api/v1/patients/" + patientId + "/records"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(doctorToken)), String.class);
        assertThat(afterRevoke.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Expired consent -> scheduled expiry job marks EXPIRED and doctor read -> 403
        PatientProfile pEntity = patientProfileRepo.findById(patientId).orElseThrow();
        Consent expired = new Consent();
        expired.setPatient(pEntity);
        expired.setDoctorUser(docUser);
        expired.setScope(Scope.FULL);
        expired.setStatus(Status.ACTIVE);
        expired.setExpiresAt(OffsetDateTime.now().minusSeconds(10));
        consentRepo.save(expired);
        assertThat(consentService.expireOverdueConsents()).isGreaterThanOrEqualTo(1);

        ResponseEntity<String> afterExpiry = rest.exchange(
                url("/api/v1/patients/" + patientId + "/records"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(doctorToken)), String.class);
        assertThat(afterExpiry.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Phase 5: Patient audit isolation & admin audit filter
        String otherPatientToken = registerVerifyAndLogin("p5other@test.com", Role.PATIENT);
        ResponseEntity<String> otherAudit = rest.exchange(
                url("/api/v1/patients/me/audit"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(otherPatientToken)), String.class);
        assertThat(otherAudit.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode otherAuditData = mapper.readTree(otherAudit.getBody()).get("data");
        for (JsonNode entry : otherAuditData) {
            assertThat(entry.get("actorUserId").asText())
                    .isEqualTo(userRepo.findByEmail("p5other@test.com").orElseThrow().getId().toString());
        }

        ResponseEntity<String> adminAudit = rest.exchange(
                url("/api/v1/admin/audit?eventType=CONSENT_GRANTED"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(adminToken)), String.class);
        assertThat(adminAudit.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(mapper.readTree(adminAudit.getBody()).get("data").size()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void phase6And8And9_emergencyQrBreakGlassAnomalyReportsAndHeaders() throws Exception {
        String patientToken = registerVerifyAndLogin("p6@test.com", Role.PATIENT);
        String doctorToken = registerVerifyAndLogin("d6@test.com", Role.DOCTOR);
        String adminToken = createAdminAndLogin("a6@test.com");

        JsonNode profile = createPatientProfile(patientToken, "Meera Joshi");
        String whrmId = profile.get("whrmId").asText();
        UUID patientId = UUID.fromString(profile.get("id").asText());
        String initialToken = profile.get("emergencyToken").asText();
        assertThat(initialToken).isNotBlank();

        // Approve doctor
        User docUser = userRepo.findByEmail("d6@test.com").orElseThrow();
        DoctorProfile dp = doctorProfileRepo.findByUserId(docUser.getId()).orElseThrow();
        rest.exchange(url("/api/v1/admin/doctors/" + dp.getId() + "/approve"), HttpMethod.POST,
                new HttpEntity<>(authHeaders(adminToken)), String.class);

        // QR card PNG returns valid image/png
        ResponseEntity<byte[]> qrResp = rest.exchange(
                url("/api/v1/patients/me/qr-card"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(patientToken)), byte[].class);
        assertThat(qrResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(qrResp.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
        assertThat(qrResp.getBody()).isNotEmpty();

        // Verify security headers on response (Phase 9)
        assertThat(qrResp.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(qrResp.getHeaders().getFirst("X-Frame-Options")).isEqualTo("DENY");
        assertThat(qrResp.getHeaders().getFirst("Content-Security-Policy"))
                .isEqualTo("default-src 'self'");

        // Regenerate token -> old returns 404, new returns 200 with ONLY allowed fields
        ResponseEntity<String> regenResp = rest.exchange(
                url("/api/v1/patients/me/emergency-token/regenerate"), HttpMethod.POST,
                new HttpEntity<>(authHeaders(patientToken)), String.class);
        assertThat(regenResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        String newToken = mapper.readTree(regenResp.getBody()).get("token").asText();

        ResponseEntity<String> revokedCall = rest.getForEntity(
                url("/api/v1/emergency/" + initialToken), String.class);
        assertThat(revokedCall.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        long eventsBefore = emergencyEventRepo.count();
        long outboxBefore = outboxRepo.count();
        ResponseEntity<String> publicView = rest.getForEntity(
                url("/api/v1/emergency/" + newToken), String.class);
        assertThat(publicView.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode viewJson = mapper.readTree(publicView.getBody());
        assertThat(viewJson.get("fullName").asText()).isEqualTo("Meera Joshi");
        assertThat(viewJson.has("whrmId")).isFalse();
        assertThat(viewJson.has("insurerName")).isFalse();
        assertThat(viewJson.has("dateOfBirth")).isFalse();
        assertThat(emergencyEventRepo.count()).isGreaterThan(eventsBefore);
        assertThat(outboxRepo.count()).isGreaterThan(outboxBefore);

        // Anomaly detection: 11 scans total -> audit entry created
        for (int i = 0; i < 11; i++) {
            HttpHeaders h = new HttpHeaders();
            h.set("X-Forwarded-For", "10.1.0." + i);
            rest.exchange(url("/api/v1/emergency/" + newToken), HttpMethod.GET,
                    new HttpEntity<>(h), String.class);
        }
        assertThat(emergencyService.detectAnomalies()).isGreaterThanOrEqualTo(1);

        // Rate limit on public emergency endpoint: 21st request from same IP -> 429
        rateLimitFilter.clearBuckets();
        ResponseEntity<String> lastEmg = null;
        for (int i = 0; i < 21; i++) {
            HttpHeaders h = new HttpHeaders();
            h.set("X-Forwarded-For", "10.2.0.50");
            lastEmg = rest.exchange(url("/api/v1/emergency/" + newToken), HttpMethod.GET,
                    new HttpEntity<>(h), String.class);
        }
        assertThat(lastEmg.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        // Break-glass grants 2h consent so doctor can read patient records
        ResponseEntity<String> bgResp = rest.exchange(
                url("/api/v1/emergency/break-glass"), HttpMethod.POST,
                new HttpEntity<>("""
                        {"whrmId":"%s","reason":"Patient unconscious in ER"}
                        """.formatted(whrmId), authHeaders(doctorToken)), String.class);
        assertThat(bgResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> docRecords = rest.exchange(
                url("/api/v1/patients/" + patientId + "/records"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(doctorToken)), String.class);
        assertThat(docRecords.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Phase 8: Patient PDF & CSV + Admin Emergency PDF & Audit CSV
        ResponseEntity<byte[]> pdfResp = rest.exchange(
                url("/api/v1/patients/me/report/pdf"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(patientToken)), byte[].class);
        assertThat(pdfResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(pdfResp.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(pdfResp.getBody().length).isGreaterThan(100);

        ResponseEntity<String> csvResp = rest.exchange(
                url("/api/v1/patients/me/export/csv"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(patientToken)), String.class);
        assertThat(csvResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(csvResp.getBody()).startsWith("SECTION,WHRM_ID,FULL_NAME");

        ResponseEntity<byte[]> adminEmgPdf = rest.exchange(
                url("/api/v1/admin/reports/emergency?format=pdf"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(adminToken)), byte[].class);
        assertThat(adminEmgPdf.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(adminEmgPdf.getBody().length).isGreaterThan(100);

        ResponseEntity<String> adminAuditCsv = rest.exchange(
                url("/api/v1/admin/reports/audit?format=csv"), HttpMethod.GET,
                new HttpEntity<>(authHeaders(adminToken)), String.class);
        assertThat(adminAuditCsv.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(adminAuditCsv.getBody()).startsWith("ID,EVENT_TYPE,ACTOR_USER_ID");
    }
}
