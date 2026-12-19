package com.whrm.patients;

import com.whrm.users.User;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/** JPA entity mapping the patient_profiles table with AES-256-GCM field encryption. */
@Entity
@Table(name = "patient_profiles")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
public class PatientProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "whrm_id", nullable = false, unique = true, updatable = false)
    private String whrmId;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Column(name = "gender")
    private String gender;

    @Column(name = "blood_group")
    private String bloodGroup;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "address", columnDefinition = "TEXT")
    private String address;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "emergency_contact_name", columnDefinition = "TEXT")
    private String emergencyContactName;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "emergency_contact_phone", columnDefinition = "TEXT")
    private String emergencyContactPhone;

    @Column(name = "emergency_contact_email", columnDefinition = "TEXT")
    private String emergencyContactEmail;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "insurer_name", columnDefinition = "TEXT")
    private String insurerName;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "insurer_policy_number", columnDefinition = "TEXT")
    private String insurerPolicyNumber;

    @Column(name = "insurer_email", columnDefinition = "TEXT")
    private String insurerEmail;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    /** Update timestamp before each update. */
    @PreUpdate
    public void preUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }
}
