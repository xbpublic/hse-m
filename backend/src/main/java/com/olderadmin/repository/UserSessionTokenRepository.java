package com.olderadmin.repository;

import com.olderadmin.model.UserSessionToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserSessionTokenRepository extends JpaRepository<UserSessionToken, Long> {
    Optional<UserSessionToken> findByRefreshTokenHashAndRevokedFlag(String refreshTokenHash, Integer revokedFlag);
}
