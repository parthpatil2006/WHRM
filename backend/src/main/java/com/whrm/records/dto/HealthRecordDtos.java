package com.whrm.records.dto;

import com.whrm.records.HealthRecord;
import com.whrm.records.HealthRecord.RecordType;
import com.whrm.records.RecordVersion;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** DTOs for health records and version snapshots. */
public final class HealthRecordDtos {

    private HealthRecordDtos() {
    }

    /** Response DTO for a health record. */
    public record HealthRecordDto(
            UUID id,
            UUID patientId,
            RecordType type,
            String title,
            LocalDate recordDate,
            String notes,
            UUID authorUserId,
            String authorEmail,
            String fileOriginalName,
            String fileMimeType,
            boolean hasAttachment,
            int currentVersion,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        /** Map from HealthRecord entity. */
        public static HealthRecordDto from(HealthRecord r) {
            return new HealthRecordDto(
                    r.getId(),
                    r.getPatient().getId(),
                    r.getType(),
                    r.getTitle(),
                    r.getRecordDate(),
                    r.getNotes(),
                    r.getAuthor().getId(),
                    r.getAuthor().getEmail(),
                    r.getFileOriginalName(),
                    r.getFileMimeType(),
                    r.getFileReference() != null && !r.getFileReference().isBlank(),
                    r.getCurrentVersion(),
                    r.getCreatedAt(),
                    r.getUpdatedAt());
        }
    }

    /** Response DTO for an immutable record version snapshot. */
    public record RecordVersionDto(
            UUID id,
            UUID recordId,
            int versionNumber,
            String snapshotJson,
            UUID changedByUserId,
            String changedByEmail,
            OffsetDateTime createdAt
    ) {
        /** Map from RecordVersion entity. */
        public static RecordVersionDto from(RecordVersion v) {
            return new RecordVersionDto(
                    v.getId(),
                    v.getRecord().getId(),
                    v.getVersionNumber(),
                    v.getSnapshotJson(),
                    v.getChangedBy().getId(),
                    v.getChangedBy().getEmail(),
                    v.getCreatedAt());
        }
    }
}
