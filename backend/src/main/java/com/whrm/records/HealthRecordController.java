package com.whrm.records;

import com.whrm.common.PageResponseDto;
import com.whrm.records.HealthRecord.RecordType;
import com.whrm.records.HealthRecordService.FileDownload;
import com.whrm.records.dto.HealthRecordDtos.HealthRecordDto;
import com.whrm.records.dto.HealthRecordDtos.RecordVersionDto;
import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** REST controller for patient and consented-doctor health record endpoints. */
@RestController
@RequestMapping("/api/v1/patients")
@Tag(name = "Health Records", description = "Immutable versioned health records and file attachments")
public class HealthRecordController {

    private final HealthRecordService service;

    /** Constructor injection. */
    public HealthRecordController(HealthRecordService service) {
        this.service = service;
    }

    /** Patient creates a new health record with optional PDF/JPEG/PNG attachment. */
    @PostMapping(value = "/me/records", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<HealthRecordDto> createMyRecord(
            @AuthenticationPrincipal User user,
            @RequestParam RecordType type,
            @RequestParam String title,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate recordDate,
            @RequestParam(required = false) String notes,
            @RequestPart(required = false) MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createForSelf(user.getId(), type, title, recordDate, notes, file));
    }

    /** Patient lists their paginated health records. */
    @GetMapping("/me/records")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<PageResponseDto<HealthRecordDto>> listMyRecords(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listForSelf(user.getId(), page, size));
    }

    /** Fetch single health record (patient owner or consented doctor). */
    @GetMapping("/me/records/{id}")
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<HealthRecordDto> getRecord(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.getRecord(user, id));
    }

    /** Fetch immutable version history for a health record. */
    @GetMapping("/me/records/{id}/versions")
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<List<RecordVersionDto>> getRecordVersions(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.getVersions(user, id));
    }

    /** Stream record attachment bytes with Content-Disposition attachment header. */
    @GetMapping("/me/records/{id}/file")
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<InputStreamResource> downloadFile(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        FileDownload download = service.downloadFile(user, id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.filename())
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(download.mimeType()))
                .body(new InputStreamResource(download.stream()));
    }

    /** Verified doctor reads records of a patient with active consent. */
    @GetMapping("/{patientId}/records")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<PageResponseDto<HealthRecordDto>> listPatientRecordsForDoctor(
            @AuthenticationPrincipal User user,
            @PathVariable UUID patientId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listForDoctor(user.getId(), patientId, page, size));
    }

    /** Verified doctor adds a health record to a patient with active consent. */
    @PostMapping(value = "/{patientId}/records", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<HealthRecordDto> createPatientRecordAsDoctor(
            @AuthenticationPrincipal User user,
            @PathVariable UUID patientId,
            @RequestParam RecordType type,
            @RequestParam String title,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate recordDate,
            @RequestParam(required = false) String notes,
            @RequestPart(required = false) MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createAsDoctor(
                        user.getId(), patientId, type, title, recordDate, notes, file));
    }
}
