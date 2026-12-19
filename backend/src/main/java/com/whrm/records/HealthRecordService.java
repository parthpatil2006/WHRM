package com.whrm.records;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whrm.audit.AuditLog.Outcome;
import com.whrm.audit.AuditService;
import com.whrm.audit.AuditService.AuditEvent;
import com.whrm.common.PageResponseDto;
import com.whrm.consent.Consent;
import com.whrm.consent.Consent.Scope;
import com.whrm.consent.ConsentGuard;
import com.whrm.patients.PatientProfile;
import com.whrm.patients.PatientProfileRepository;
import com.whrm.patients.PatientProfileService;
import com.whrm.records.HealthRecord.RecordType;
import com.whrm.records.StorageService.StoredFile;
import com.whrm.records.VirusScanService.ScanResult;
import com.whrm.records.dto.HealthRecordDtos.HealthRecordDto;
import com.whrm.records.dto.HealthRecordDtos.RecordVersionDto;
import com.whrm.users.User;
import com.whrm.users.User.Role;
import com.whrm.users.UserRepository;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for immutable versioned health records and file attachments. */
@Service
@Transactional
public class HealthRecordService {

    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "application/pdf", "image/jpeg", "image/png");

    private final HealthRecordRepository recordRepo;
    private final RecordVersionRepository versionRepo;
    private final PatientProfileRepository patientRepo;
    private final PatientProfileService patientProfileService;
    private final UserRepository userRepo;
    private final StorageService storageService;
    private final VirusScanService virusScanService;
    private final ConsentGuard consentGuard;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    /** Constructor injection. */
    public HealthRecordService(
            HealthRecordRepository recordRepo,
            RecordVersionRepository versionRepo,
            PatientProfileRepository patientRepo,
            PatientProfileService patientProfileService,
            UserRepository userRepo,
            StorageService storageService,
            VirusScanService virusScanService,
            ConsentGuard consentGuard,
            AuditService auditService,
            ObjectMapper objectMapper) {
        this.recordRepo = recordRepo;
        this.versionRepo = versionRepo;
        this.patientRepo = patientRepo;
        this.patientProfileService = patientProfileService;
        this.userRepo = userRepo;
        this.storageService = storageService;
        this.virusScanService = virusScanService;
        this.consentGuard = consentGuard;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    /** Create a health record for the authenticated patient. */
    public HealthRecordDto createForSelf(
            UUID patientUserId,
            RecordType type,
            String title,
            LocalDate recordDate,
            String notes,
            MultipartFile file) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(patientUserId);
        User author = userRepo.findById(patientUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "User not found"));
        return createRecord(patient, author, type, title, recordDate, notes, file);
    }

    /** Verified doctor creates a health record for a patient with active consent. */
    public HealthRecordDto createAsDoctor(
            UUID doctorUserId,
            UUID patientId,
            RecordType type,
            String title,
            LocalDate recordDate,
            String notes,
            MultipartFile file) {
        consentGuard.requireActiveConsent(doctorUserId, patientId, type);
        PatientProfile patient = patientRepo.findById(patientId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Patient not found"));
        User author = userRepo.findById(doctorUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "User not found"));
        return createRecord(patient, author, type, title, recordDate, notes, file);
    }

    private HealthRecordDto createRecord(
            PatientProfile patient,
            User author,
            RecordType type,
            String title,
            LocalDate recordDate,
            String notes,
            MultipartFile file) {
        if (title == null || title.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }
        if (recordDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Record date is required");
        }

        HealthRecord record = new HealthRecord();
        record.setPatient(patient);
        record.setType(type);
        record.setTitle(title.trim());
        record.setRecordDate(recordDate);
        record.setNotes(notes);
        record.setAuthor(author);
        record.setCurrentVersion(1);

        if (file != null && !file.isEmpty()) {
            StoredFile stored = validateScanAndStore(file);
            record.setFileReference(stored.fileReference());
            record.setFileOriginalName(stored.originalFilename());
            record.setFileMimeType(stored.mimeType());
        }

        recordRepo.save(record);
        appendVersion(record, author);

        auditService.log(AuditEvent.of(
                "RECORD_WRITE", author.getId(), "HEALTH_RECORD",
                record.getId(), Outcome.SUCCESS,
                Map.of("patientId", patient.getId().toString(), "type", type.name())));

        return HealthRecordDto.from(record);
    }

    /** List paginated records owned by the authenticated patient. */
    @Transactional(readOnly = true)
    public PageResponseDto<HealthRecordDto> listForSelf(
            UUID patientUserId, int page, int size) {
        PatientProfile patient = patientProfileService.requireProfileByUserId(patientUserId);
        var pageable = PageRequest.of(Math.max(0, page - 1), Math.min(100, Math.max(1, size)));
        Page<HealthRecordDto> result = recordRepo.findByPatientId(patient.getId(), pageable)
                .map(HealthRecordDto::from);
        auditService.log(AuditEvent.of(
                "RECORD_READ", patientUserId, "HEALTH_RECORD",
                patient.getId(), Outcome.SUCCESS));
        return PageResponseDto.from(result);
    }

    /** List paginated records for a patient as a doctor with active consent. */
    @Transactional(readOnly = true)
    public PageResponseDto<HealthRecordDto> listForDoctor(
            UUID doctorUserId, UUID patientId, int page, int size) {
        Consent consent = consentGuard.requireActiveConsent(doctorUserId, patientId, null);
        var pageable = PageRequest.of(Math.max(0, page - 1), Math.min(100, Math.max(1, size)));
        Page<HealthRecord> records;
        if (consent.getScope() == Scope.FULL) {
            records = recordRepo.findByPatientId(patientId, pageable);
        } else {
            Set<RecordType> allowed = consentGuard.allowedTypes(consent);
            if (allowed.isEmpty()) {
                records = Page.empty(pageable);
            } else {
                records = recordRepo.findByPatientIdAndTypeIn(patientId, allowed, pageable);
            }
        }
        auditService.log(AuditEvent.of(
                "RECORD_READ", doctorUserId, "HEALTH_RECORD",
                patientId, Outcome.SUCCESS));
        return PageResponseDto.from(records.map(HealthRecordDto::from));
    }

    /** Fetch a single record (enforcing patient ownership or active doctor consent). */
    @Transactional(readOnly = true)
    public HealthRecordDto getRecord(User requester, UUID recordId) {
        HealthRecord record = requireAuthorizedRecord(requester, recordId);
        auditService.log(AuditEvent.of(
                "RECORD_READ", requester.getId(), "HEALTH_RECORD",
                record.getId(), Outcome.SUCCESS));
        return HealthRecordDto.from(record);
    }

    /** Fetch immutable version history for a record owned by the patient. */
    @Transactional(readOnly = true)
    public List<RecordVersionDto> getVersions(User requester, UUID recordId) {
        HealthRecord record = requireAuthorizedRecord(requester, recordId);
        return versionRepo.findByRecordIdOrderByVersionNumberAsc(record.getId())
                .stream()
                .map(RecordVersionDto::from)
                .toList();
    }

    /** Stream attachment bytes for an authorized patient or consented doctor. */
    @Transactional(readOnly = true)
    public FileDownload downloadFile(User requester, UUID recordId) {
        HealthRecord record = requireAuthorizedRecord(requester, recordId);
        if (record.getFileReference() == null || record.getFileReference().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "No file attached to this record");
        }
        InputStream stream = storageService.retrieve(record.getFileReference());
        auditService.log(AuditEvent.of(
                "FILE_DOWNLOAD", requester.getId(), "HEALTH_RECORD",
                record.getId(), Outcome.SUCCESS));
        return new FileDownload(
                stream,
                record.getFileOriginalName() != null ? record.getFileOriginalName() : "attachment",
                record.getFileMimeType() != null
                        ? record.getFileMimeType() : "application/octet-stream");
    }

    private HealthRecord requireAuthorizedRecord(User requester, UUID recordId) {
        HealthRecord record = recordRepo.findByIdWithDetails(recordId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Health record not found"));

        if (requester.getRole() == Role.PATIENT) {
            PatientProfile myProfile = patientProfileService
                    .requireProfileByUserId(requester.getId());
            if (!record.getPatient().getId().equals(myProfile.getId())) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "You do not own this record");
            }
            return record;
        }
        if (requester.getRole() == Role.DOCTOR) {
            consentGuard.requireActiveConsent(
                    requester.getId(), record.getPatient().getId(), record.getType());
            return record;
        }
        if (requester.getRole() == Role.ADMIN) {
            return record;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
    }

    private StoredFile validateScanAndStore(MultipartFile file) {
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE, "File exceeds 10 MB limit");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported file type. Allowed: PDF, JPEG, PNG");
        }
        try {
            byte[] bytes = file.getBytes();
            ScanResult scan = virusScanService.scan(new ByteArrayInputStream(bytes));
            if (scan == ScanResult.INFECTED) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Uploaded file failed virus scan");
            }
            return storageService.store(
                    new ByteArrayInputStream(bytes),
                    file.getOriginalFilename(),
                    contentType.toLowerCase());
        } catch (IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Unable to read uploaded file");
        }
    }

    private void appendVersion(HealthRecord record, User changedBy) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", record.getId().toString());
        snapshot.put("type", record.getType().name());
        snapshot.put("title", record.getTitle());
        snapshot.put("recordDate", record.getRecordDate().toString());
        snapshot.put("notes", record.getNotes());
        snapshot.put("fileOriginalName", record.getFileOriginalName());
        snapshot.put("fileMimeType", record.getFileMimeType());
        snapshot.put("version", record.getCurrentVersion());

        RecordVersion version = new RecordVersion();
        version.setRecord(record);
        version.setVersionNumber(record.getCurrentVersion());
        version.setChangedBy(changedBy);
        try {
            version.setSnapshotJson(objectMapper.writeValueAsString(snapshot));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize record snapshot", ex);
        }
        versionRepo.save(version);
    }

    /** Streamed file descriptor for downloads. */
    public record FileDownload(InputStream stream, String filename, String mimeType) {
    }
}
