package com.olderadmin.service;

import com.olderadmin.config.AuthChannelProperties;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.UserSessionToken;
import com.olderadmin.repository.UserSessionTokenRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TokenSessionService {

    private final UserSessionTokenRepository userSessionTokenRepository;
    private final AuthChannelProperties authChannelProperties;

    public SessionTokenPair issue(Long userId, String loginMethod, String deviceId, String ip, String userAgent) {
        String refreshToken = UUID.randomUUID() + "." + UUID.randomUUID();
        UserSessionToken sessionToken = new UserSessionToken();
        sessionToken.setUserId(userId);
        sessionToken.setRefreshTokenHash(hash(refreshToken));
        sessionToken.setDeviceId(deviceId);
        sessionToken.setLoginMethod(loginMethod);
        sessionToken.setExpireAt(LocalDateTime.now().plusDays(authChannelProperties.getSession().getRefreshTokenExpireDays()));
        sessionToken.setLastAccessIp(ip);
        sessionToken.setUserAgent(userAgent);
        userSessionTokenRepository.save(sessionToken);
        return new SessionTokenPair(refreshToken, authChannelProperties.getSession().getRefreshTokenExpireDays() * 24 * 3600);
    }

    public RefreshSessionResult refresh(String refreshToken, String deviceId, String ip, String userAgent) {
        UserSessionToken current = loadActive(refreshToken);
        if (current.getExpireAt().isBefore(LocalDateTime.now())) {
            current.setRevokedFlag(1);
            current.setRevokedAt(LocalDateTime.now());
            userSessionTokenRepository.save(current);
            throw new BizException("登录态已过期，请重新登录");
        }
        current.setRevokedFlag(1);
        current.setRevokedAt(LocalDateTime.now());
        current.setLastRefreshAt(LocalDateTime.now());
        userSessionTokenRepository.save(current);
        SessionTokenPair pair = issue(current.getUserId(), current.getLoginMethod(), deviceId == null || deviceId.isBlank() ? current.getDeviceId() : deviceId, ip, userAgent == null || userAgent.isBlank() ? current.getUserAgent() : userAgent);
        RefreshSessionResult result = new RefreshSessionResult();
        result.setUserId(current.getUserId());
        result.setLoginMethod(current.getLoginMethod());
        result.setRefreshToken(pair.getRefreshToken());
        result.setRefreshExpiresIn(pair.getRefreshExpiresIn());
        return result;
    }

    public void revoke(String refreshToken) {
        UserSessionToken current = loadActive(refreshToken);
        current.setRevokedFlag(1);
        current.setRevokedAt(LocalDateTime.now());
        userSessionTokenRepository.save(current);
    }

    private UserSessionToken loadActive(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BizException("refreshToken 不能为空");
        }
        return userSessionTokenRepository.findByRefreshTokenHashAndRevokedFlag(hash(refreshToken), 0)
                .orElseThrow(() -> new BizException("登录态无效，请重新登录"));
    }

    private String hash(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] result = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(result);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    @Data
    public static class SessionTokenPair {
        private final String refreshToken;
        private final long refreshExpiresIn;
    }

    @Data
    public static class RefreshSessionResult {
        private Long userId;
        private String loginMethod;
        private String refreshToken;
        private long refreshExpiresIn;
    }
}
