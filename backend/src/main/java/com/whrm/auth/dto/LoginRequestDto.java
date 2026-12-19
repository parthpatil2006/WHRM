package com.whrm.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** DTO for the login endpoint. */
public record LoginRequestDto(
        @Email @NotBlank String email,
        @NotBlank String password
) {
}
