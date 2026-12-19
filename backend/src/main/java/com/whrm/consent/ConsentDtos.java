package com.whrm.consent;

import com.whrm.consent.Consent.Scope;
import com.whrm.consent.Consent.Status;
import com.whrm.doctors.DoctorProfile;
import com.whrm.records.HealthRecord.RecordType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** DTOs for consent request and management endpoints. */
public final class ConsentDtos {

    private ConsentDtos() {
    }

    /** Payload for verified doctor creating a consent request. */
    public record ConsentRequestDto(
            @NotBlank String whrmId,
            @NotNull Scope scope,
            List<RecordType> recordTypes,
            @Positive Integer durationHours,
            OffsetDateTime expiresAt
    ) {
    }

    /** Response DTO representing a consent entry. */
    public record ConsentDto(
            UUID id,
            UUID patientId,
            String patientWhrmId,
            String patientName,
            UUID doctorUserId,
            String doctorName,
            String doctorEmail,
            String doctorRegistrationNumber,
            Status status,
            Scope scope,
            List<String> scopeRecordTypes,
            OffsetDateTime requestedAt,
            OffsetDateTime expiresAt,
            OffsetDateTime respondedAt,
            OffsetDateTime revokedAt
    ) {
        /** Map from Consent entity and optional DoctorProfile. */
        public static ConsentDto from(Consent c, DoctorProfile doctorProfile) {
            List<String> types = (c.getScopeRecordTypes() == null
                    || c.getScopeRecordTypes().isBlank())
                    ? List.of()
                    : Arrays.stream(c.getScopeRecordTypes().split(","))
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .toList();
            return new ConsentDto(
                    c.getId(),
                    c.getPatient().getId(),
                    c.getPatient().getWhrmId(),
                    c.getPatient().getFullName(),
                    c.getDoctorUser().getId(),
                    doctorProfile != null ? doctorProfile.getFullName()
                            : c.getDoctorUser().getEmail(),
                    c.getDoctorUser().getEmail(),
                    doctorProfile != null ? doctorProfile.getRegistrationNumber() : null,
                    c.getStatus(),
                    c.getScope(),
                    types,
                    c.getRequestedAt(),
                    c.getExpiresAt(),
                    c.getRespondedAt(),
                    c.getRevokedAt());
        }
    }
}
