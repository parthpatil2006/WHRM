package com.whrm.patients.dto;

/** Minimal DTO returned on verified-doctor patient lookup (no medical data). */
public record PatientLookupDto(
        String whrmId,
        String fullName
) {
}
