package com.whrm.admin;

import com.whrm.admin.AdminDtos.AdminSummaryDto;
import com.whrm.admin.AdminDtos.AdminUserDto;
import com.whrm.audit.AuditLog.Outcome;
import com.whrm.audit.AuditService;
import com.whrm.audit.AuditService.AuditEvent;
import com.whrm.auth.RefreshToken;
import com.whrm.auth.RefreshTokenRepository;
import com.whrm.common.CursorResponseDto;
import com.whrm.common.CursorResponseDto.CursorPoint;
import com.whrm.common.PageResponseDto;
import com.whrm.doctors.DoctorProfile;
import com.whrm.doctors.DoctorProfileDto;
import com.whrm.doctors.DoctorProfileRepository;
import com.whrm.emergency.EmergencyAccessEvent;
import com.whrm.emergency.EmergencyAccessEventRepository;
import com.whrm.emergency.EmergencyDtos.EmergencyEventDto;
import com.whrm.notifications.OutboxService;
import com.whrm.patients.PatientProfileRepository;
import com.whrm.users.User;
import com.whrm.users.UserRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for admin verification queue, user management, and emergency event review. */
@Service
@Transactional
public class AdminService {

    private static final int MAX_CURSOR_LIMIT = 100;

    private final DoctorProfileRepository doctorRepo;
    private final UserRepository userRepo;
    private final PatientProfileRepository patientRepo;
    private final EmergencyAccessEventRepository emergencyEventRepo;
    private final RefreshTokenRepository refreshTokenRepo;
    private final OutboxService outboxService;
    private final AuditService auditService;

    /** Constructor injection. */
    public AdminService(
            DoctorProfileRepository doctorRepo,
            UserRepository userRepo,
            PatientProfileRepository patientRepo,
            EmergencyAccessEventRepository emergencyEventRepo,
            RefreshTokenRepository refreshTokenRepo,
            OutboxService outboxService,
            AuditService auditService) {
        this.doctorRepo = doctorRepo;
        this.userRepo = userRepo;
        this.patientRepo = patientRepo;
        this.emergencyEventRepo = emergencyEventRepo;
        this.refreshTokenRepo = refreshTokenRepo;
        this.outboxService = outboxService;
        this.auditService = auditService;
    }

