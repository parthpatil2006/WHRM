package com.whrm.records.dto;

import com.whrm.records.Medication;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** DTOs for medication endpoints. */
public final class MedicationDtos {

    private MedicationDtos() {
    }

    /** Create/update medication payload. */
    public record MedicationRequestDto(
            @NotBlank @Size(max = 255) String name,
            @Size(max = 100) String dosage,
            @Size(max = 100) String frequency,
            LocalDate startDate,
            LocalDate endDate,
            @Size(max = 255) String prescribingDoctor
    ) {
    }

    /** Response DTO for a medication. */
    public record MedicationDto(
            UUID id,
            UUID patientId,
            String name,
            String dosage,
            String frequency,
            LocalDate startDate,
            LocalDate endDate,
            String prescribingDoctor,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        /** Map from Medication entity. */
        public static MedicationDto from(Medication m) {
            return new MedicationDto(
                    m.getId(), m.getPatient().getId(), m.getName(), m.getDosage(),
                    m.getFrequency(), m.getStartDate(), m.getEndDate(),
                    m.getPrescribingDoctor(), m.getCreatedAt(), m.getUpdatedAt());
        }
    }
}
