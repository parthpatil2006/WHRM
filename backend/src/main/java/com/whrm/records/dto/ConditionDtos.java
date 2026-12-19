package com.whrm.records.dto;

import com.whrm.records.Condition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** DTOs for chronic condition endpoints. */
public final class ConditionDtos {

    private ConditionDtos() {
    }

    /** Create/update condition payload. */
    public record ConditionRequestDto(
            @NotBlank @Size(max = 255) String name,
            @Size(max = 20) String icdCode,
            LocalDate diagnosedAt,
            @Size(max = 2000) String notes
    ) {
    }

    /** Response DTO for a condition. */
    public record ConditionDto(
            UUID id,
            UUID patientId,
            String name,
            String icdCode,
            LocalDate diagnosedAt,
            String notes,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        /** Map from Condition entity. */
        public static ConditionDto from(Condition c) {
            return new ConditionDto(
                    c.getId(), c.getPatient().getId(), c.getName(), c.getIcdCode(),
                    c.getDiagnosedAt(), c.getNotes(), c.getCreatedAt(), c.getUpdatedAt());
        }
    }
}
