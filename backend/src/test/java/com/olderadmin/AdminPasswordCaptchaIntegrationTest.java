package com.olderadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.model.AuthPolicy;
import com.olderadmin.model.AuthSecurityState;
import com.olderadmin.model.UserAuthBinding;
import com.olderadmin.repository.AuthPolicyRepository;
import com.olderadmin.repository.AuthSecurityStateRepository;
import com.olderadmin.repository.UserAuthBindingRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminPasswordCaptchaIntegrationTest {

    private static final String ADMIN_IDENTITY = "admin";
    private static final String ADMIN_PASSWORD = "Admin@123456";
    private static final String DEVICE_ID = "pc-chrome-admin-captcha-test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthSecurityStateRepository authSecurityStateRepository;

    @Autowired
    private UserAuthBindingRepository userAuthBindingRepository;

    @Autowired
    private AuthPolicyRepository authPolicyRepository;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @BeforeEach
    void setUp() {
        clearCaptchaRedisKeys();
        resetAdminSecurityState();
        ensureAdminPolicy();
    }

    @AfterEach
    void tearDown() {
        clearCaptchaRedisKeys();
        resetAdminSecurityState();
    }

    @Test
    void adminPasswordLoginShouldRequireCaptchaAfterThreeFailures() throws Exception {
        loginExpectBadRequest(ADMIN_PASSWORD + "1");
        loginExpectBadRequest(ADMIN_PASSWORD + "2");
        loginExpectBadRequest(ADMIN_PASSWORD + "3");

        JsonNode precheck = readData(mockMvc.perform(post("/api/auth/precheck")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginType", "PASSWORD",
                                "identity", ADMIN_IDENTITY
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(precheck.get("needCaptcha").asBoolean());
        assertFalse(precheck.get("locked").asBoolean());

        MvcResult result = mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", ADMIN_IDENTITY,
                                "password", ADMIN_PASSWORD,
                                "deviceId", DEVICE_ID
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode root = readRoot(result);
        assertFalse(root.get("success").asBoolean());
        assertEquals(ErrorCodes.AUTH_CAPTCHA_REQUIRED, root.get("code").asText());

        CaptchaResponse captcha = issueCaptcha();
        MvcResult successResult = mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", ADMIN_IDENTITY,
                                "password", ADMIN_PASSWORD,
                                "captchaId", captcha.captchaId(),
                                "captchaCode", captcha.answer(),
                                "deviceId", DEVICE_ID
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode successData = readData(successResult);
        assertFalse(successData.get("token").asText().isBlank());
        assertFalse(successData.get("refreshToken").asText().isBlank());
        AuthSecurityState state = loadState();
        assertEquals(0, state.getFailCount());
        assertEquals(0, state.getCaptchaRequired());
        assertEquals(null, state.getLockUntil());
    }

    @Test
    void captchaShouldBeSingleUseWhenPasswordStillIncorrect() throws Exception {
        loginExpectBadRequest(ADMIN_PASSWORD + "1");
        loginExpectBadRequest(ADMIN_PASSWORD + "2");
        loginExpectBadRequest(ADMIN_PASSWORD + "3");

        CaptchaResponse captcha = issueCaptcha();

        MvcResult firstResult = mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", ADMIN_IDENTITY,
                                "password", ADMIN_PASSWORD + "9",
                                "captchaId", captcha.captchaId(),
                                "captchaCode", captcha.answer(),
                                "deviceId", DEVICE_ID
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertEquals("用户名或密码错误", readRoot(firstResult).get("message").asText());

        MvcResult secondResult = mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", ADMIN_IDENTITY,
                                "password", ADMIN_PASSWORD,
                                "captchaId", captcha.captchaId(),
                                "captchaCode", captcha.answer(),
                                "deviceId", DEVICE_ID
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode secondRoot = readRoot(secondResult);
        assertEquals(ErrorCodes.AUTH_CAPTCHA_USED, secondRoot.get("code").asText());
    }

    @Test
    void adminPasswordLoginShouldLockAfterFiveFailures() throws Exception {
        loginExpectBadRequest(ADMIN_PASSWORD + "1");
        loginExpectBadRequest(ADMIN_PASSWORD + "2");
        loginExpectBadRequest(ADMIN_PASSWORD + "3");

        CaptchaResponse fourthCaptcha = issueCaptcha();
        loginWithCaptchaExpectBadRequest(ADMIN_PASSWORD + "4", fourthCaptcha);

        CaptchaResponse fifthCaptcha = issueCaptcha();
        loginWithCaptchaExpectBadRequest(ADMIN_PASSWORD + "5", fifthCaptcha);

        MvcResult lockedResult = mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", ADMIN_IDENTITY,
                                "password", ADMIN_PASSWORD,
                                "deviceId", DEVICE_ID
                        ))))
                .andExpect(status().is(423))
                .andReturn();

        JsonNode root = readRoot(lockedResult);
        assertEquals(ErrorCodes.AUTH_ACCOUNT_LOCKED, root.get("code").asText());
        AuthSecurityState state = loadState();
        assertNotNull(state.getLockUntil());
        assertTrue(state.getLockUntil().isAfter(LocalDateTime.now()));
    }

    private void loginExpectBadRequest(String wrongPassword) throws Exception {
        mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", ADMIN_IDENTITY,
                                "password", wrongPassword,
                                "deviceId", DEVICE_ID
                        ))))
                .andExpect(status().isBadRequest());
    }

    private void loginWithCaptchaExpectBadRequest(String wrongPassword, CaptchaResponse captcha) throws Exception {
        mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", ADMIN_IDENTITY,
                                "password", wrongPassword,
                                "captchaId", captcha.captchaId(),
                                "captchaCode", captcha.answer(),
                                "deviceId", DEVICE_ID
                        ))))
                .andExpect(status().isBadRequest());
    }

    private CaptchaResponse issueCaptcha() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/captcha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", ADMIN_IDENTITY,
                                "scene", "PASSWORD_LOGIN",
                                "deviceId", DEVICE_ID
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = readData(result);
        String captchaId = data.get("captchaId").asText();
        String imageBase64 = data.get("captchaImageBase64").asText();
        assertFalse(captchaId.isBlank());
        assertFalse(imageBase64.isBlank());
        return new CaptchaResponse(captchaId, decodeCaptchaAnswer(imageBase64));
    }

    private String decodeCaptchaAnswer(String imageBase64) {
        String svg = new String(java.util.Base64.getDecoder().decode(imageBase64), java.nio.charset.StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile("<text[^>]*>([A-Z0-9])</text>").matcher(svg);
        StringBuilder answer = new StringBuilder();
        while (matcher.find()) {
            answer.append(matcher.group(1));
        }
        if (answer.length() != 4) {
            throw new IllegalStateException("未能从 SVG 中解析出完整验证码");
        }
        return answer.toString();
    }

    private JsonNode readData(MvcResult result) throws Exception {
        return readRoot(result).get("data");
    }

    private JsonNode readRoot(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }

    private void ensureAdminPolicy() {
        AuthPolicy policy = authPolicyRepository.findByScopeTypeAndScopeValue("USER_TYPE", "ADMIN")
                .orElseThrow(() -> new IllegalStateException("管理员认证策略不存在"));
        policy.setCaptchaAfterFailCount(3);
        policy.setMaxFailCount(5);
        policy.setLockMinutes(15);
        authPolicyRepository.save(policy);
    }

    private void resetAdminSecurityState() {
        UserAuthBinding binding = userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("PASSWORD", ADMIN_IDENTITY, "ACTIVE")
                .orElseThrow(() -> new IllegalStateException("管理员密码绑定不存在"));
        AuthSecurityState state = authSecurityStateRepository.findByUserId(binding.getUserId()).orElseGet(() -> {
            AuthSecurityState created = new AuthSecurityState();
            created.setUserId(binding.getUserId());
            return created;
        });
        state.setFailCount(0);
        state.setCaptchaRequired(0);
        state.setLockUntil(null);
        state.setLastFailAt(null);
        state.setLastFailIp(null);
        state.setRiskLevel("LOW");
        authSecurityStateRepository.save(state);
    }

    private AuthSecurityState loadState() {
        UserAuthBinding binding = userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("PASSWORD", ADMIN_IDENTITY, "ACTIVE")
                .orElseThrow(() -> new IllegalStateException("管理员密码绑定不存在"));
        return authSecurityStateRepository.findByUserId(binding.getUserId())
                .orElseThrow(() -> new IllegalStateException("管理员安全状态不存在"));
    }

    private void clearCaptchaRedisKeys() {
        Set<String> keys = stringRedisTemplate.keys("auth:captcha:*");
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
        }
    }

    private record CaptchaResponse(String captchaId, String answer) {
    }
}
