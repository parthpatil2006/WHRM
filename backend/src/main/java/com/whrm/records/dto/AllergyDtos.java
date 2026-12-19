package com.whrm.records.dto;

import com.whrm.records.Allergy;
import com.whrm.records.Allergy.Severity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

/** DTOs for allergy endpoints. */
public final class AllergyDtos {

    private AllergyDtos() {
    }

    /** Create/update allergy payload. */
    public record AllergyRequestDto(
            @NotBlank @Size(max = 255) String substance,
            @Size(max = 1000) String reaction,
            Severity severity
    ) {
    }

    /** Response DTO for an allergy. */
    public record AllergyDto(
            UUID id,
            UUID patientId,
            String substance,
            String reaction,
            Severity severity,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        /** Map from Allergy entity. */
        public static AllergyDto from(Allergy a) {
            return new AllergyDto(
                    a.getId(), a.getPatient().getId(), a.getSubstance(),
                    a.getReaction(), a.getSeverity(), a.getCreatedAt(), a.getUpdatedAt());
        }
    }
}
