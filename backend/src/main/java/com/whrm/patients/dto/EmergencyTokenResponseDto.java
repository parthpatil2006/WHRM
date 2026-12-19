package com.whrm.patients.dto;

/** Response DTO for emergency token status/regeneration. */
public record EmergencyTokenResponseDto(
        String token,
        boolean configured,
        String message
) {
}
