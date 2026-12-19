package com.whrm.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** DTO for the verify-email endpoint. */
public record VerifyEmailRequestDto(
        @NotBlank String token
) {
}
