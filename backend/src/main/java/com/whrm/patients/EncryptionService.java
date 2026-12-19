package com.whrm.patients;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** AES-256-GCM field-level encryption service for sensitive patient profile columns. */
@Service
public class EncryptionService {

    private static final Logger log = LoggerFactory.getLogger(EncryptionService.class);
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final String DEV_HEX_KEY =
            "0000000000000000000000000000000000000000000000000000000000000000";

    private static volatile EncryptionService instance;

    private final SecretKey secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    /** Constructor reading 32-byte hex key from config or env. */
    public EncryptionService(
            @Value("${whrm.field-encryption-key:}") String configuredHexKey) {
        String hexKey = (configuredHexKey != null && !configuredHexKey.isBlank())
                ? configuredHexKey.trim()
                : System.getenv("FIELD_ENCRYPTION_KEY");
        if (hexKey == null || hexKey.isBlank()) {
            log.warn("FIELD_ENCRYPTION_KEY not set — using insecure dev key. Set in production.");
            hexKey = DEV_HEX_KEY;
        }
        byte[] keyBytes = HexFormat.of().parseHex(hexKey);
        if (keyBytes.length != 32) {
            throw new IllegalArgumentException(
                    "FIELD_ENCRYPTION_KEY must be 64 hex chars (32 bytes)");
        }
        this.secretKey = new SecretKeySpec(keyBytes, "AES");
        EncryptionService.instance = this;
    }

    /** Return the Spring-managed EncryptionService instance for JPA AttributeConverters. */
    public static EncryptionService getInstance() {
        if (instance == null) {
            throw new IllegalStateException("EncryptionService not initialized");
        }
        return instance;
    }

    /** Encrypt plaintext to Base64(12-byte IV + ciphertext + GCM tag). */
    public String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            ByteBuffer buffer = ByteBuffer.allocate(iv.length + ciphertext.length);
            buffer.put(iv);
            buffer.put(ciphertext);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Field encryption failed", ex);
        }
    }

    /** Decrypt Base64(12-byte IV + ciphertext + GCM tag) back to plaintext. */
    public String decrypt(String encryptedBase64) {
        if (encryptedBase64 == null) {
            return null;
        }
        try {
            byte[] combined = Base64.getDecoder().decode(encryptedBase64);
            ByteBuffer buffer = ByteBuffer.wrap(combined);
            byte[] iv = new byte[IV_LENGTH_BYTES];
            buffer.get(iv);
            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] plaintext = cipher.doFinal(ciphertext);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Field decryption failed", ex);
        }
    }
}
