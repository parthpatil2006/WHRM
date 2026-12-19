package com.whrm.doctors;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Guard ensuring a DOCTOR account has been verified by an ADMIN before accessing patient APIs. */
@Component
public class DoctorVerificationGuard {

    private final DoctorProfileRepository doctorProfileRepository;

    /** Constructor injection. */
    public DoctorVerificationGuard(DoctorProfileRepository doctorProfileRepository) {
        this.doctorProfileRepository = doctorProfileRepository;
    }

    /** Throw 403 if the doctor is missing a profile or not yet verified. */
    public DoctorProfile requireVerifiedDoctor(UUID doctorUserId) {
        DoctorProfile profile = doctorProfileRepository.findByUserId(doctorUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Doctor profile not verified"));
        if (!profile.isVerified() || profile.isRejected()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Doctor account is awaiting admin verification");
        }
        return profile;
    }
}
