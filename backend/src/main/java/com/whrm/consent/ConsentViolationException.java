package com.whrm.consent;

/** Thrown when a doctor attempts to access patient data without valid active consent. */
public class ConsentViolationException extends RuntimeException {

    /** Construct with reason. */
    public ConsentViolationException(String message) {
        super(message);
    }
}
