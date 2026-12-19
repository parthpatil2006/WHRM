package com.whrm.auth.dto;

import com.whrm.auth.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** DTO for password reset confirm. */
public record PasswordResetConfirmDto(
        @NotBlank String token,
        @NotBlank @Size(min = 12) @StrongPassword String newPassword
) {
}
