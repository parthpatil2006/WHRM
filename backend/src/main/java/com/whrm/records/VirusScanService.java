package com.whrm.records;

import java.io.InputStream;

/** Hook interface for scanning uploaded files for malware before persisting. */
public interface VirusScanService {

    /** Scan the uploaded file stream. */
    ScanResult scan(InputStream data) throws ScanException;

    /** Result of a virus scan. */
    enum ScanResult {
        CLEAN, INFECTED
    }

    /** Exception thrown when virus scanning fails unexpectedly. */
    class ScanException extends RuntimeException {
        /** Construct with message. */
        public ScanException(String message) {
            super(message);
        }
    }
}
