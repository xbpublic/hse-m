package com.olderadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.model.Banner;
import com.olderadmin.model.OperationLog;
import com.olderadmin.repository.BannerRepository;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UserPortalMessageIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OperationLogRepository operationLogRepository;

    @Autowired
    private BannerRepository bannerRepository;

    @Test
    void notificationPaginationAndReadFlowWorkAsExpected() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String elderMobile = uniquePhone();
        String elderToken = registerElderAndGetToken(elderMobile, "Message Elder", "MALE", "Message Unit", "Message Level");
        long elderId = readData(mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn()).get("id").asLong();

        createNotification(adminToken, Map.of("title", "All Notice", "content", "all users", "type", "SYSTEM", "targetType", "ALL"));
        createNotification(adminToken, Map.of("title", "Review Notice", "content", "review message", "type", "REVIEW", "targetType", "ELDER"));
        createNotification(adminToken, Map.of("title", "Reservation Notice", "content", "reservation message", "type", "RESERVATION", "targetType", "USER", "targetId", elderId));

        JsonNode pageData = readData(mockMvc.perform(get("/api/user/notifications")
                        .header("Authorization", bearer(elderToken))
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(pageData.get("pageData").get("records").size() >= 3);
        assertTrue(pageData.get("unreadCount").asLong() >= 3);

        long firstNotificationId = pageData.get("pageData").get("records").get(0).get("id").asLong();
        mockMvc.perform(post("/api/user/notifications/{id}/read", firstNotificationId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk());

        JsonNode readOnly = readData(mockMvc.perform(get("/api/user/notifications")
                        .header("Authorization", bearer(elderToken))
                        .param("status", "READ")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(readOnly.get("pageData").get("records").size() >= 1);

        JsonNode reviewOnly = readData(mockMvc.perform(get("/api/user/notifications")
                        .header("Authorization", bearer(elderToken))
                        .param("type", "REVIEW")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("REVIEW", reviewOnly.get("pageData").get("records").get(0).get("type").asText());

        long archiveId = pageData.get("pageData").get("records").get(1).get("id").asLong();
        mockMvc.perform(post("/api/user/notifications/{id}/archive", archiveId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk());

        JsonNode activeOnly = readData(mockMvc.perform(get("/api/user/notifications")
                        .header("Authorization", bearer(elderToken))
                        .param("archived", "false")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(activeOnly.get("pageData").get("records").size() >= 1);

        JsonNode archivedOnly = readData(mockMvc.perform(get("/api/user/notifications")
                        .header("Authorization", bearer(elderToken))
                        .param("archived", "true")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(archivedOnly.get("pageData").get("records").size() >= 1);
        assertTrue(archivedOnly.get("pageData").get("records").get(0).get("archived").asBoolean());

        mockMvc.perform(post("/api/user/notifications/read-all")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk());

        JsonNode unreadCount = readData(mockMvc.perform(get("/api/user/notifications/unread-count")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(0, unreadCount.get("unreadCount").asLong());

        OperationLog latestNotificationLog = operationLogRepository.findAll().stream()
                .filter(item -> "用户端消息".equals(item.getModule()))
                .max(java.util.Comparator.comparing(OperationLog::getId))
                .orElse(null);
        assertNotNull(latestNotificationLog);
        assertTrue(latestNotificationLog.getAction().contains("已读") || latestNotificationLog.getAction().contains("归档"));
    }

    @Test
    void userPortalAndBindingAuditLogsContainForwardedSource() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String mobile = uniquePhone();
        String elderToken = registerElderAndGetToken(mobile, "Audit Elder", "MALE", "Audit Unit", "Audit Level");
        long elderId = readData(mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn()).get("id").asLong();

        mockMvc.perform(patch("/api/admin/elder-users/{id}/approve", elderId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Enable portal biz"))))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/user/profile")
                        .header("Authorization", bearer(elderToken))
                        .header("X-Forwarded-For", "198.51.100.30, 10.0.0.5")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "elder.example.gov.cn")
                        .header("X-Forwarded-Port", "443")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "realName", "Audit Elder Updated",
                                "displayName", "Audit Elder Updated",
                                "formerUnit", "Audit Unit 2",
                                "rankLevel", "Audit Level 2"
                        ))))
                .andExpect(status().isOk());

        JsonNode reservation = readData(mockMvc.perform(post("/api/user/reservations")
                        .header("Authorization", bearer(elderToken))
                        .header("X-Forwarded-For", "198.51.100.30, 10.0.0.5")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "elder.example.gov.cn")
                        .header("X-Forwarded-Port", "443")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", 1,
                                "activityName", "Audit Reservation",
                                "startTime", "2030-01-02T09:00:00",
                                "endTime", "2030-01-02T11:00:00",
                                "participants", 2
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("Audit Reservation", reservation.get("activityName").asText());

        JsonNode certificate = readData(mockMvc.perform(post("/api/user/certificates")
                        .header("Authorization", bearer(elderToken))
                        .header("X-Forwarded-For", "198.51.100.30, 10.0.0.5")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "elder.example.gov.cn")
                        .header("X-Forwarded-Port", "443")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "certificateTypeId", 1,
                                "applyContent", "Audit Certificate",
                                "materials", "ID Copy"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals("PENDING", certificate.get("status").asText());

        mockMvc.perform(post("/api/auth/bind/password")
                        .header("Authorization", bearer(elderToken))
                        .header("X-Forwarded-For", "198.51.100.31, 10.0.0.5")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "auth.example.gov.cn")
                        .header("X-Forwarded-Port", "443")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "audit_" + mobile,
                                "password", "AuditPass@123"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/unbind")
                        .header("Authorization", bearer(elderToken))
                        .header("X-Forwarded-For", "198.51.100.31, 10.0.0.5")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "auth.example.gov.cn")
                        .header("X-Forwarded-Port", "443")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("authType", "SMS"))))
                .andExpect(status().isOk());

        OperationLog profileLog = latestLogByAction("更新个人资料");
        assertNotNull(profileLog);
        assertEquals("198.51.100.30", profileLog.getIp());
        assertTrue(profileLog.getDetail().contains("host=elder.example.gov.cn"));
        assertTrue(profileLog.getDetail().contains("scheme=https"));
        assertTrue(profileLog.getDetail().contains("port=443"));

        OperationLog reservationLog = latestLogByAction("提交预约");
        assertNotNull(reservationLog);
        assertTrue(reservationLog.getDetail().contains("Audit Reservation"));
        assertTrue(reservationLog.getDetail().contains("participants=2"));

        OperationLog certificateLog = latestLogByAction("提交证件申请");
        assertNotNull(certificateLog);
        assertTrue(certificateLog.getDetail().contains("typeId=1"));
        assertTrue(certificateLog.getDetail().contains("status=PENDING"));

        OperationLog bindLog = latestLogByAction("绑定密码登录");
        assertNotNull(bindLog);
        assertEquals("198.51.100.31", bindLog.getIp());
        assertTrue(bindLog.getDetail().contains("target=bindPassword"));
        assertTrue(bindLog.getDetail().contains("host=auth.example.gov.cn"));

        OperationLog unbindLog = latestLogByAction("解绑登录方式");
        assertNotNull(unbindLog);
        assertTrue(unbindLog.getDetail().contains("target=SMS"));
        assertTrue(unbindLog.getDetail().contains("forwardedFor=198.51.100.31, 10.0.0.5"));
    }

    @Test
    void elderBannersOnlyReturnEnabledOrderedDisplayFields() throws Exception {
        String elderToken = registerElderAndGetToken(uniquePhone(), "Banner Elder", "MALE", "Banner Unit", "Banner Level");

        Banner disabled = new Banner();
        disabled.setTitle("Disabled Banner");
        disabled.setImageUrl("/static/disabled.jpg");
        disabled.setLinkUrl("/notifications/disabled");
        disabled.setTargetType("INTERNAL");
        disabled.setSortNo(0);
        disabled.setStatus(0);
        bannerRepository.save(disabled);

        Banner lowPriority = new Banner();
        lowPriority.setTitle("Low Priority Banner");
        lowPriority.setImageUrl("/static/low.jpg");
        lowPriority.setLinkUrl("/reservations");
        lowPriority.setTargetType("INTERNAL");
        lowPriority.setDescription("low description");
        lowPriority.setSortNo(20);
        lowPriority.setStatus(1);
        bannerRepository.save(lowPriority);

        Banner highPriority = new Banner();
        highPriority.setTitle("High Priority Banner");
        highPriority.setImageUrl("https://cdn.example.com/high.jpg");
        highPriority.setLinkUrl("https://example.com/article/1");
        highPriority.setTargetType("EXTERNAL");
        highPriority.setDescription("policy poster");
        highPriority.setSortNo(1);
        highPriority.setStatus(1);
        bannerRepository.save(highPriority);

        JsonNode banners = readData(mockMvc.perform(get("/api/user/banners")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn());

        assertTrue(banners.isArray());
        assertTrue(banners.size() >= 2);
        assertEquals("High Priority Banner", banners.get(0).get("title").asText());
        assertEquals("https://example.com/article/1", banners.get(0).get("linkUrl").asText());
        assertEquals("policy poster", banners.get(0).get("description").asText());
        assertTrue(banners.get(0).get("actionType") == null);
        assertTrue(banners.get(0).get("actionUrl") == null);
        assertTrue(streamTitles(banners).noneMatch("Disabled Banner"::equals));
        assertTrue(streamTitles(banners).anyMatch("Low Priority Banner"::equals));
    }

    private java.util.stream.Stream<String> streamTitles(JsonNode array) {
        java.util.List<String> titles = new java.util.ArrayList<>();
        array.forEach(item -> titles.add(item.get("title").asText()));
        return titles.stream();
    }

    private OperationLog latestLogByAction(String action) {
        return operationLogRepository.findAll().stream()
                .filter(item -> action.equals(item.getAction()))
                .max(java.util.Comparator.comparing(OperationLog::getId))
                .orElse(null);
    }

    private void createNotification(String adminToken, Map<String, Object> payload) throws Exception {
        mockMvc.perform(post("/api/notifications")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk());
    }

    private String registerElderAndGetToken(String mobile, String realName, String gender, String formerUnit, String rankLevel) throws Exception {
        String code = sendSmsCode(mobile);
        JsonNode data = readData(mockMvc.perform(post("/api/auth/sms/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", mobile,
                                "smsCode", code,
                                "realName", realName,
                                "gender", gender,
                                "formerUnit", formerUnit,
                                "rankLevel", rankLevel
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

    private String loginAndGetToken(String identity, String password) throws Exception {
        JsonNode data = readData(mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", identity,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        return data.get("token").asText();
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
}
