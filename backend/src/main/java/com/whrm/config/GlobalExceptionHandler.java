package com.whrm.config;

import com.whrm.consent.ConsentViolationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

/** Maps all exceptions to RFC 7807 problem-details responses. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String BASE_URI = "https://whrm.example.com/errors/";

    /** Handle Bean Validation failures — 422. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest req) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        return problem(422, "Validation Failed", detail, req.getRequestURI());
    }

    /** Handle constraint violations — 422. */
    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraint(
            jakarta.validation.ConstraintViolationException ex, HttpServletRequest req) {
        String detail = ex.getConstraintViolations().stream()
                .map(cv -> cv.getPropertyPath() + ": " + cv.getMessage())
                .collect(Collectors.joining("; "));
        return problem(422, "Validation Failed", detail, req.getRequestURI());
    }

    /** Handle ResponseStatusException — use its status and reason. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatus(
            ResponseStatusException ex, HttpServletRequest req) {
        int status = ex.getStatusCode().value();
        return problem(status, HttpStatus.valueOf(status).getReasonPhrase(),
                ex.getReason(), req.getRequestURI());
    }

    /** Handle consent violations — 403. */
    @ExceptionHandler(ConsentViolationException.class)
    public ResponseEntity<ProblemDetail> handleConsentViolation(
            ConsentViolationException ex, HttpServletRequest req) {
        return problem(403, "Forbidden", ex.getMessage(), req.getRequestURI());
    }

    /** Handle multipart size limit exceeded — 413. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> handleMaxUploadSize(HttpServletRequest req) {
        return problem(413, "Payload Too Large",
                "Uploaded file exceeds 10 MB limit", req.getRequestURI());
    }

    /** Handle Spring Security access denied — 403. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(HttpServletRequest req) {
        return problem(403, "Forbidden", "Access denied", req.getRequestURI());
    }

    /** Handle Spring Security authentication failures — 401. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(HttpServletRequest req) {
        return problem(401, "Unauthorized", "Authentication required", req.getRequestURI());
    }

    /** Handle unique constraint violations — 409. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(HttpServletRequest req) {
        return problem(409, "Conflict", "Resource already exists", req.getRequestURI());
    }

    /** Catch-all — 500, no internal detail leaked. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleAll(Exception ex, HttpServletRequest req) {
        log.error("Unhandled exception on {} {}", req.getMethod(), req.getRequestURI(), ex);
        return problem(500, "Internal Server Error",
                "An unexpected error occurred", req.getRequestURI());
    }

    private ResponseEntity<ProblemDetail> problem(
            int status, String title, String detail, String instance) {
        ProblemDetail body = new ProblemDetail(
                BASE_URI + title.toLowerCase().replace(" ", "-"),
                title, status, detail, instance);
        return ResponseEntity.status(status)
                .contentType(MediaType.parseMediaType("application/problem+json"))
                .body(body);
    }

    /** RFC 7807 problem detail record. */
    public record ProblemDetail(
            String type,
            String title,
            int status,
            String detail,
            String instance
    ) {
    }
}
