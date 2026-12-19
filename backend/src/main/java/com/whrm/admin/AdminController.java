package com.whrm.admin;

import com.whrm.admin.AdminDtos.AdminSummaryDto;
import com.whrm.admin.AdminDtos.AdminUserDto;
import com.whrm.common.CursorResponseDto;
import com.whrm.common.PageResponseDto;
import com.whrm.doctors.DoctorProfileDto;
import com.whrm.emergency.EmergencyDtos.EmergencyEventDto;
import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for ADMIN operations: doctor verification, users, emergency events, summary. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Doctor verification queue, user management, emergency review, summary")
public class AdminController {

    private final AdminService service;

    /** Constructor injection. */
    public AdminController(AdminService service) {
        this.service = service;
    }

    /** List unverified doctors awaiting approval. */
    @GetMapping("/doctors/unverified")
    public ResponseEntity<PageResponseDto<DoctorProfileDto>> listUnverifiedDoctors(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listUnverifiedDoctors(page, size));
    }

    /** Approve a doctor account. */
    @PostMapping("/doctors/{id}/approve")
    public ResponseEntity<DoctorProfileDto> approveDoctor(
            @AuthenticationPrincipal User admin,
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.approveDoctor(admin.getId(), id));
    }

    /** Reject a doctor verification request. */
    @PostMapping("/doctors/{id}/reject")
    public ResponseEntity<DoctorProfileDto> rejectDoctor(
            @AuthenticationPrincipal User admin,
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.rejectDoctor(admin.getId(), id));
    }

    /** List active user accounts (paginated). */
    @GetMapping("/users")
    public ResponseEntity<PageResponseDto<AdminUserDto>> listUsers(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listUsers(page, size));
    }

    /** Soft-delete a user account. */
    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(
            @AuthenticationPrincipal User admin,
            @PathVariable UUID id) {
        service.softDeleteUser(admin.getId(), id);
        return ResponseEntity.noContent().build();
    }

    /** Cursor-paged emergency access events. */
    @GetMapping("/emergency-events")
    public ResponseEntity<CursorResponseDto<EmergencyEventDto>> listEmergencyEvents(
            @RequestParam(required = false) Boolean reviewed,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(service.listEmergencyEvents(reviewed, cursor, limit));
    }

    /** Mark an emergency access event as reviewed. */
    @PostMapping("/emergency-events/{id}/review")
    public ResponseEntity<EmergencyEventDto> reviewEmergencyEvent(
            @AuthenticationPrincipal User admin,
            @PathVariable UUID id) {
        return ResponseEntity.ok(service.markEmergencyEventReviewed(admin.getId(), id));
    }

    /** Platform summary counts for Admin Dashboard cards. */
    @GetMapping("/summary")
    public ResponseEntity<AdminSummaryDto> getSummary() {
        return ResponseEntity.ok(service.getSummary());
    }
}
