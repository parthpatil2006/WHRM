package com.whrm.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/** Bucket4j in-memory rate limiter for auth endpoints. */
@Component
public class RateLimitFilter implements Filter {

    // ConcurrentHashMap<"IP:endpoint_key", Bucket>
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void doFilter(
            ServletRequest request,
            ServletResponse response,
            FilterChain chain) throws IOException, ServletException {

        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse res = (HttpServletResponse) response;

        String path = req.getRequestURI();
        String method = req.getMethod();

        Integer limit = resolveLimit(method, path);
        if (limit != null) {
            String ip = resolveIp(req);
            String bucketKey = resolveBucketKey(method, path);
            String key = ip + ":" + bucketKey;
            Bucket bucket = buckets.computeIfAbsent(key, k -> buildBucket(limit));
            if (!bucket.tryConsume(1)) {
                res.setStatus(429);
                res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                res.setHeader("Retry-After", "60");
                objectMapper.writeValue(res.getWriter(), Map.of(
                        "status", 429,
                        "title", "Too Many Requests",
                        "detail", "Rate limit exceeded. Try again later."));
                return;
            }
        }

        chain.doFilter(request, response);
    }

    /** Clear all rate-limit buckets (used by integration tests). */
    public void clearBuckets() {
        buckets.clear();
    }

    private Integer resolveLimit(String method, String path) {
        if ("POST".equalsIgnoreCase(method)) {
            if (path.endsWith("/api/v1/auth/login")) {
                return 5;
            }
            if (path.endsWith("/api/v1/auth/register")) {
                return 3;
            }
            if (path.endsWith("/api/v1/auth/password-reset/request")) {
                return 3;
            }
        }
        if ("GET".equalsIgnoreCase(method) && path.startsWith("/api/v1/emergency/")) {
            return 20;
        }
        return null;
    }

    private String resolveBucketKey(String method, String path) {
        if ("GET".equalsIgnoreCase(method) && path.startsWith("/api/v1/emergency/")) {
            return "GET:/api/v1/emergency";
        }
        return method + ":" + path;
    }

    private Bucket buildBucket(int tokensPerMinute) {
        Bandwidth limit = Bandwidth.builder()
                .capacity(tokensPerMinute)
                .refillGreedy(tokensPerMinute, Duration.ofMinutes(1))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }

    private String resolveIp(HttpServletRequest req) {
        String forwarded = req.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
