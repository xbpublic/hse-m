package com.olderadmin.security;

import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AccessTokenBlacklistService {

    private static final String KEY_PREFIX = "auth:access:blacklist:";

    private final JwtTokenProvider jwtTokenProvider;
    private final StringRedisTemplate stringRedisTemplate;

    public void blacklist(String accessToken) {
        if (!StringUtils.hasText(accessToken)) {
            return;
        }
        blacklist(jwtTokenProvider.parseToken(accessToken));
    }

    public void blacklist(Claims claims) {
        if (claims == null || !StringUtils.hasText(claims.getId()) || claims.getExpiration() == null) {
            return;
        }
        Duration ttl = Duration.between(Instant.now(), claims.getExpiration().toInstant());
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        stringRedisTemplate.opsForValue().set(key(claims.getId()), "1", ttl);
    }

    public boolean isBlacklisted(Claims claims) {
        if (claims == null || !StringUtils.hasText(claims.getId())) {
            return false;
        }
        Boolean exists = stringRedisTemplate.hasKey(key(claims.getId()));
        return Boolean.TRUE.equals(exists);
    }

    private String key(String jti) {
        return KEY_PREFIX + jti;
    }
}
