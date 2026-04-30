package com.olderadmin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.exception.BizException;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class LoginCaptchaService {

    private static final String SCENE_PASSWORD_LOGIN = "PASSWORD_LOGIN";
    private static final Duration CAPTCHA_EXPIRE = Duration.ofSeconds(180);
    private static final Duration CHALLENGE_TTL = Duration.ofSeconds(300);
    private static final Duration RATE_LIMIT_WINDOW = Duration.ofMinutes(1);
    private static final int MAX_ATTEMPTS = 5;
    private static final int IP_RATE_LIMIT = 10;
    private static final int IDENTITY_RATE_LIMIT = 5;
    private static final int DEVICE_RATE_LIMIT = 5;
    private static final char[] CAPTCHA_CHARS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ".toCharArray();

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    public CaptchaChallenge issuePasswordLoginCaptcha(String identity, String deviceId, String ip) {
        String normalizedIdentity = normalizeIdentity(identity);
        String normalizedDeviceId = normalizeDeviceId(deviceId);
        String identityDigest = digest(normalizedIdentity);
        applyRateLimit(rateKey("ip", normalizeIp(ip)), IP_RATE_LIMIT);
        applyRateLimit(rateKey("identity", identityDigest), IDENTITY_RATE_LIMIT);
        applyRateLimit(rateKey("device", normalizedDeviceId), DEVICE_RATE_LIMIT);

        String captchaId = "cpt_" + UUID.randomUUID().toString().replace("-", "");
        String answer = generateAnswer();
        String svg = buildSvg(answer);
        LocalDateTime now = LocalDateTime.now();

        CaptchaChallengePayload payload = new CaptchaChallengePayload();
        payload.setScene(SCENE_PASSWORD_LOGIN);
        payload.setIdentityDigest(identityDigest);
        payload.setDeviceId(normalizedDeviceId);
        payload.setIp(normalizeIp(ip));
        payload.setAnswerDigest(digest(answer + ":" + captchaId));
        payload.setIssuedAt(now);
        payload.setExpireAt(now.plusSeconds(CAPTCHA_EXPIRE.toSeconds()));
        payload.setAttemptCount(0);
        payload.setMaxAttempts(MAX_ATTEMPTS);

        String activeKey = activeKey(identityDigest, normalizedDeviceId);
        String previousCaptchaId = stringRedisTemplate.opsForValue().get(activeKey);
        if (StringUtils.hasText(previousCaptchaId) && !previousCaptchaId.equals(captchaId)) {
            stringRedisTemplate.delete(challengeKey(previousCaptchaId));
            markStatus(previousCaptchaId, "REFRESHED");
        }

        savePayload(challengeKey(captchaId), payload, CHALLENGE_TTL);
        stringRedisTemplate.opsForValue().set(activeKey, captchaId, CAPTCHA_EXPIRE);

        return new CaptchaChallenge(
                captchaId,
                Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8)),
                "image/svg+xml",
                (int) CAPTCHA_EXPIRE.toSeconds(),
                true
        );
    }

    public void verifyPasswordLoginCaptcha(String identity,
                                           String deviceId,
                                           String ip,
                                           String captchaId,
                                           String captchaCode) {
        if (!StringUtils.hasText(captchaId) || !StringUtils.hasText(captchaCode)) {
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_REQUIRED, "请输入验证码后再登录");
        }

        String expectedIdentityDigest = digest(normalizeIdentity(identity));
        String challengeKey = challengeKey(captchaId);
        CaptchaChallengePayload payload = loadPayload(challengeKey);
        if (payload == null) {
            throwMissingCaptcha(captchaId);
        }
        if (payload.getExpireAt() == null || payload.getExpireAt().isBefore(LocalDateTime.now())) {
            invalidate(captchaId, payload, "EXPIRED");
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_EXPIRED, "图形验证码已过期，请刷新后重试");
        }
        if (!SCENE_PASSWORD_LOGIN.equals(payload.getScene())) {
            invalidate(captchaId, payload, "INVALID_SCENE");
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_NOT_FOUND, "图形验证码不存在或已失效");
        }
        if (!expectedIdentityDigest.equals(payload.getIdentityDigest())) {
            invalidate(captchaId, payload, "IDENTITY_MISMATCH");
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_USED, "图形验证码已失效，请刷新后重试");
        }
        if (!normalizeDeviceId(deviceId).equals(payload.getDeviceId())) {
            invalidate(captchaId, payload, "DEVICE_MISMATCH");
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_USED, "图形验证码已失效，请刷新后重试");
        }
        String normalizedIp = normalizeIp(ip);
        if (StringUtils.hasText(payload.getIp()) && !payload.getIp().equals(normalizedIp)) {
            invalidate(captchaId, payload, "IP_MISMATCH");
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_USED, "图形验证码已失效，请刷新后重试");
        }

        int nextAttempt = payload.getAttemptCount() == null ? 1 : payload.getAttemptCount() + 1;
        payload.setAttemptCount(nextAttempt);
        if (!digest(normalizeCaptchaCode(captchaCode) + ":" + captchaId).equals(payload.getAnswerDigest())) {
            if (nextAttempt >= payload.getMaxAttempts()) {
                invalidate(captchaId, payload, "MAX_ATTEMPTS");
            } else {
                savePayload(challengeKey, payload, remainingTtl(payload));
            }
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_INVALID, "图形验证码错误");
        }

        invalidate(captchaId, payload, "USED");
    }

    private void throwMissingCaptcha(String captchaId) {
        String status = stringRedisTemplate.opsForValue().get(statusKey(captchaId));
        if ("USED".equals(status) || "REFRESHED".equals(status)
                || "IDENTITY_MISMATCH".equals(status) || "DEVICE_MISMATCH".equals(status)
                || "IP_MISMATCH".equals(status) || "MAX_ATTEMPTS".equals(status)) {
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_USED, "图形验证码已失效，请刷新后重试");
        }
        if ("EXPIRED".equals(status)) {
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_EXPIRED, "图形验证码已过期，请刷新后重试");
        }
        throw new BizException(ErrorCodes.AUTH_CAPTCHA_NOT_FOUND, "图形验证码不存在或已失效");
    }

    private void invalidate(String captchaId, CaptchaChallengePayload payload, String status) {
        stringRedisTemplate.delete(challengeKey(captchaId));
        if (payload != null && StringUtils.hasText(payload.getIdentityDigest()) && StringUtils.hasText(payload.getDeviceId())) {
            String activeKey = activeKey(payload.getIdentityDigest(), payload.getDeviceId());
            String activeCaptchaId = stringRedisTemplate.opsForValue().get(activeKey);
            if (captchaId.equals(activeCaptchaId)) {
                stringRedisTemplate.delete(activeKey);
            }
        }
        markStatus(captchaId, status);
    }

    private void markStatus(String captchaId, String status) {
        stringRedisTemplate.opsForValue().set(statusKey(captchaId), status, CAPTCHA_EXPIRE);
    }

    private void applyRateLimit(String key, int limit) {
        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            stringRedisTemplate.expire(key, RATE_LIMIT_WINDOW);
        }
        if (count != null && count > limit) {
            throw new BizException(HttpStatus.TOO_MANY_REQUESTS, ErrorCodes.AUTH_CAPTCHA_REQUEST_TOO_FREQUENT, "获取验证码过于频繁，请稍后再试");
        }
    }

    private void savePayload(String key, CaptchaChallengePayload payload, Duration ttl) {
        try {
            stringRedisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(payload), ttl);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("验证码挑战序列化失败", e);
        }
    }

    private CaptchaChallengePayload loadPayload(String key) {
        String raw = stringRedisTemplate.opsForValue().get(key);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return objectMapper.readValue(raw, CaptchaChallengePayload.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("验证码挑战解析失败", e);
        }
    }

    private Duration remainingTtl(CaptchaChallengePayload payload) {
        if (payload.getExpireAt() == null) {
            return CAPTCHA_EXPIRE;
        }
        Duration remaining = Duration.between(LocalDateTime.now(), payload.getExpireAt().plusSeconds(120));
        if (remaining.isNegative() || remaining.isZero()) {
            return Duration.ofSeconds(1);
        }
        return remaining;
    }

    private String buildSvg(String answer) {
        StringBuilder builder = new StringBuilder();
        builder.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"140\" height=\"48\" viewBox=\"0 0 140 48\">");
        builder.append("<rect width=\"140\" height=\"48\" rx=\"8\" fill=\"#F6F7FB\"/>");
        for (int i = 0; i < 4; i++) {
            int x1 = ThreadLocalRandom.current().nextInt(0, 140);
            int y1 = ThreadLocalRandom.current().nextInt(0, 48);
            int x2 = ThreadLocalRandom.current().nextInt(0, 140);
            int y2 = ThreadLocalRandom.current().nextInt(0, 48);
            builder.append("<line x1=\"").append(x1).append("\" y1=\"").append(y1)
                    .append("\" x2=\"").append(x2).append("\" y2=\"").append(y2)
                    .append("\" stroke=\"#D7DCEA\" stroke-width=\"1\"/>");
        }
        for (int i = 0; i < 10; i++) {
            int cx = ThreadLocalRandom.current().nextInt(8, 132);
            int cy = ThreadLocalRandom.current().nextInt(8, 40);
            builder.append("<circle cx=\"").append(cx).append("\" cy=\"").append(cy)
                    .append("\" r=\"1.3\" fill=\"#C4CBDA\"/>");
        }
        for (int i = 0; i < answer.length(); i++) {
            int x = 20 + (i * 27) + ThreadLocalRandom.current().nextInt(-2, 3);
            int y = 31 + ThreadLocalRandom.current().nextInt(-2, 3);
            int rotate = ThreadLocalRandom.current().nextInt(-18, 19);
            String color = i % 2 == 0 ? "#2D4B7C" : "#6B2C4A";
            builder.append("<text x=\"").append(x)
                    .append("\" y=\"").append(y)
                    .append("\" font-size=\"24\" font-family=\"Verdana, Arial, sans-serif\" font-weight=\"700\" fill=\"")
                    .append(color)
                    .append("\" transform=\"rotate(").append(rotate).append(' ').append(x).append(' ').append(y).append(")\">")
                    .append(answer.charAt(i))
                    .append("</text>");
        }
        builder.append("</svg>");
        return builder.toString();
    }

    private String generateAnswer() {
        StringBuilder answer = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            answer.append(CAPTCHA_CHARS[ThreadLocalRandom.current().nextInt(CAPTCHA_CHARS.length)]);
        }
        return answer.toString();
    }

    private String challengeKey(String captchaId) {
        return "auth:captcha:challenge:" + captchaId;
    }

    private String statusKey(String captchaId) {
        return "auth:captcha:status:" + captchaId;
    }

    private String activeKey(String identityDigest, String deviceId) {
        return "auth:captcha:active:" + SCENE_PASSWORD_LOGIN + ":" + identityDigest + ":" + deviceId;
    }

    private String rateKey(String dimension, String value) {
        return "auth:captcha:rate:" + dimension + ":" + value;
    }

    private String normalizeIdentity(String identity) {
        return identity == null ? "" : identity.trim();
    }

    private String normalizeDeviceId(String deviceId) {
        return StringUtils.hasText(deviceId) ? deviceId.trim() : "default-device";
    }

    private String normalizeIp(String ip) {
        return StringUtils.hasText(ip) ? ip.trim() : "unknown-ip";
    }

    private String normalizeCaptchaCode(String captchaCode) {
        return captchaCode == null ? "" : captchaCode.trim().toUpperCase(Locale.ROOT);
    }

    private String digest(String value) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = messageDigest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CaptchaChallengePayload {
        private String scene;
        private String identityDigest;
        private String deviceId;
        private String ip;
        private String answerDigest;
        private LocalDateTime issuedAt;
        private LocalDateTime expireAt;
        private Integer attemptCount;
        private Integer maxAttempts;
    }

    @Data
    @AllArgsConstructor
    @Schema(name = "AuthCaptchaChallenge", description = "图形验证码获取结果")
    public static class CaptchaChallenge {
        @Schema(description = "验证码挑战标识", example = "cpt_01HXYZABCDEF")
        private String captchaId;
        @Schema(description = "Base64 编码的图形验证码内容", example = "PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciPjwvU3ZnPg==")
        private String captchaImageBase64;
        @Schema(description = "图像 MIME 类型", example = "image/svg+xml")
        private String mimeType;
        @Schema(description = "过期秒数", example = "180")
        private int expireInSeconds;
        @Schema(description = "当前是否要求验证码", example = "true")
        private boolean required;
    }
}
