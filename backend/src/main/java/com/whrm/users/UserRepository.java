package com.whrm.users;

import com.whrm.users.User.Role;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Spring Data JPA repository for User entities. */
@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    /** Find user by email address. */
    Optional<User> findByEmail(String email);

    /** Find user by hashed email verification token. */
    Optional<User> findByEmailVerificationToken(String token);

    /** Find user by hashed password reset token. */
    Optional<User> findByPasswordResetToken(String token);

    /** Find all users having the given role. */
    List<User> findByRole(Role role);

    /** Count users by role. */
    long countByRole(Role role);
}
