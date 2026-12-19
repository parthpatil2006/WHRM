package com.whrm.common;

import java.util.List;
import org.springframework.data.domain.Page;

/** Standard page-based response wrapper per design.md §3.2. */
public record PageResponseDto<T>(
        List<T> data,
        int page,
        int pageSize,
        long totalElements,
        int totalPages
) {
    /** Build from a Spring Data Page (converts 0-based page to 1-based). */
    public static <T> PageResponseDto<T> from(Page<T> springPage) {
        return new PageResponseDto<>(
                springPage.getContent(),
                springPage.getNumber() + 1,
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages());
    }
}
