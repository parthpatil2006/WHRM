package com.whrm.emergency;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.whrm.auth.AuthService;
import com.whrm.patients.PatientProfile;
import com.whrm.patients.PatientProfileRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Manages opaque emergency tokens (SHA-256 hashed in DB) and ZXing QR card generation. */
@Service
@Transactional
public class EmergencyTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final int QR_SIZE_PX = 320;

    private final EmergencyTokenRepository tokenRepository;
    private final PatientProfileRepository patientRepository;
    private final String appBaseUrl;
    private final SecureRandom secureRandom = new SecureRandom();

    // Ephemeral in-memory cache of last issued plaintext token per patient (never persisted to DB)
    private final Map<UUID, String> sessionTokenCache = new ConcurrentHashMap<>();

    /** Constructor injection. */
    public EmergencyTokenService(
            EmergencyTokenRepository tokenRepository,
            PatientProfileRepository patientRepository,
            @Value("${whrm.app-base-url:http://localhost:3000}") String appBaseUrl) {
        this.tokenRepository = tokenRepository;
        this.patientRepository = patientRepository;
        this.appBaseUrl = appBaseUrl.endsWith("/")
                ? appBaseUrl.substring(0, appBaseUrl.length() - 1)
                : appBaseUrl;
    }

    /** Generate a 32-byte URL-safe token, persist SHA-256 hash, return plaintext once. */
    public String generateToken(UUID patientId) {
        PatientProfile patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Patient profile not found"));

        byte[] raw = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(raw);
        String plaintext = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        String hash = AuthService.sha256Hex(plaintext);

        EmergencyToken entity = new EmergencyToken();
        entity.setPatient(patient);
        entity.setTokenHash(hash);
        entity.setRevoked(false);
        tokenRepository.save(entity);

        sessionTokenCache.put(patientId, plaintext);
        return plaintext;
    }

    /** Revoke all active tokens for a patient and generate a new one. */
    public String regenerateToken(UUID patientId) {
        List<EmergencyToken> active = tokenRepository.findByPatientIdAndRevokedFalse(patientId);
        OffsetDateTime now = OffsetDateTime.now();
        active.forEach(t -> {
            t.setRevoked(true);
            t.setRevokedAt(now);
        });
        tokenRepository.saveAll(active);
        return generateToken(patientId);
    }

    /** Check whether the patient has an active emergency token. */
    @Transactional(readOnly = true)
    public boolean hasActiveToken(UUID patientId) {
        return !tokenRepository.findByPatientIdAndRevokedFalse(patientId).isEmpty();
    }

    /** Resolve active token entity by plaintext token, or empty if invalid/revoked. */
    @Transactional(readOnly = true)
    public Optional<EmergencyToken> validatePlaintextToken(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            return Optional.empty();
        }
        return tokenRepository.findActiveByTokenHash(AuthService.sha256Hex(plaintext));
    }

    /** Generate a QR card PNG encoding {APP_BASE_URL}/emergency/{token}. */
    @Transactional(readOnly = true)
    public byte[] generateQrCardPng(UUID patientId, String providedToken) {
        List<EmergencyToken> active = tokenRepository.findByPatientIdAndRevokedFalse(patientId);
        if (active.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "No active emergency token found");
        }

        String tokenToEncode = null;
        if (providedToken != null && !providedToken.isBlank()) {
            String providedHash = AuthService.sha256Hex(providedToken);
            boolean matches = active.stream()
                    .anyMatch(t -> t.getTokenHash().equals(providedHash));
            if (!matches) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Provided token does not match active emergency token");
            }
            tokenToEncode = providedToken;
            sessionTokenCache.put(patientId, providedToken);
        } else {
            String cached = sessionTokenCache.get(patientId);
            if (cached != null) {
                String cachedHash = AuthService.sha256Hex(cached);
                if (active.stream().anyMatch(t -> t.getTokenHash().equals(cachedHash))) {
                    tokenToEncode = cached;
                }
            }
        }

        if (tokenToEncode == null) {
            throw new ResponseStatusException(
                    HttpStatus.PRECONDITION_REQUIRED,
                    "Emergency token is hashed at rest; regenerate token to render a fresh QR card");
        }

        String url = appBaseUrl + "/emergency/" + tokenToEncode;
        return renderQrPng(url);
    }

    private byte[] renderQrPng(String content) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (WriterException | IOException ex) {
            throw new IllegalStateException("Failed to generate QR code PNG", ex);
        }
    }
}
