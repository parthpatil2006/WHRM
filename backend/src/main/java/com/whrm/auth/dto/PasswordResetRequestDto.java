package com.whrm.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** DTO for password reset request. */
public record PasswordResetRequestDto(
        @Email @NotBlank String email
) {
}
