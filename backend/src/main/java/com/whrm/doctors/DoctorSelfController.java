package com.whrm.doctors;

import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Endpoint for an authenticated doctor to read their verification status and profile. */
@RestController
@RequestMapping("/api/v1/doctors")
@Tag(name = "Doctors", description = "Authenticated doctor profile and verification status")
public class DoctorSelfController {

    private final DoctorProfileRepository doctorProfileRepository;

    /** Constructor injection. */
    public DoctorSelfController(DoctorProfileRepository doctorProfileRepository) {
        this.doctorProfileRepository = doctorProfileRepository;
    }

    /** Return the authenticated doctor's profile including verification status. */
    @GetMapping("/me/profile")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<DoctorProfileDto> getMyDoctorProfile(
            @AuthenticationPrincipal User user) {
        DoctorProfile profile = doctorProfileRepository.findByUserIdWithUser(user.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Doctor profile not found"));
        return ResponseEntity.ok(DoctorProfileDto.from(profile));
    }
}
