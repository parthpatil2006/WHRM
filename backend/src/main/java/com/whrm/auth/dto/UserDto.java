package com.whrm.auth.dto;

import com.whrm.users.User.Role;
import java.util.UUID;

/** DTO representing a user in responses. */
public record UserDto(
        UUID id,
        String email,
        Role role,
        boolean emailVerified
) {
}
