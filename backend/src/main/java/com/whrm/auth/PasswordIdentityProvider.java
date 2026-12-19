package com.whrm.auth;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Default password-based IdentityProvider using the configured PasswordEncoder. */
@Component
public class PasswordIdentityProvider implements IdentityProvider {

    private final PasswordEncoder passwordEncoder;

    /** Constructor injection. */
    public PasswordIdentityProvider(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public boolean verify(String userId, VerificationContext context) {
        if (context == null || context.credential() == null || context.storedSecret() == null) {
            return false;
        }
        return passwordEncoder.matches(context.credential(), context.storedSecret());
    }

    @Override
    public String getProviderType() {
        return "PASSWORD";
    }
}
