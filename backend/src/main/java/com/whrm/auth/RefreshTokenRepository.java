package com.whrm.auth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

/** Spring Data JPA repository for RefreshToken entities. */
@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /** Find token by its SHA-256 hash. */
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Find all tokens in a family. */
    List<RefreshToken> findByFamilyId(UUID familyId);

    /** Delete all tokens in a family. */
    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.familyId = :familyId")
    void deleteByFamilyId(UUID familyId);

    /** Find all non-revoked tokens for a user. */
    List<RefreshToken> findByUserIdAndRevokedFalse(UUID userId);
}
