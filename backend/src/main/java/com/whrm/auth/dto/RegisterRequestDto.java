package com.whrm.auth.dto;

import com.whrm.auth.validation.StrongPassword;
import com.whrm.users.User.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** DTO for the register endpoint. */
public record RegisterRequestDto(
        @Email @NotBlank String email,
        @NotBlank @Size(min = 12) @StrongPassword String password,
        @NotNull Role role,
        @Size(max = 255) String fullName,
        @Size(max = 100) String registrationNumber,
        @Size(max = 255) String specialisation
) {
    /** Convenience 3-argument constructor for backwards compatibility. */
    public RegisterRequestDto(String email, String password, Role role) {
        this(email, password, role, null, null, null);
    }
}
