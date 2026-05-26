package com.olderadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DashboardWorkbenchIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void workbenchShouldRequireLogin() throws Exception {
        mockMvc.perform(get("/api/dashboard/workbench"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void workbenchShouldReturnCoreEntryCards() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");

        MvcResult result = mockMvc.perform(get("/api/dashboard/workbench")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = readData(result);
        assertNotNull(data.get("updatedAt"));
        JsonNode cards = data.get("cards");
        assertNotNull(cards);

        assertCoreCard(cards, "userAudit");
        assertCoreCard(cards, "reservationReview");
        assertCoreCard(cards, "scheduleEdit");
        assertCoreCard(cards, "contentPush");
        assertCoreCard(cards, "bigScreen");
        assertFalse(cards.get("bigScreen").get("targetPath").asText().isBlank());
    }

    private void assertCoreCard(JsonNode cards, String key) {
        JsonNode card = cards.get(key);
        assertNotNull(card, key + " card should exist");
        assertTrue(card.get("primaryValue").asLong() >= 0);
        assertTrue(card.get("secondaryValue").asLong() >= 0);
        assertFalse(card.get("status").asText().isBlank());
        assertFalse(card.get("primaryUnit").asText().isBlank());
        assertFalse(card.get("secondaryLabel").asText().isBlank());
        assertFalse(card.get("targetPath").asText().isBlank());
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
}
