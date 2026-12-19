package com.whrm.common;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Standard cursor-based response wrapper per design.md §3.2. */
public record CursorResponseDto<T>(
        List<T> data,
        String nextCursor,
        boolean hasMore
) {
    /** Encode a timestamp + UUID pair into an opaque cursor string. */
    public static String encodeCursor(OffsetDateTime createdAt, UUID id) {
        return createdAt.toString() + "_" + id.toString();
    }

    /** Parsed cursor tuple. */
    public record CursorPoint(OffsetDateTime createdAt, UUID id) {
    }

    /** Decode a cursor string, or return null if absent/blank. */
    public static CursorPoint decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        int idx = cursor.lastIndexOf('_');
        if (idx <= 0 || idx == cursor.length() - 1) {
            throw new IllegalArgumentException("Invalid cursor format");
        }
        return new CursorPoint(
                OffsetDateTime.parse(cursor.substring(0, idx)),
                UUID.fromString(cursor.substring(idx + 1)));
    }
}
