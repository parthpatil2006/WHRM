package com.whrm.emergency;

import com.whrm.emergency.EmergencyDtos.BreakGlassRequestDto;
import com.whrm.emergency.EmergencyDtos.BreakGlassResponseDto;
import com.whrm.emergency.EmergencyDtos.EmergencyEventDto;
import com.whrm.emergency.EmergencyDtos.EmergencyViewDto;
import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for public QR emergency access, break-glass, and patient event history. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Emergency", description = "Public QR emergency view, doctor break-glass access, and event history")
public class EmergencyController {

    private final EmergencyService service;

    /** Constructor injection. */
    public EmergencyController(EmergencyService service) {
        this.service = service;
    }

    /** Public endpoint (no auth) returning critical-only emergency patient info. */
    @GetMapping("/emergency/{token}")
    public ResponseEntity<EmergencyViewDto> getPublicEmergencyView(
            @PathVariable String token,
            HttpServletRequest request) {
        return ResponseEntity.ok(service.accessByToken(token, resolveIp(request)));
    }

    /** Verified doctor emergency break-glass access (grants 2h FULL consent). */
    @PostMapping("/emergency/break-glass")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<BreakGlassResponseDto> breakGlass(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody BreakGlassRequestDto req,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.breakGlass(user.getId(), req, resolveIp(request)));
    }

    /** Patient views their last 10 emergency access events. */
    @GetMapping("/patients/me/emergency-events")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<List<EmergencyEventDto>> getMyEmergencyEvents(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.getMyRecentEvents(user.getId()));
    }

    private String resolveIp(HttpServletRequest req) {
        String forwarded = req.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
