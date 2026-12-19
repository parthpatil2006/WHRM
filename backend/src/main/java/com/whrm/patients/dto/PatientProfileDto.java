package com.whrm.patients.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** DTO representing a patient profile. */
public record PatientProfileDto(
        UUID id,
        UUID userId,
        String whrmId,
        String fullName,
        LocalDate dateOfBirth,
        String gender,
        String bloodGroup,
        String address,
        String emergencyContactName,
        String emergencyContactPhone,
        String emergencyContactEmail,
        String insurerName,
        String insurerPolicyNumber,
        String insurerEmail,
        String emergencyToken,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