    /** List unverified, non-rejected doctors awaiting admin review. */
    @Transactional(readOnly = true)
    public PageResponseDto<DoctorProfileDto> listUnverifiedDoctors(int page, int size) {
        var pageable = PageRequest.of(
                Math.max(0, page - 1),
                Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.ASC, "createdAt"));
        return PageResponseDto.from(doctorRepo.findUnverified(pageable).map(DoctorProfileDto::from));
    }

    /** Approve a doctor profile so they can look up patients and request consent. */
    public DoctorProfileDto approveDoctor(UUID adminUserId, UUID doctorProfileId) {
        DoctorProfile profile = doctorRepo.findById(doctorProfileId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Doctor profile not found"));
        User admin = userRepo.findById(adminUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Admin user not found"));

        profile.setVerified(true);
        profile.setRejected(false);
        profile.setVerifiedAt(OffsetDateTime.now());
        profile.setVerifiedBy(admin);
        doctorRepo.save(profile);

        outboxService.queue(
                profile.getUser().getEmail(),
                "Your WHRM Doctor Account is Verified",
                "Dr. " + profile.getFullName() + ", your medical registration ("
                        + profile.getRegistrationNumber()
                        + ") has been verified. You may now look up patients and request consent.");

        auditService.log(AuditEvent.of(
                "ADMIN_DOCTOR_APPROVED", adminUserId, "DOCTOR_PROFILE",
                profile.getId(), Outcome.SUCCESS));

        return DoctorProfileDto.from(profile);
    }

    /** Reject a doctor verification request. */
    public DoctorProfileDto rejectDoctor(UUID adminUserId, UUID doctorProfileId) {
        DoctorProfile profile = doctorRepo.findById(doctorProfileId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Doctor profile not found"));
        profile.setVerified(false);
        profile.setRejected(true);
        profile.setRejectedAt(OffsetDateTime.now());
        doctorRepo.save(profile);

        outboxService.queue(
                profile.getUser().getEmail(),
                "WHRM Doctor Verification Update",
                "Dr. " + profile.getFullName()
                        + ", your verification request was declined by an administrator.");

        auditService.log(AuditEvent.of(
                "ADMIN_DOCTOR_REJECTED", adminUserId, "DOCTOR_PROFILE",
                profile.getId(), Outcome.SUCCESS));

        return DoctorProfileDto.from(profile);
    }

    /** List all active users (paginated). */
    @Transactional(readOnly = true)
    public PageResponseDto<AdminUserDto> listUsers(int page, int size) {
        var pageable = PageRequest.of(
                Math.max(0, page - 1),
                Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponseDto.from(userRepo.findAll(pageable).map(AdminUserDto::from));
    }

    /** Soft-delete a user account and revoke all active refresh tokens. */
    public void softDeleteUser(UUID adminUserId, UUID targetUserId) {
        if (adminUserId.equals(targetUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Cannot delete your own admin account");
        }
        User target = userRepo.findById(targetUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "User not found"));
        OffsetDateTime now = OffsetDateTime.now();
        target.setDeletedAt(now);
        userRepo.save(target);

        List<RefreshToken> activeTokens = refreshTokenRepo.findByUserIdAndRevokedFalse(targetUserId);
        activeTokens.forEach(rt -> {
            rt.setRevoked(true);
            rt.setRevokedAt(now);
        });
        refreshTokenRepo.saveAll(activeTokens);

        auditService.log(AuditEvent.of(
                "ADMIN_USER_DELETED", adminUserId, "USER",
                targetUserId, Outcome.SUCCESS));
    }

    /** Cursor-paged emergency access events for admin review. */
    @Transactional(readOnly = true)
    public CursorResponseDto<EmergencyEventDto> listEmergencyEvents(
            Boolean reviewed, String cursor, int limit) {
        int safeLimit = Math.min(MAX_CURSOR_LIMIT, Math.max(1, limit));
        CursorPoint point = null;
        if (cursor != null && !cursor.isBlank()) {
            try {
                point = CursorResponseDto.decodeCursor(cursor);
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
            }
        }
        List<EmergencyAccessEvent> rows = emergencyEventRepo.findAdminEvents(
                reviewed,
                point != null ? point.createdAt() : null,
                point != null ? point.id() : null,
                PageRequest.of(0, safeLimit + 1));
        boolean hasMore = rows.size() > safeLimit;
        List<EmergencyAccessEvent> slice = hasMore ? rows.subList(0, safeLimit) : rows;
        String nextCursor = hasMore && !slice.isEmpty()
                ? CursorResponseDto.encodeCursor(
                        slice.get(slice.size() - 1).getCreatedAt(),
                        slice.get(slice.size() - 1).getId())
                : null;
        return new CursorResponseDto<>(
                slice.stream().map(EmergencyEventDto::from).toList(),
                nextCursor,
                hasMore);
    }

    /** Mark an emergency access event as reviewed by an admin. */
    public EmergencyEventDto markEmergencyEventReviewed(UUID adminUserId, UUID eventId) {
        EmergencyAccessEvent event = emergencyEventRepo.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Emergency event not found"));
        User admin = userRepo.findById(adminUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Admin user not found"));
        event.setReviewed(true);
        event.setReviewedBy(admin);
        event.setReviewedAt(OffsetDateTime.now());
        emergencyEventRepo.save(event);

        auditService.log(AuditEvent.of(
                "EMERGENCY_EVENT_REVIEWED", adminUserId, "EMERGENCY_ACCESS_EVENT",
                event.getId(), Outcome.SUCCESS));

        return EmergencyEventDto.from(event);
    }

    /** Aggregate platform counts for the Admin Dashboard summary cards. */
    @Transactional(readOnly = true)
    public AdminSummaryDto getSummary() {
        OffsetDateTime startOfDay = LocalDate.now(ZoneOffset.UTC)
                .atStartOfDay().atOffset(ZoneOffset.UTC);
        return new AdminSummaryDto(
                userRepo.count(),
                patientRepo.count(),
                doctorRepo.countByVerifiedTrue(),
                emergencyEventRepo.countByCreatedAtAfter(startOfDay));
    }
}
