package com.whrm.admin;

import com.whrm.users.User;
import com.whrm.users.User.Role;
import java.time.OffsetDateTime;
import java.util.UUID;

/** DTOs for admin management and dashboard summary endpoints. */
public final class AdminDtos {

    private AdminDtos() {
    }

    /** Admin-safe view of a user account (never exposes password hash or tokens). */
    public record AdminUserDto(
            UUID id,
            String email,
            Role role,
            boolean emailVerified,
            OffsetDateTime lockedUntil,
            OffsetDateTime createdAt
    ) {
        /** Map from User entity. */
        public static AdminUserDto from(User u) {
            return new AdminUserDto(
                    u.getId(), u.getEmail(), u.getRole(),
                    u.isEmailVerified(), u.getLockedUntil(), u.getCreatedAt());
        }
    }

    /** Summary statistics for the Admin Dashboard cards. */
    public record AdminSummaryDto(
            long totalUsers,
            long totalPatients,
            long totalDoctorsVerified,
            long emergencyEventsToday
    ) {
    }
}
