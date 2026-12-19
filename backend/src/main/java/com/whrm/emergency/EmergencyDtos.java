package com.whrm.emergency;

import com.whrm.emergency.EmergencyAccessEvent.AccessType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** DTOs for public emergency view, break-glass access, and event logs. */
public final class EmergencyDtos {

    private EmergencyDtos() {
    }

    /** Public critical-only view returned by GET /api/v1/emergency/{token}. */
    public record EmergencyViewDto(
            String fullName,
            int age,
            String bloodGroup,
            List<String> allergies,
            List<String> chronicConditions,
            List<String> criticalMedications,
            String emergencyContactName,
            String emergencyContactPhone
    ) {
    }

    /** Request payload for verified-doctor break-glass access. */
    public record BreakGlassRequestDto(
            @NotBlank String whrmId,
            @NotBlank @Size(min = 5, max = 1000) String reason
    ) {
    }

    /** Response returned when break-glass temporary consent is granted. */
    public record BreakGlassResponseDto(
            UUID patientId,
            String patientName,
            String whrmId,
            OffsetDateTime accessExpiresAt
    ) {
    }

    /** Emergency access event entry for patient history and admin review. */
    public record EmergencyEventDto(
            UUID id,
            UUID patientId,
            String patientName,
            String patientWhrmId,
            AccessType accessType,
            UUID actorUserId,
            String actorEmail,
            String breakGlassReason,
            String ipAddress,
            boolean reviewed,
            UUID reviewedBy,
            OffsetDateTime reviewedAt,
            OffsetDateTime createdAt
    ) {
        /** Map from EmergencyAccessEvent entity. */
        public static EmergencyEventDto from(EmergencyAccessEvent e) {
            return new EmergencyEventDto(
                    e.getId(),
                    e.getPatient().getId(),
                    e.getPatient().getFullName(),
                    e.getPatient().getWhrmId(),
                    e.getAccessType(),
                    e.getActorUser() != null ? e.getActorUser().getId() : null,
                    e.getActorUser() != null ? e.getActorUser().getEmail() : null,
                    e.getBreakGlassReason(),
                    e.getIpAddress(),
                    e.isReviewed(),
                    e.getReviewedBy() != null ? e.getReviewedBy().getId() : null,
                    e.getReviewedAt(),
                    e.getCreatedAt());
        }
    }
}
