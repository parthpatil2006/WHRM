package com.whrm.doctors;

import java.time.OffsetDateTime;
import java.util.UUID;

/** DTO representing a doctor profile. */
public record DoctorProfileDto(
        UUID id,
        UUID userId,
        String email,
        String fullName,
        String registrationNumber,
        String specialisation,
        boolean verified,
        boolean rejected,
        OffsetDateTime verifiedAt,
        OffsetDateTime createdAt
) {
    /** Map from DoctorProfile entity. */
    public static DoctorProfileDto from(DoctorProfile dp) {
        return new DoctorProfileDto(
                dp.getId(),
                dp.getUser().getId(),
                dp.getUser().getEmail(),
                dp.getFullName(),
                dp.getRegistrationNumber(),
                dp.getSpecialisation(),
                dp.isVerified(),
                dp.isRejected(),
                dp.getVerifiedAt(),
                dp.getCreatedAt());
    }
}
