package com.whrm.records;

import java.io.InputStream;

/** Abstraction for storing and retrieving health record attachments (local disk or S3). */
public interface StorageService {

    /** Store file bytes under an opaque random reference. */
    StoredFile store(InputStream data, String originalFilename, String mimeType)
            throws StorageException;

    /** Open an input stream for the stored file reference. */
    InputStream retrieve(String fileReference) throws StorageException;

    /** Delete a stored file reference. */
    void delete(String fileReference) throws StorageException;

    /** Metadata returned after persisting a file. */
    record StoredFile(String fileReference, String originalFilename, String mimeType) {
    }

    /** Unchecked exception thrown on storage I/O or security failures. */
    class StorageException extends RuntimeException {
        /** Construct with message. */
        public StorageException(String message) {
            super(message);
        }

        /** Construct with message and cause. */
        public StorageException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
