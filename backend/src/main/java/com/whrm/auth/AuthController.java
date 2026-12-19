package com.whrm.auth;

import com.whrm.auth.dto.AuthResponseDto;
import com.whrm.auth.dto.LoginRequestDto;
import com.whrm.auth.dto.PasswordResetConfirmDto;
import com.whrm.auth.dto.PasswordResetRequestDto;
import com.whrm.auth.dto.RegisterRequestDto;
import com.whrm.auth.dto.UserDto;
import com.whrm.auth.dto.VerifyEmailRequestDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST controller for all /api/v1/auth endpoints. */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Registration, email verification, JWT login, refresh, logout, password reset")
public class AuthController {

    private static final String REFRESH_COOKIE_NAME = "refresh_token";
    private static final int REFRESH_COOKIE_MAX_AGE = 7 * 24 * 60 * 60; // 7 days in seconds

    private final AuthService authService;
    private final boolean cookieSecure;

    /** Constructor injection. */
    public AuthController(
            AuthService authService,
            @Value("${whrm.cookie-secure:false}") boolean cookieSecure) {
        this.authService = authService;
        this.cookieSecure = cookieSecure;
    }

    /** POST /api/v1/auth/register — 201 UserDto. */
    @PostMapping("/register")
    @Operation(summary = "Register a new PATIENT or DOCTOR account")
    public ResponseEntity<UserDto> register(@Valid @RequestBody RegisterRequestDto req) {
        UserDto user = authService.register(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(user);
    }

    /** POST /api/v1/auth/verify-email — 200 message. */
    @PostMapping("/verify-email")
    @Operation(summary = "Verify email address using token")
    public ResponseEntity<Map<String, String>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequestDto req) {
        authService.verifyEmail(req.token());
        return ResponseEntity.ok(Map.of("message", "Email verified"));
    }

    /** POST /api/v1/auth/login — 200 AuthResponseDto + httpOnly refresh cookie. */
    @PostMapping("/login")
    @Operation(summary = "Authenticate user and issue JWT + httpOnly refresh cookie")
    public ResponseEntity<AuthResponseDto> login(
            @Valid @RequestBody LoginRequestDto req,
            HttpServletResponse response) {
        AuthService.LoginResult result = authService.login(req);
        setRefreshCookie(response, result.plainRefreshToken(), REFRESH_COOKIE_MAX_AGE);
        return ResponseEntity.ok(new AuthResponseDto(result.accessToken(), result.user()));
    }

    /** POST /api/v1/auth/refresh — 200 new accessToken + new refresh cookie. */
    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token cookie and return new access token")
    public ResponseEntity<Map<String, String>> refresh(
            HttpServletRequest request,
            HttpServletResponse response) {
        String plainToken = readRefreshCookie(request);
        AuthService.RefreshResult result = authService.refresh(plainToken);
        setRefreshCookie(response, result.plainRefreshToken(), REFRESH_COOKIE_MAX_AGE);
        return ResponseEntity.ok(Map.of("accessToken", result.accessToken()));
    }

    /** POST /api/v1/auth/logout — 204. */
    @PostMapping("/logout")
    @Operation(summary = "Revoke refresh token family and clear cookie")
    public ResponseEntity<Void> logout(
            HttpServletRequest request,
            HttpServletResponse response) {
        String plainToken = readRefreshCookie(request);
        authService.logout(plainToken);
        setRefreshCookie(response, "", 0);
        return ResponseEntity.noContent().build();
    }

    /** POST /api/v1/auth/password-reset/request — 200 always. */
    @PostMapping("/password-reset/request")
    @Operation(summary = "Request a password reset email")
    public ResponseEntity<Map<String, String>> requestReset(
            @Valid @RequestBody PasswordResetRequestDto req) {
        authService.requestPasswordReset(req.email());
        return ResponseEntity.ok(Map.of("message",
                "If that email exists, a reset link was sent"));
    }

    /** POST /api/v1/auth/password-reset/confirm — 200. */
    @PostMapping("/password-reset/confirm")
    @Operation(summary = "Confirm password reset with token and new password")
    public ResponseEntity<Map<String, String>> confirmReset(
            @Valid @RequestBody PasswordResetConfirmDto req) {
        authService.confirmPasswordReset(req.token(), req.newPassword());
        return ResponseEntity.ok(Map.of("message", "Password reset successfully"));
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private void setRefreshCookie(HttpServletResponse response, String value, int maxAge) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String readRefreshCookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "No refresh token cookie");
        }
        return Arrays.stream(request.getCookies())
                .filter(c -> REFRESH_COOKIE_NAME.equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "No refresh token cookie"));
    }
}
