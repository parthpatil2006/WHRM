package com.whrm.auth;

import com.whrm.audit.AuditLog.Outcome;
import com.whrm.audit.AuditService;
import com.whrm.audit.AuditService.AuditEvent;
import com.whrm.auth.IdentityProvider.VerificationContext;
import com.whrm.auth.dto.LoginRequestDto;
import com.whrm.auth.dto.RegisterRequestDto;
import com.whrm.auth.dto.UserDto;
import com.whrm.doctors.DoctorProfile;
import com.whrm.doctors.DoctorProfileRepository;
import com.whrm.notifications.OutboxService;
import com.whrm.users.User;
import com.whrm.users.User.Role;
import com.whrm.users.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for all authentication flows. */
@Service
@Transactional
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCKOUT_MINUTES = 15;
    private static final int EMAIL_TOKEN_TTL_HOURS = 24;
    private static final int RESET_TOKEN_TTL_HOURS = 1;
    private static final int REFRESH_TOKEN_TTL_DAYS = 7;

    private final UserRepository userRepo;
    private final RefreshTokenRepository refreshTokenRepo;
    private final DoctorProfileRepository doctorProfileRepo;
    private final PasswordEncoder passwordEncoder;
    private final IdentityProvider identityProvider;
    private final JwtService jwtService;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final String appBaseUrl;

    /** Constructor injection. */
    public AuthService(
            UserRepository userRepo,
            RefreshTokenRepository refreshTokenRepo,
            DoctorProfileRepository doctorProfileRepo,
            PasswordEncoder passwordEncoder,
            IdentityProvider identityProvider,
            JwtService jwtService,
            OutboxService outboxService,
            AuditService auditService,
            @Value("${whrm.app-base-url:http://localhost:3000}") String appBaseUrl) {
        this.userRepo = userRepo;
        this.refreshTokenRepo = refreshTokenRepo;
        this.doctorProfileRepo = doctorProfileRepo;
        this.passwordEncoder = passwordEncoder;
        this.identityProvider = identityProvider;
        this.jwtService = jwtService;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.appBaseUrl = appBaseUrl;
    }

    // ── 2.3 Register ────────────────────────────────────────────────────────

    /** Register a new user. Returns the created UserDto (201). */
    public UserDto register(RegisterRequestDto req) {
        if (req.role() == Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Cannot self-register as ADMIN");
        }
        if (userRepo.findByEmail(req.email()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Email already registered");
        }

        User user = new User();
        user.setEmail(req.email());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(req.role());
        user.setEmailVerified(false);

        // Generate email verification token: plaintext UUID, store SHA-256 hash
        String plainToken = UUID.randomUUID().toString();
        user.setEmailVerificationToken(sha256Hex(plainToken));
        user.setEmailVerificationExpiresAt(
                OffsetDateTime.now().plusHours(EMAIL_TOKEN_TTL_HOURS));

        userRepo.save(user);

        if (req.role() == Role.DOCTOR) {
            DoctorProfile dp = new DoctorProfile();
            dp.setUser(user);
            dp.setFullName(req.fullName() != null && !req.fullName().isBlank()
                    ? req.fullName().trim() : user.getEmail());
            dp.setRegistrationNumber(
                    req.registrationNumber() != null && !req.registrationNumber().isBlank()
                            ? req.registrationNumber().trim()
                            : "PENDING-" + user.getId().toString().substring(0, 8).toUpperCase());
            dp.setSpecialisation(req.specialisation());
            dp.setVerified(false);
            doctorProfileRepo.save(dp);
        }

        outboxService.queue(
                user.getEmail(),
                "Verify your WHRM email",
                "Open this link to verify your WHRM account: "
                        + appBaseUrl + "/verify-email?token=" + plainToken);

        return toDto(user);
    }

    // ── 2.4 Verify email ────────────────────────────────────────────────────

    /** Verify email by hashed token. */
    public void verifyEmail(String plainToken) {
        String hash = sha256Hex(plainToken);
        User user = userRepo.findByEmailVerificationToken(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Invalid or expired verification token"));

        if (user.getEmailVerificationExpiresAt() == null
                || user.getEmailVerificationExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid or expired verification token");
        }

        user.setEmailVerified(true);
        user.setEmailVerificationToken(null);
        user.setEmailVerificationExpiresAt(null);
        userRepo.save(user);
    }

    // ── 2.6 Login ───────────────────────────────────────────────────────────

    /** Authenticate the user; returns access token and user DTO. */
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public LoginResult login(LoginRequestDto req) {
        // Generic 401 on lookup failure — no enumeration
        Optional<User> opt = userRepo.findByEmail(req.email());
        if (opt.isEmpty()) {
            auditService.log(AuditEvent.of(
                    "LOGIN_FAILURE", null, "USER", null, Outcome.FAILURE));
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Invalid credentials");
        }
        User user = opt.get();

        if (!user.isEmailVerified()) {
            auditService.log(AuditEvent.of(
                    "LOGIN_FAILURE", user.getId(), "USER", user.getId(), Outcome.FAILURE));
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Email not verified");
        }

        if (user.getLockedUntil() != null
                && user.getLockedUntil().isAfter(OffsetDateTime.now())) {
            auditService.log(AuditEvent.of(
                    "LOGIN_FAILURE", user.getId(), "USER", user.getId(), Outcome.FAILURE));
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Account locked");
        }

        if (!identityProvider.verify(user.getId().toString(),
                new VerificationContext(req.password(), user.getPasswordHash()))) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setLockedUntil(OffsetDateTime.now().plusMinutes(LOCKOUT_MINUTES));
                user.setFailedLoginAttempts(0);
                userRepo.save(user);
                auditService.log(AuditEvent.of(
                        "ACCOUNT_LOCKED", user.getId(), "USER", user.getId(), Outcome.FAILURE));
            } else {
                userRepo.save(user);
                auditService.log(AuditEvent.of(
                        "LOGIN_FAILURE", user.getId(), "USER", user.getId(), Outcome.FAILURE));
            }
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Invalid credentials");
        }

        // Successful login
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepo.save(user);

        String accessToken = jwtService.generateAccessToken(user);
        String plainRefresh = UUID.randomUUID().toString();
        RefreshToken rt = buildRefreshToken(user, plainRefresh, UUID.randomUUID());
        refreshTokenRepo.save(rt);

        auditService.log(AuditEvent.of(
                "LOGIN_SUCCESS", user.getId(), "USER", user.getId(), Outcome.SUCCESS));

        return new LoginResult(accessToken, plainRefresh, toDto(user));
    }

    // ── 2.7 Refresh ─────────────────────────────────────────────────────────

    /** Rotate a refresh token. Returns new access token and new refresh cookie value. */
    public RefreshResult refresh(String plainRefreshToken) {
        String hash = sha256Hex(plainRefreshToken);
        RefreshToken existing = refreshTokenRepo.findByTokenHash(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Invalid refresh token"));

        if (existing.isRevoked()) {
            // Reuse detected — revoke entire family
            revokeFamily(existing.getFamilyId());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Session invalidated");
        }

        if (existing.getExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Refresh token expired");
        }

        // Revoke current, issue new (same family)
        existing.setRevoked(true);
        existing.setRevokedAt(OffsetDateTime.now());
        refreshTokenRepo.save(existing);

        User user = existing.getUser();
        String newPlain = UUID.randomUUID().toString();
        RefreshToken newRt = buildRefreshToken(user, newPlain, existing.getFamilyId());
        refreshTokenRepo.save(newRt);

        String accessToken = jwtService.generateAccessToken(user);
        return new RefreshResult(accessToken, newPlain);
    }

    // ── 2.8 Logout ──────────────────────────────────────────────────────────

    /** Revoke all tokens in the family of the given refresh token. */
    public void logout(String plainRefreshToken) {
        String hash = sha256Hex(plainRefreshToken);
        refreshTokenRepo.findByTokenHash(hash).ifPresent(rt -> {
            revokeFamily(rt.getFamilyId());
        });
    }

    // ── 2.9 Password reset ──────────────────────────────────────────────────

    /** Request a password reset. Always returns without revealing user existence. */
    public void requestPasswordReset(String email) {
        userRepo.findByEmail(email).ifPresent(user -> {
            String plain = UUID.randomUUID().toString();
            user.setPasswordResetToken(sha256Hex(plain));
            user.setPasswordResetExpiresAt(
                    OffsetDateTime.now().plusHours(RESET_TOKEN_TTL_HOURS));
            userRepo.save(user);

            outboxService.queue(
                    user.getEmail(),
                    "Reset your WHRM password",
                    "Open this link to reset your WHRM password: "
                            + appBaseUrl + "/reset-password?token=" + plain);
            auditService.log(AuditEvent.of(
                    "PASSWORD_RESET_REQUESTED", user.getId(), "USER",
                    user.getId(), Outcome.SUCCESS));
        });
    }

    /** Confirm a password reset with token and new password. */
    public void confirmPasswordReset(String plainToken, String newPassword) {
        String hash = sha256Hex(plainToken);
        User user = userRepo.findByPasswordResetToken(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Invalid or expired password reset token"));

        if (user.getPasswordResetExpiresAt() == null
                || user.getPasswordResetExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid or expired password reset token");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setPasswordResetToken(null);
        user.setPasswordResetExpiresAt(null);
        userRepo.save(user);

        // Revoke all refresh token families for this user
        List<RefreshToken> tokens = refreshTokenRepo.findByUserIdAndRevokedFalse(user.getId());
        tokens.forEach(rt -> {
            rt.setRevoked(true);
            rt.setRevokedAt(OffsetDateTime.now());
        });
        refreshTokenRepo.saveAll(tokens);
        auditService.log(AuditEvent.of(
                "PASSWORD_RESET_COMPLETED", user.getId(), "USER",
                user.getId(), Outcome.SUCCESS));
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private void revokeFamily(UUID familyId) {
        List<RefreshToken> family = refreshTokenRepo.findByFamilyId(familyId);
        family.forEach(rt -> {
            if (!rt.isRevoked()) {
                rt.setRevoked(true);
                rt.setRevokedAt(OffsetDateTime.now());
            }
        });
        refreshTokenRepo.saveAll(family);
    }

    private RefreshToken buildRefreshToken(User user, String plainToken, UUID familyId) {
        RefreshToken rt = new RefreshToken();
        rt.setUser(user);
        rt.setTokenHash(sha256Hex(plainToken));
        rt.setFamilyId(familyId);
        rt.setExpiresAt(OffsetDateTime.now().plusDays(REFRESH_TOKEN_TTL_DAYS));
        return rt;
    }

    private UserDto toDto(User user) {
        return new UserDto(user.getId(), user.getEmail(), user.getRole(),
                user.isEmailVerified());
    }

    /** SHA-256 hex of input string using UTF-8 encoding. */
    public static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /** Result container for login: access token, plain refresh token, user DTO. */
    public record LoginResult(String accessToken, String plainRefreshToken, UserDto user) {
    }

    /** Result container for refresh: new access token, new plain refresh token. */
    public record RefreshResult(String accessToken, String plainRefreshToken) {
    }
}
