package com.whrm.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

/** Rejects non-multipart requests exceeding 10 MB with HTTP 413 Payload Too Large. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestSizeLimitFilter extends OncePerRequestFilter {

    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        String contentType = request.getContentType();
        boolean isMultipart = contentType != null
                && contentType.toLowerCase().startsWith("multipart/");
        if (!isMultipart && request.getContentLengthLong() > MAX_BYTES) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), Map.of(
                    "type", "https://whrm.example.com/errors/payload-too-large",
                    "title", "Payload Too Large",
                    "status", 413,
                    "detail", "Request body exceeds 10 MB limit",
                    "instance", request.getRequestURI()));
            return;
        }
        if (!isMultipart) {
            ContentCachingRequestWrapper wrapped = new ContentCachingRequestWrapper(
                    request, (int) MAX_BYTES);
            filterChain.doFilter(wrapped, response);
        } else {
            filterChain.doFilter(request, response);
        }
    }
}
