package com.whrm.auth.dto;

/** DTO returned on successful login. */
public record AuthResponseDto(
        String accessToken,
        UserDto user
) {
}
