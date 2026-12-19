package com.whrm.auth;

/** Pluggable credential verification strategy (PASSWORD, AADHAAR, OTP, FACE). */
public interface IdentityProvider {

    /** Verify the user's credential against the supplied context. */
    boolean verify(String userId, VerificationContext context);

    /** Return the provider identifier (e.g. "PASSWORD"). */
    String getProviderType();

    /** Context payload passed to an IdentityProvider. */
    record VerificationContext(String credential, String storedSecret) {
    }
}
