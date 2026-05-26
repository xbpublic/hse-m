package com.olderadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.model.LoginAuditLog;
import com.olderadmin.model.OperationLog;
import com.olderadmin.repository.UserAuthBindingRepository;
import com.olderadmin.repository.LoginAuditLogRepository;
import com.olderadmin.repository.OperationLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ElderRegistrationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoginAuditLogRepository loginAuditLogRepository;

    @Autowired
    private OperationLogRepository operationLogRepository;

    @Autowired
    private UserAuthBindingRepository userAuthBindingRepository;

    @Test
    void registrationFieldsAndAdminReviewFlowWorkAsExpected() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        assertNotNull(adminToken);

        String phoneMissing = uniquePhone();
        String codeMissing = sendSmsCode(phoneMissing);
        mockMvc.perform(post("/api/auth/sms/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", phoneMissing,
                                "smsCode", codeMissing,
                                "realName", "Test Elder Missing"
                        ))))
                .andExpect(status().isBadRequest());

        String phone = uniquePhone();
        String code = sendSmsCode(phone);
        JsonNode registerData = readData(
                mockMvc.perform(post("/api/auth/sms/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "mobile", phone,
                                        "smsCode", code,
                                        "realName", "Test Elder Full",
                                        "gender", "MALE",
                                        "birthDate", "1958-10-01",
                                        "formerUnit", "Former Unit A",
                                        "rankLevel", "Level A"
                                ))))
                        .andExpect(status().isOk())
                        .andReturn());

        String elderToken = registerData.get("token").asText();
        long elderId = registerData.get("user").get("userId").asLong();

        JsonNode profile = readData(mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("MALE", profile.get("gender").asText());
        assertEquals("1958-10-01", profile.get("birthDate").asText());
        assertEquals("Former Unit A", profile.get("formerUnit").asText());
        assertEquals("Level A", profile.get("rankLevel").asText());
        assertTrue(isNullOrEmpty(profile.get("idCardNo")));
        assertTrue(profile.get("idCardFrontUrl").isNull());
        assertTrue(profile.get("idCardBackUrl").isNull());
        assertFalse(profile.get("reservedIdCardFrontUploaded").asBoolean());
        assertFalse(profile.get("reservedIdCardBackUploaded").asBoolean());

        mockMvc.perform(put("/api/user/profile")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                                "displayName", "Senior User",
                                "realName", "Test Elder Full",
                                "mobile", phone,
                                "gender", "MALE",
                                "birthDate", "1958-10-01",
                                "formerUnit", "Former Unit A",
                                "rankLevel", "Level B",
                                "idCardNo", "320101198001011234",
                                "idCardFrontUrl", "/mock/front.jpg",
                                "idCardBackUrl", "/mock/back.jpg"
                        ))))
                .andExpect(status().isOk());

        JsonNode updatedProfile = readData(mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(updatedProfile.get("idCardFrontUrl").isNull());
        assertTrue(updatedProfile.get("idCardBackUrl").isNull());
        assertTrue(updatedProfile.get("reservedIdCardFrontUploaded").asBoolean());
        assertTrue(updatedProfile.get("reservedIdCardBackUploaded").asBoolean());

        mockMvc.perform(patch("/api/admin/elder-users/{id}/approve", elderId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Basic profile verified"))))
                .andExpect(status().isOk());

        JsonNode detail = readData(mockMvc.perform(get("/api/admin/elder-users/{id}", elderId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("Level B", detail.get("rankLevel").asText());
        assertEquals("Basic profile verified", detail.get("reviewRemark").asText());
        assertFalse(detail.get("reviewedBy").asText().isBlank());
        assertEquals(maskMobile(phone), detail.get("mobile").asText());

        JsonNode revealedMobile = readData(mockMvc.perform(get("/api/admin/elder-users/{id}/mobile", elderId)
                        .header("Authorization", bearer(adminToken))
                        .param("source", "detail"))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(phone, revealedMobile.get("mobile").asText());

        JsonNode revealedIdentity = readData(mockMvc.perform(get("/api/admin/elder-users/{id}/identity-info", elderId)
                        .header("Authorization", bearer(adminToken))
                        .param("source", "detail-idcard"))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("320101198001011234", revealedIdentity.get("idCardNo").asText());
        assertEquals("/mock/front.jpg", revealedIdentity.get("idCardFrontUrl").asText());

        mockMvc.perform(get("/api/admin/elder-users/{id}/identity-info", elderId)
                        .header("Authorization", bearer(loginAndGetToken("operator", "Admin@123456")))
                        .param("source", "detail-idcard"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/user/reservations")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", 1,
                                "activityName", "IntegrationFlow",
                                "startTime", "2026-04-11T09:00:00",
                                "endTime", "2026-04-11T11:00:00",
                                "participants", 1
                        ))))
                .andExpect(status().isOk());

        String batchPhone1 = uniquePhone();
        long batchId1 = registerElder(batchPhone1, "Batch Elder One", "MALE", "Batch Unit", "Level Batch");
        String batchPhone2 = uniquePhone();
        long batchId2 = registerElder(batchPhone2, "Batch Elder Two", "FEMALE", "Batch Unit", "Level Batch");

        JsonNode batchApprove = readData(mockMvc.perform(post("/api/admin/elder-users/batch-approve")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", java.util.List.of(batchId1, batchId2),
                                "reason", "Batch approved"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(2, batchApprove.get("successCount").asInt());

        mockMvc.perform(get("/api/admin/elder-users/export")
                        .header("Authorization", bearer(adminToken))
                        .param("keyword", "Batch Elder"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));

        String rejectedMobile = uniquePhone();
        long rejectedId = registerElder(rejectedMobile, "Rejected Elder", "FEMALE", "Retry Unit", "Retry Level");
        String rejectedToken = loginBySms(rejectedMobile);

        mockMvc.perform(patch("/api/admin/elder-users/{id}/reject", rejectedId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Need correction"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/user/profile/resubmit-review")
                        .header("Authorization", bearer(rejectedToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("remark", "Updated profile and resubmitted"))))
                .andExpect(status().isOk());

        JsonNode history = readData(mockMvc.perform(get("/api/admin/elder-users/{id}/review-history", rejectedId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(history.isArray());
        assertTrue(history.size() >= 3);
        assertEquals("RESUBMIT", history.get(0).get("actionType").asText());
        assertEquals(maskMobile(rejectedMobile), history.get(0).get("snapshotMobile").asText());
        assertNotEquals("/mock/front.jpg", detail.get("idCardFrontUrl").asText());
    }

    @Test
    void forwardedHeadersAreUsedForAuditLogs() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        LoginAuditLog latestLoginLog = loginAuditLogRepository.findAll().stream()
                .max(java.util.Comparator.comparing(LoginAuditLog::getId))
                .orElseThrow();
        assertEquals("203.0.113.10", latestLoginLog.getIp());

        String phone = uniquePhone();
        long elderId = registerElder(phone, "Proxy Elder", "MALE", "Proxy Unit", "Proxy Level");

        mockMvc.perform(patch("/api/admin/elder-users/{id}/approve", elderId)
                        .header("Authorization", bearer(adminToken))
                        .header("X-Forwarded-For", "198.51.100.20, 10.0.0.9")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "admin.example.gov")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Proxy review approved"))))
                .andExpect(status().isOk());

        OperationLog latestOperationLog = operationLogRepository.findAll().stream()
                .max(java.util.Comparator.comparing(OperationLog::getId))
                .orElseThrow();
        assertEquals("198.51.100.20", latestOperationLog.getIp());
        assertTrue(latestOperationLog.getDetail().contains("forwardedFor=198.51.100.20, 10.0.0.9"));
        assertTrue(latestOperationLog.getDetail().contains("host=admin.example.gov"));
        assertTrue(latestOperationLog.getDetail().contains("scheme=https"));
    }

    @Test
    void bannerRejectsLocalOnlyImageUrls() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");

        mockMvc.perform(post("/api/banners")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Invalid Banner",
                                "imageUrl", "http://127.0.0.1:3000/banner.png",
                                "linkUrl", "/notifications",
                                "targetType", "INTERNAL",
                                "sortNo", 1,
                                "status", 1,
                                "description", "should fail"
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void elderSmsAndWechatLoginReturnRegistrationGuidanceUntilRegistered() throws Exception {
        String unregisteredPhone = uniquePhone();
        String loginCode = readData(mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", unregisteredPhone,
                                "scene", "LOGIN"
                        ))))
                .andExpect(status().isOk())
                .andReturn()).get("debugCode").asText();

        JsonNode smsLogin = readData(mockMvc.perform(post("/api/auth/sms/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", unregisteredPhone,
                                "smsCode", loginCode
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(smsLogin.get("needRegister").asBoolean());
        assertEquals("ELDER_REGISTER", smsLogin.get("nextAction").asText());

        JsonNode wechatLogin = readData(mockMvc.perform(post("/api/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "wx-need-register"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(wechatLogin.get("needRegister").asBoolean());
        assertTrue(wechatLogin.get("needBindMobile").asBoolean());
        assertTrue(wechatLogin.get("needCompleteProfile").asBoolean());
        assertEquals("ELDER_REGISTER", wechatLogin.get("nextAction").asText());
    }

    @Test
    void elderRegisterCreatesSmsWechatBindingsAndSupportsWechatLogin() throws Exception {
        String phone = uniquePhone();
        String code = sendSmsCode(phone);
        String openid = "mock_openid_" + UUID.randomUUID();
        String unionid = "mock_union_" + UUID.randomUUID();
        String idCardNo = "1" + System.currentTimeMillis() + String.valueOf(Math.abs(UUID.randomUUID().hashCode())).substring(0, 4);

        JsonNode registerData = readData(mockMvc.perform(post("/api/auth/elder/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", phone,
                                "smsCode", code,
                                "realName", "Wechat Elder",
                                "gender", "MALE",
                                "birthDate", "1956-03-12",
                                "formerUnit", "Wechat Unit",
                                "rankLevel", "Wechat Rank",
                                "idCardNo", idCardNo,
                                "openid", openid,
                                "unionid", unionid
                        ))))
                .andExpect(status().isOk())
                .andReturn());

        long userId = registerData.get("user").get("userId").asLong();
        assertEquals("PENDING", registerData.get("verifyStatus").asText());
        assertEquals("LOGIN_SUCCESS", registerData.get("nextAction").asText());
        assertTrue(userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("SMS", phone, "ACTIVE").isPresent());
        assertTrue(userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", openid, "ACTIVE").isPresent());
        assertTrue(userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", unionid, "ACTIVE").isPresent());
        assertEquals(userId, userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", openid, "ACTIVE").orElseThrow().getUserId());

        JsonNode wechatLogin = readData(mockMvc.perform(post("/api/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "openid", openid
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertFalse(wechatLogin.get("needRegister").asBoolean());
        assertEquals(phone, wechatLogin.get("login").get("user").get("username").asText());
    }

    @Test
    void wechatPhoneFlowCanCompleteProfileAndRefreshSession() throws Exception {
        String loginCode = "login-" + UUID.randomUUID();
        String phoneCode = "phone-" + UUID.randomUUID();

        JsonNode loginFlow = readData(mockMvc.perform(post("/api/auth/elder/wechat-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginCode", loginCode,
                                "phoneCode", phoneCode,
                                "deviceId", "mini-device-1"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("COMPLETE_PROFILE", loginFlow.get("flowState").asText());
        assertTrue(loginFlow.get("needCompleteProfile").asBoolean());
        assertFalse(loginFlow.get("registerToken").asText().isBlank());
        assertTrue(loginFlow.get("mobile").asText().startsWith("139"));

        JsonNode completed = readData(mockMvc.perform(post("/api/auth/elder/complete-profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "registerToken", loginFlow.get("registerToken").asText(),
                                "realName", "Flow Elder",
                                "gender", "FEMALE",
                                "birthDate", "1962-06-18",
                                "idCardNo", "32010119620618" + String.valueOf(Math.abs(UUID.randomUUID().hashCode())).substring(0, 4),
                                "formerUnit", "Flow Unit",
                                "rankLevel", "Flow Rank",
                                "deviceId", "mini-device-1"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("LOGIN_SUCCESS", completed.get("nextAction").asText());
        assertFalse(completed.get("refreshToken").asText().isBlank());

        JsonNode refreshed = readData(mockMvc.perform(post("/api/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", completed.get("refreshToken").asText(),
                                "deviceId", "mini-device-1"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertFalse(refreshed.get("accessToken").asText().isBlank());
        assertFalse(refreshed.get("refreshToken").asText().isBlank());

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", refreshed.get("refreshToken").asText(),
                                "deviceId", "mini-device-1"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", refreshed.get("refreshToken").asText(),
                                "deviceId", "mini-device-1"
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void wechatLegacyPhoneFlowCanStartCompleteProfile() throws Exception {
        String loginCode = "legacy-login-" + UUID.randomUUID();
        String encryptedData = "legacy-encrypted-" + UUID.randomUUID();
        String iv = "legacy-iv-" + UUID.randomUUID();

        JsonNode loginFlow = readData(mockMvc.perform(post("/api/auth/elder/wechat-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginCode", loginCode,
                                "encryptedData", encryptedData,
                                "iv", iv,
                                "deviceId", "mini-device-legacy"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("COMPLETE_PROFILE", loginFlow.get("flowState").asText());
        assertTrue(loginFlow.get("needCompleteProfile").asBoolean());
        assertFalse(loginFlow.get("registerToken").asText().isBlank());
        assertTrue(loginFlow.get("mobile").asText().startsWith("139"));
    }

    private long registerElder(String mobile, String realName, String gender, String formerUnit, String rankLevel) throws Exception {
        String code = sendSmsCode(mobile);
        JsonNode data = readData(
                mockMvc.perform(post("/api/auth/sms/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "mobile", mobile,
                                        "smsCode", code,
                                        "realName", realName,
                                        "gender", gender,
                                        "birthDate", "1955-01-01",
                                        "formerUnit", formerUnit,
                                        "rankLevel", rankLevel
                                ))))
                        .andExpect(status().isOk())
                        .andReturn());
        return data.get("user").get("userId").asLong();
    }

    private String loginAndGetToken(String identity, String password) throws Exception {
        JsonNode data = readData(mockMvc.perform(post("/api/auth/password/login")
                        .header("X-Forwarded-For", "203.0.113.10, 10.0.0.8")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "admin.example.gov")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", identity,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        return data.get("token").asText();
    }

    private String loginBySms(String mobile) throws Exception {
        String code = readData(mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", mobile,
                                "scene", "LOGIN"
                        ))))
                .andExpect(status().isOk())
                .andReturn()).get("debugCode").asText();
        JsonNode data = readData(mockMvc.perform(post("/api/auth/sms/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", mobile,
                                "smsCode", code
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        return data.get("token").asText();
    }

    private String sendSmsCode(String mobile) throws Exception {
        JsonNode data = readData(mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", mobile,
                                "scene", "REGISTER"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        return data.get("debugCode").asText();
    }

    private JsonNode readData(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("data");
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String uniquePhone() {
        String suffix = String.valueOf(Math.abs(UUID.randomUUID().hashCode()));
        suffix = (suffix + "00000000").substring(0, 8);
        return "139" + suffix;
    }

    private boolean isNullOrEmpty(JsonNode node) {
        return node == null || node.isNull() || node.asText().isBlank();
    }

    private String maskMobile(String mobile) {
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }
}
