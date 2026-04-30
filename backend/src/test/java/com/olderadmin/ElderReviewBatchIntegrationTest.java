package com.olderadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.model.OperationLog;
import com.olderadmin.repository.OperationLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ElderReviewBatchIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OperationLogRepository operationLogRepository;

    @Test
    void batchReviewFilterAndExportFlowWorkAsExpected() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");

        long firstPendingId = registerElder(uniquePhone(), "Batch Filter One", "MALE", "Filter Unit", "Level Filter");
        long secondPendingId = registerElder(uniquePhone(), "Batch Filter Two", "FEMALE", "Filter Unit", "Level Filter");
        long thirdPendingId = registerElder(uniquePhone(), "Batch Filter Three", "MALE", "Other Unit", "Level Other");

        JsonNode filtered = readData(mockMvc.perform(get("/api/admin/elder-users")
                        .header("Authorization", bearer(adminToken))
                        .param("verifyStatus", "PENDING")
                        .param("formerUnit", "Filter Unit")
                        .param("rankLevel", "Level Filter")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(filtered.get("records").isArray());
        assertEquals(2, filtered.get("records").size());

        JsonNode batchApprove = readData(mockMvc.perform(post("/api/admin/elder-users/batch-approve")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(firstPendingId, secondPendingId),
                                "reason", "Batch approve regression"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(2, batchApprove.get("successCount").asInt());
        assertEquals(0, batchApprove.get("skippedCount").asInt());

        JsonNode batchReject = readData(mockMvc.perform(post("/api/admin/elder-users/batch-reject")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(firstPendingId, thirdPendingId),
                                "reason", "Need manual correction"
                        ))))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(1, batchReject.get("successCount").asInt());
        assertEquals(1, batchReject.get("skippedCount").asInt());

        mockMvc.perform(get("/api/admin/elder-users/export")
                        .header("Authorization", bearer(adminToken))
                        .header("X-Forwarded-For", "198.51.100.10, 10.0.0.1")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "gateway.example.gov.cn")
                        .header("X-Forwarded-Port", "443")
                        .param("keyword", "Batch Filter")
                        .param("formerUnit", "Filter Unit"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));

        OperationLog exportLog = operationLogRepository.findAll().stream()
                .filter(item -> "导出老干部审核".equals(item.getAction()))
                .max(java.util.Comparator.comparing(OperationLog::getId))
                .orElse(null);
        assertNotNull(exportLog);
        assertEquals("198.51.100.10", exportLog.getIp());
        assertTrue(exportLog.getDetail().contains("host=gateway.example.gov.cn"));
        assertTrue(exportLog.getDetail().contains("scheme=https"));
        assertTrue(exportLog.getDetail().contains("port=443"));
        assertTrue(exportLog.getDetail().contains("forwardedFor=198.51.100.10, 10.0.0.1"));

        mockMvc.perform(get("/api/admin/elder-users/{id}", thirdPendingId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/admin/elder-users/{id}/status", thirdPendingId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("accountStatus", "DISABLED"))))
                .andExpect(status().isOk());
    }

    private long registerElder(String mobile, String realName, String gender, String formerUnit, String rankLevel) throws Exception {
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
        return data.get("user").get("userId").asLong();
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
