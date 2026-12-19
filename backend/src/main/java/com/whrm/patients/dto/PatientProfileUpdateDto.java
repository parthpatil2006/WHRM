package com.whrm.patients.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** DTO for updating mutable demographic fields on a patient profile. */
public record PatientProfileUpdateDto(
        @NotBlank @Size(max = 255) String fullName,
        @NotNull @Past LocalDate dateOfBirth,
        @Size(max = 20) String gender,
        @Size(max = 10) String bloodGroup,
        @Size(max = 1000) String address,
        @Size(max = 255) String emergencyContactName,
        @Size(max = 30) String emergencyContactPhone,
        @Email @Size(max = 255) String emergencyContactEmail,
        @Size(max = 255) String insurerName,
        @Size(max = 100) String insurerPolicyNumber,
        @Email @Size(max = 255) String insurerEmail
) {
}
