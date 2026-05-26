package com.olderadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.RequestTraceContext;
import com.olderadmin.common.code.ErrorCodes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FacilityResourceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void facilityResourceCrudFlowWorks() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        String roomNo = "A303-" + unique;

        long buildingId = createBuilding(adminToken, "T" + unique, "A座测试楼栋" + unique, 1);

        MvcResult venueResult = mockMvc.perform(post("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 3),
                                Map.entry("floorLabel", "3层"),
                                Map.entry("roomNo", roomNo),
                                Map.entry("doorplateNo", roomNo),
                                Map.entry("name", "舞蹈教室" + unique),
                                Map.entry("type", "MULTI_ROOM"),
                                Map.entry("capacity", 60),
                                Map.entry("location", "东侧活动区"),
                                Map.entry("openTime", "08:00"),
                                Map.entry("closeTime", "18:00"),
                                Map.entry("supportsRecurring", 1)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode venue = readData(venueResult);
        assertSuccessEnvelope(venueResult);
        long venueId = venue.get("id").asLong();
        assertEquals(3, venue.get("floorNo").asInt());

        MvcResult equipmentResult = mockMvc.perform(post("/api/admin/equipment-catalog")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "equipmentCode", "PINGPONG_" + unique,
                                "equipmentName", "乒乓球台" + unique,
                                "equipmentCategory", "SPORTS",
                                "unitName", "台",
                                "reservableFlag", 1,
                                "conflictFlag", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode equipment = readData(equipmentResult);
        assertSuccessEnvelope(equipmentResult);
        long equipmentId = equipment.get("id").asLong();

        MvcResult venueEquipmentResult = mockMvc.perform(put("/api/admin/venues/{venueId}/equipment", venueId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of(
                                        "equipmentId", equipmentId,
                                        "quantityTotal", 2,
                                        "quantityAvailable", 2,
                                        "reservableFlag", 1,
                                        "conflictFlag", 1,
                                        "status", 1,
                                        "remark", "中文测试配置"
                                ))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode venueEquipment = readData(venueEquipmentResult);
        assertSuccessEnvelope(venueEquipmentResult);
        assertTrue(venueEquipment.isArray());
        Optional<JsonNode> matchedEquipment = findEquipmentById(venueEquipment, equipmentId);
        assertTrue(matchedEquipment.isPresent());
        assertEquals(2, matchedEquipment.get().get("quantityTotal").asInt());

        MvcResult venueListResult = mockMvc.perform(get("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .param("keyword", unique)
                        .param("page", "1")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode venueList = readData(venueListResult);
        assertSuccessEnvelope(venueListResult);
        assertTrue(venueList.get("records").size() >= 1);
        assertEquals(20, venueList.get("pageSize").asInt());
        assertEquals(20, venueList.get("size").asInt());

        Optional<JsonNode> matchedVenue = findVenueByRoomNo(venueList.get("records"), roomNo);
        assertTrue(matchedVenue.isPresent());
        assertTrue(matchedVenue.get().get("equipmentSummary").asText().contains("乒乓球台" + unique));
    }

    @Test
    void facilityCreateApisShouldSupportXRequestIdIdempotency() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();

        String buildingRequestId = "building-create-" + unique;
        MvcResult buildingFirst = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, buildingRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "I" + unique,
                                "buildingName", "幂等楼栋" + unique,
                                "campusCode", "MAIN",
                                "address", "综合楼东侧",
                                "floorCount", 8,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(buildingFirst);
        long buildingId = readData(buildingFirst).get("id").asLong();

        MvcResult buildingSecond = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, buildingRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "I" + unique,
                                "buildingName", "幂等楼栋" + unique,
                                "campusCode", "MAIN",
                                "address", "综合楼东侧",
                                "floorCount", 8,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(buildingSecond);
        assertEquals(buildingId, readData(buildingSecond).get("id").asLong());

        String venueRequestId = "venue-create-" + unique;
        MvcResult venueFirst = mockMvc.perform(post("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, venueRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 5),
                                Map.entry("floorLabel", "5层"),
                                Map.entry("roomNo", "C501-" + unique),
                                Map.entry("doorplateNo", "C501-" + unique),
                                Map.entry("name", "幂等活动室" + unique),
                                Map.entry("type", "LECTURE"),
                                Map.entry("capacity", 80),
                                Map.entry("location", "西区五层"),
                                Map.entry("openTime", "08:00"),
                                Map.entry("closeTime", "21:00"),
                                Map.entry("supportsRecurring", 1)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(venueFirst);
        long venueId = readData(venueFirst).get("id").asLong();

        MvcResult venueSecond = mockMvc.perform(post("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, venueRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 5),
                                Map.entry("floorLabel", "5层"),
                                Map.entry("roomNo", "C501-" + unique),
                                Map.entry("doorplateNo", "C501-" + unique),
                                Map.entry("name", "幂等活动室" + unique),
                                Map.entry("type", "LECTURE"),
                                Map.entry("capacity", 80),
                                Map.entry("location", "西区五层"),
                                Map.entry("openTime", "08:00"),
                                Map.entry("closeTime", "21:00"),
                                Map.entry("supportsRecurring", 1)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(venueSecond);
        assertEquals(venueId, readData(venueSecond).get("id").asLong());

        String equipmentRequestId = "equipment-create-" + unique;
        MvcResult equipmentFirst = mockMvc.perform(post("/api/admin/equipment-catalog")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, equipmentRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "equipmentCode", "EQID_" + unique,
                                "equipmentName", "幂等设备" + unique,
                                "equipmentCategory", "SPORTS",
                                "unitName", "套",
                                "reservableFlag", 1,
                                "conflictFlag", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(equipmentFirst);
        long equipmentId = readData(equipmentFirst).get("id").asLong();

        MvcResult equipmentSecond = mockMvc.perform(post("/api/admin/equipment-catalog")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, equipmentRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "equipmentCode", "EQID_" + unique,
                                "equipmentName", "幂等设备" + unique,
                                "equipmentCategory", "SPORTS",
                                "unitName", "套",
                                "reservableFlag", 1,
                                "conflictFlag", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(equipmentSecond);
        assertEquals(equipmentId, readData(equipmentSecond).get("id").asLong());
    }

    @Test
    void reusingSameXRequestIdWithDifferentPayloadShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        String requestId = "building-conflict-" + unique;

        mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "K" + unique,
                                "buildingName", "首个请求楼栋" + unique
                        ))))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "L" + unique,
                                "buildingName", "复用请求号楼栋" + unique
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.RESOURCE_CONFLICT, "X-Request-Id 已被其他请求占用，请更换后重试");
    }

    @Test
    void protectedApiWithoutTokenReturnsUnifiedUnauthorizedResponse() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/buildings"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        JsonNode root = readRoot(result);
        assertFalse(root.get("success").asBoolean());
        assertEquals(ErrorCodes.UNAUTHORIZED, root.get("code").asText());
        assertEquals("未登录或登录已失效", root.get("message").asText());
        assertFalse(root.get("requestId").asText().isBlank());
        assertEquals(root.get("requestId").asText(), result.getResponse().getHeader(RequestTraceContext.REQUEST_ID_HEADER));
        assertFalse(root.get("timestamp").asText().isBlank());
    }

    @Test
    void logoutShouldBlacklistCurrentAccessTokenImmediately() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", "admin",
                                "password", "Admin@123456"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(loginResult);
        JsonNode loginData = readData(loginResult);
        String accessToken = loginData.get("token").asText();
        String refreshToken = loginData.get("refreshToken").asText();

        mockMvc.perform(get("/api/admin/buildings")
                        .header("Authorization", bearer(accessToken)))
                .andExpect(status().isOk());

        MvcResult logoutResult = mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", bearer(accessToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", refreshToken
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(logoutResult);

        MvcResult result = mockMvc.perform(get("/api/admin/buildings")
                        .header("Authorization", bearer(accessToken)))
                .andExpect(status().isUnauthorized())
                .andReturn();

        JsonNode root = readRoot(result);
        assertFalse(root.get("success").asBoolean());
        assertEquals(ErrorCodes.UNAUTHORIZED, root.get("code").asText());
    }

    @Test
    void validationExceptionReturnsUnifiedFailureResponse() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");

        MvcResult result = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingName", "缺少编码楼栋"
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode root = readRoot(result);
        assertFalse(root.get("success").asBoolean());
        assertEquals(ErrorCodes.INVALID_PARAM, root.get("code").asText());
        assertEquals("楼栋编码不能为空", root.get("message").asText());
        assertFalse(root.get("requestId").asText().isBlank());
        assertEquals(root.get("requestId").asText(), result.getResponse().getHeader(RequestTraceContext.REQUEST_ID_HEADER));
        assertFalse(root.get("timestamp").asText().isBlank());
    }

    @Test
    void duplicateBuildingCodeReturnsFacilityConflictCode() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        String buildingCode = "B" + unique;
        createBuilding(adminToken, buildingCode, "A座冲突楼栋" + unique, 1);

        MvcResult result = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", buildingCode,
                                "buildingName", "重复编码楼栋" + unique
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_BUILDING_CODE_DUPLICATED, "楼栋编码已存在");
    }

    @Test
    void updateBuildingWithDuplicateCodeShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long leftId = createBuilding(adminToken, "U" + unique, "左侧楼栋" + unique, 1);
        long rightId = createBuilding(adminToken, "W" + unique, "右侧楼栋" + unique, 1);

        MvcResult result = mockMvc.perform(put("/api/admin/buildings/{id}", rightId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "U" + unique,
                                "buildingName", "尝试重复编码楼栋" + unique
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_BUILDING_CODE_DUPLICATED, "楼栋编码已存在");
    }

    @Test
    void updatingBuildingShouldSyncVenueBuildingInfo() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "S" + unique, "同步前楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "同步测试教室" + unique);

        MvcResult updateResult = mockMvc.perform(put("/api/admin/buildings/{id}", buildingId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "SYNC" + unique,
                                "buildingName", "同步后楼栋" + unique,
                                "campusCode", "MAIN",
                                "address", "南侧连廊",
                                "floorCount", 9,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(updateResult);

        MvcResult venueListResult = mockMvc.perform(get("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .param("keyword", unique)
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(venueListResult);
        JsonNode records = readData(venueListResult).get("records");
        Optional<JsonNode> matchedVenue = findVenueById(records, venueId);
        assertTrue(matchedVenue.isPresent());
        assertEquals("SYNC" + unique, matchedVenue.get().get("buildingCode").asText());
        assertEquals("同步后楼栋" + unique, matchedVenue.get().get("buildingName").asText());
    }

    @Test
    void deleteBuildingWithVenueShouldBeBlocked() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "H" + unique, "A座待删楼栋" + unique, 1);
        createVenue(adminToken, buildingId, unique, "综合活动室" + unique);

        MvcResult result = mockMvc.perform(delete("/api/admin/buildings/{id}", buildingId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_BUILDING_HAS_VENUES, "楼栋下仍存在房间，不可删除");
    }

    @Test
    void invalidBuildingStatusShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");

        MvcResult result = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "BADSTATUS",
                                "buildingName", "非法状态楼栋",
                                "status", 2
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.INVALID_PARAM, "楼栋状态不合法");
    }

    @Test
    void createVenueUnderDisabledBuildingShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "D" + unique, "停用楼栋" + unique, 0);

        MvcResult result = mockMvc.perform(post("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 2),
                                Map.entry("roomNo", "B201-" + unique),
                                Map.entry("doorplateNo", "B201-" + unique),
                                Map.entry("name", "停用楼栋场地" + unique),
                                Map.entry("type", "LECTURE"),
                                Map.entry("capacity", 30)
                        ))))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_BUILDING_DISABLED, "所属楼栋已停用");
    }

    @Test
    void operatorShouldBeForbiddenToCreateBuilding() throws Exception {
        String operatorToken = loginAndGetToken("operator", "Admin@123456");
        String unique = uniqueKey();

        MvcResult result = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "OP" + unique,
                                "buildingName", "操作员尝试新增楼栋" + unique
                        ))))
                .andExpect(status().isForbidden())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FORBIDDEN, "无权限访问");
    }

    @Test
    void operatorShouldBeAllowedToCreateVenue() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String operatorToken = loginAndGetToken("operator", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "OPV" + unique, "操作员楼栋" + unique, 1);

        MvcResult result = mockMvc.perform(post("/api/venues")
                        .header("Authorization", bearer(operatorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 2),
                                Map.entry("floorLabel", "2层"),
                                Map.entry("roomNo", "B201-" + unique),
                                Map.entry("doorplateNo", "B201-" + unique),
                                Map.entry("name", "操作员创建场地" + unique),
                                Map.entry("type", "LECTURE"),
                                Map.entry("capacity", 40)
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        assertSuccessEnvelope(result);
        assertEquals("操作员创建场地" + unique, readData(result).get("name").asText());
    }

    @Test
    void updateVenueWithDuplicateRoomCodeShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "RM" + unique, "房间编码楼栋" + unique, 1);
        long leftVenueId = createVenue(adminToken, buildingId, unique + "A", "左侧教室" + unique);
        long rightVenueId = createVenue(adminToken, buildingId, unique + "B", "右侧教室" + unique);

        MvcResult leftVenueResult = mockMvc.perform(get("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .param("keyword", unique + "A")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        String duplicatedRoomCode = findVenueById(readData(leftVenueResult).get("records"), leftVenueId)
                .orElseThrow()
                .get("roomCode")
                .asText();

        MvcResult result = mockMvc.perform(put("/api/venues/{id}", rightVenueId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 3),
                                Map.entry("floorLabel", "3层"),
                                Map.entry("roomNo", "A303-" + unique + "B"),
                                Map.entry("roomCode", duplicatedRoomCode),
                                Map.entry("doorplateNo", "A303-" + unique + "B"),
                                Map.entry("name", "尝试重复编码教室" + unique),
                                Map.entry("type", "MULTI_ROOM"),
                                Map.entry("capacity", 60),
                                Map.entry("supportsRecurring", 1)
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_ROOM_CODE_DUPLICATED, "房间编码已存在");
    }

    @Test
    void venueDurationRangeInvalidShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "DR" + unique, "时长楼栋" + unique, 1);

        MvcResult result = mockMvc.perform(post("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 2),
                                Map.entry("roomNo", "D201-" + unique),
                                Map.entry("doorplateNo", "D201-" + unique),
                                Map.entry("name", "时长非法场地" + unique),
                                Map.entry("type", "LECTURE"),
                                Map.entry("capacity", 30),
                                Map.entry("minBookingMinutes", 120),
                                Map.entry("maxBookingMinutes", 60)
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.INVALID_PARAM, "最短预约时长不能大于最长预约时长");
    }

    @Test
    void duplicateEquipmentCodeReturnsFacilityConflictCode() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        String equipmentCode = "BALL_" + unique;
        createEquipment(adminToken, equipmentCode, "羽毛球" + unique);

        MvcResult result = mockMvc.perform(post("/api/admin/equipment-catalog")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "equipmentCode", equipmentCode,
                                "equipmentName", "重复设备" + unique,
                                "equipmentCategory", "SPORTS"
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_EQUIPMENT_CODE_DUPLICATED, "设备编码已存在");
    }

    @Test
    void updateEquipmentWithDuplicateCodeShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long leftEquipmentId = createEquipment(adminToken, "LEFT_" + unique, "左设备" + unique);
        long rightEquipmentId = createEquipment(adminToken, "RIGHT_" + unique, "右设备" + unique);

        MvcResult result = mockMvc.perform(put("/api/admin/equipment-catalog/{id}", rightEquipmentId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "equipmentCode", "LEFT_" + unique,
                                "equipmentName", "尝试重复编码设备" + unique,
                                "equipmentCategory", "SPORTS"
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_EQUIPMENT_CODE_DUPLICATED, "设备编码已存在");
    }

    @Test
    void deleteEquipmentReferencedByVenueShouldBeBlocked() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "ER" + unique, "设备引用楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "设备引用教室" + unique);
        long equipmentId = createEquipment(adminToken, "DEL_" + unique, "待删设备" + unique);

        mockMvc.perform(put("/api/admin/venues/{venueId}/equipment", venueId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of(
                                        "equipmentId", equipmentId,
                                        "quantityTotal", 1,
                                        "quantityAvailable", 1
                                ))
                        ))))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(delete("/api/admin/equipment-catalog/{id}", equipmentId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_EQUIPMENT_REFERENCED, "该设备已被房间引用，不可删除");
    }

    @Test
    void venueEquipmentDuplicateItemsShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "E" + unique, "设备楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "器械室" + unique);
        long equipmentId = createEquipment(adminToken, "EQ_" + unique, "哑铃" + unique);

        MvcResult result = mockMvc.perform(put("/api/admin/venues/{venueId}/equipment", venueId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(
                                        Map.of("equipmentId", equipmentId, "quantityTotal", 1, "quantityAvailable", 1),
                                        Map.of("equipmentId", equipmentId, "quantityTotal", 2, "quantityAvailable", 2)
                                )
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_VENUE_EQUIPMENT_DUPLICATED, "设备配置存在重复项");
    }

    @Test
    void venueEquipmentInvalidQuantityShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "Q" + unique, "数量楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "健身室" + unique);
        long equipmentId = createEquipment(adminToken, "NUM_" + unique, "跑步机" + unique);

        MvcResult result = mockMvc.perform(put("/api/admin/venues/{venueId}/equipment", venueId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of(
                                        "equipmentId", equipmentId,
                                        "quantityTotal", 1,
                                        "quantityAvailable", 2
                                ))
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_VENUE_EQUIPMENT_INVALID_QUANTITY, "可用数量不能大于总数量");
    }

    @Test
    void venueEquipmentWithUnknownEquipmentShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        long buildingId = createBuilding(adminToken, "UNK" + unique, "未知设备楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "未知设备教室" + unique);

        MvcResult result = mockMvc.perform(put("/api/admin/venues/{venueId}/equipment", venueId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of(
                                        "equipmentId", 99999999L,
                                        "quantityTotal", 1,
                                        "quantityAvailable", 1
                                ))
                        ))))
                .andExpect(status().isNotFound())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_EQUIPMENT_NOT_FOUND, "设备不存在");
    }

    @Test
    void deleteVenueReferencedByActivityShouldBeBlocked() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        LocalDateTime startTime = LocalDateTime.now().plusDays(5).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, "V" + unique, "编排楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "排课教室" + unique);
        long templateId = createTemplate(adminToken, unique);

        mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "设施删除占用测试" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("instructorName", "李老师" + unique),
                                Map.entry("organizerName", "管理员" + unique),
                                Map.entry("capacityTotal", 20),
                                Map.entry("allowWaiting", 1),
                                Map.entry("bookingOpenMinutesBefore", 10080),
                                Map.entry("bookingCloseMinutesBefore", 0),
                                Map.entry("cancelDeadlineMinutesBefore", 0),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "facility-delete-" + unique)
                        ))))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(delete("/api/venues/{id}", venueId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_VENUE_IN_USE, "房间已被活动计划引用，不可删除");
    }

    @Test
    void createVenueBlockShouldSucceedAndHonorClientRequestId() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        LocalDateTime startTime = LocalDateTime.now().plusDays(7).withHour(14).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(3);
        long buildingId = createBuilding(adminToken, "Z" + unique, "封场楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "封场活动室" + unique);

        String clientRequestId = "vb-" + unique;
        MvcResult firstResult = mockMvc.perform(post("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", venueId,
                                "blockType", "MAINTENANCE",
                                "blockName", "地板维护" + unique,
                                "startTime", startTime.toString(),
                                "endTime", endTime.toString(),
                                "reason", "中文封场测试",
                                "clientRequestId", clientRequestId
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstResult);
        JsonNode firstData = readData(firstResult);
        long blockId = firstData.get("id").asLong();
        assertEquals("MAINTENANCE", firstData.get("blockType").asText());

        MvcResult secondResult = mockMvc.perform(post("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", venueId,
                                "blockType", "MAINTENANCE",
                                "blockName", "地板维护" + unique,
                                "startTime", startTime.toString(),
                                "endTime", endTime.toString(),
                                "reason", "中文封场测试",
                                "clientRequestId", clientRequestId
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(secondResult);
        JsonNode secondData = readData(secondResult);
        assertEquals(blockId, secondData.get("id").asLong());
    }

    @Test
    void createVenueBlockConflictWithOccurrenceShouldReturnConflictDetail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        LocalDateTime startTime = LocalDateTime.now().plusDays(6).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);
        long buildingId = createBuilding(adminToken, "Y" + unique, "封场冲突楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "冲突教室" + unique);
        long templateId = createTemplate(adminToken, unique);

        mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "封场冲突课程" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("instructorName", "赵老师" + unique),
                                Map.entry("organizerName", "管理员" + unique),
                                Map.entry("capacityTotal", 20),
                                Map.entry("allowWaiting", 1),
                                Map.entry("bookingOpenMinutesBefore", 10080),
                                Map.entry("bookingCloseMinutesBefore", 0),
                                Map.entry("cancelDeadlineMinutesBefore", 0),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "venue-block-occ-" + unique)
                        ))))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(post("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", venueId,
                                "blockType", "GOVERNMENT_USE",
                                "blockName", "政府会议占用" + unique,
                                "startTime", startTime.plusMinutes(30).toString(),
                                "endTime", endTime.plusMinutes(30).toString(),
                                "reason", "需要临时占用场地"
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        JsonNode root = readRoot(result);
        assertFalse(root.get("success").asBoolean());
        assertEquals(ErrorCodes.FACILITY_VENUE_TIME_BLOCK_CONFLICT, root.get("code").asText());
        JsonNode data = root.get("data");
        assertNotNull(data);
        assertTrue(data.get("conflictCount").asInt() >= 1);
        assertEquals("OCCURRENCE", data.get("conflicts").get(0).get("conflictType").asText());
        assertTrue(data.get("conflicts").get(0).get("suggestion").asText().contains("改期"));
    }

    @Test
    void createVenueBlockConflictWithExistingBlockShouldReturnConflictDetail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        LocalDateTime startTime = LocalDateTime.now().plusDays(8).withHour(10).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);
        long buildingId = createBuilding(adminToken, "BK" + unique, "封场重叠楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "封场重叠教室" + unique);

        mockMvc.perform(post("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", venueId,
                                "blockType", "MAINTENANCE",
                                "blockName", "首次封场" + unique,
                                "startTime", startTime.toString(),
                                "endTime", endTime.toString(),
                                "reason", "首次维护"
                        ))))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(post("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", venueId,
                                "blockType", "GOVERNMENT_USE",
                                "blockName", "二次封场" + unique,
                                "startTime", startTime.plusMinutes(30).toString(),
                                "endTime", endTime.plusHours(1).toString(),
                                "reason", "二次占用"
                        ))))
                .andExpect(status().isConflict())
                .andReturn();

        JsonNode root = readRoot(result);
        assertFalse(root.get("success").asBoolean());
        assertEquals(ErrorCodes.FACILITY_VENUE_TIME_BLOCK_CONFLICT, root.get("code").asText());
        JsonNode data = root.get("data");
        assertNotNull(data);
        assertTrue(data.get("conflicts").isArray());
        assertEquals("BLOCK", data.get("conflicts").get(0).get("conflictType").asText());
        assertTrue(data.get("conflicts").get(0).get("suggestion").asText().contains("处理已有封场"));
    }

    @Test
    void listVenueBlocksShouldSupportFilters() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        LocalDateTime firstStart = LocalDateTime.now().plusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime firstEnd = firstStart.plusHours(2);
        LocalDateTime secondStart = firstStart.plusDays(1);
        LocalDateTime secondEnd = secondStart.plusHours(3);
        long buildingId = createBuilding(adminToken, "LB" + unique, "封场查询楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "封场查询教室" + unique);

        mockMvc.perform(post("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", venueId,
                                "blockType", "MAINTENANCE",
                                "blockName", "地板保养" + unique,
                                "startTime", firstStart.toString(),
                                "endTime", firstEnd.toString(),
                                "reason", "首次维护"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", venueId,
                                "blockType", "GOVERNMENT_USE",
                                "blockName", "政府活动占用" + unique,
                                "startTime", secondStart.toString(),
                                "endTime", secondEnd.toString(),
                                "reason", "外部临时会议"
                        ))))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .param("venueId", String.valueOf(venueId))
                        .param("blockType", "MAINTENANCE")
                        .param("keyword", "地板保养" + unique)
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();

        assertSuccessEnvelope(result);
        JsonNode data = readData(result);
        assertEquals(1, data.get("records").size());
        assertEquals("MAINTENANCE", data.get("records").get(0).get("blockType").asText());
        assertEquals("地板保养" + unique, data.get("records").get(0).get("blockName").asText());
    }

    @Test
    void cancelVenueBlockShouldMakeTimeSlotSchedulableAgain() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        LocalDateTime startTime = LocalDateTime.now().plusDays(11).withHour(14).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);
        long buildingId = createBuilding(adminToken, "CB" + unique, "封场取消楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "封场取消教室" + unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult createResult = mockMvc.perform(post("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "venueId", venueId,
                                "blockType", "MAINTENANCE",
                                "blockName", "需取消封场" + unique,
                                "startTime", startTime.toString(),
                                "endTime", endTime.toString(),
                                "reason", "灯光检修"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long blockId = readData(createResult).get("id").asLong();

        MvcResult cancelResult = mockMvc.perform(patch("/api/admin/venue-blocks/{id}/cancel", blockId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reason", "维护延期，先恢复开放"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(cancelResult);
        JsonNode cancelled = readData(cancelResult);
        assertEquals(0, cancelled.get("status").asInt());
        assertEquals("维护延期，先恢复开放", cancelled.get("cancelReason").asText());

        MvcResult listResult = mockMvc.perform(get("/api/admin/venue-blocks")
                        .header("Authorization", bearer(adminToken))
                        .param("venueId", String.valueOf(venueId))
                        .param("status", "0")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(listResult);
        assertTrue(readData(listResult).get("records").size() >= 1);

        MvcResult scheduleResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "封场取消后编排" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("instructorName", "王老师" + unique),
                                Map.entry("organizerName", "管理员" + unique),
                                Map.entry("capacityTotal", 18),
                                Map.entry("allowWaiting", 1),
                                Map.entry("bookingOpenMinutesBefore", 10080),
                                Map.entry("bookingCloseMinutesBefore", 0),
                                Map.entry("cancelDeadlineMinutesBefore", 0),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "block-cancel-plan-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(scheduleResult);
        assertEquals(1, readData(scheduleResult).get("generatedCount").asInt());
    }

    @Test
    void cancelMissingVenueBlockShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");

        MvcResult result = mockMvc.perform(patch("/api/admin/venue-blocks/{id}/cancel", 99999999L)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reason", "不存在的记录"
                        ))))
                .andExpect(status().isNotFound())
                .andReturn();

        assertFailureEnvelope(result, ErrorCodes.FACILITY_VENUE_BLOCK_NOT_FOUND, "封场记录不存在");
    }

    @Test
    void venueTypeReferencedByRoomCannotBeDeletedOrIdentifierChanged() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        String itemCode = "VT_" + unique;
        String itemName = "测试房间类型" + unique;
        String itemValue = "vt_" + unique.toLowerCase();

        long dictionaryId = createVenueType(adminToken, itemCode, itemName, itemValue, 1);
        long buildingId = createBuilding(adminToken, "TV" + unique, "类型保护楼栋" + unique, 1);
        long venueId = createVenue(adminToken, buildingId, unique, "类型保护教室" + unique, itemCode);

        MvcResult deleteResult = mockMvc.perform(delete("/api/dictionaries/{id}", dictionaryId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(deleteResult, ErrorCodes.BAD_REQUEST, "该房间类型已有房间使用，不能删除；如不再新增使用，请改为停用");

        MvcResult renameResult = mockMvc.perform(put("/api/dictionaries/{id}", dictionaryId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeCode", "VENUE_TYPE",
                                "itemCode", itemCode,
                                "itemName", itemName + "改名",
                                "itemValue", itemValue,
                                "sortNo", 30,
                                "status", 1,
                                "remark", "尝试改名"
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(renameResult, ErrorCodes.BAD_REQUEST, "该房间类型已有房间使用，不能修改类型编码、名称或取值；可调整排序、状态或备注");

        MvcResult disableResult = mockMvc.perform(put("/api/dictionaries/{id}", dictionaryId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeCode", "VENUE_TYPE",
                                "itemCode", itemCode,
                                "itemName", itemName,
                                "itemValue", itemValue,
                                "sortNo", 31,
                                "status", 0,
                                "remark", "不再新增使用"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(disableResult);
        JsonNode disabled = readData(disableResult);
        assertEquals(0, disabled.get("status").asInt());

        mockMvc.perform(delete("/api/venues/{id}", venueId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/dictionaries/{id}", dictionaryId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
    }

    @Test
    void venueTypeDictionaryShouldRejectDuplicateCodeNameOrValue() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = uniqueKey();
        String itemCode = "DUP_" + unique;
        String itemName = "重复类型" + unique;
        String itemValue = "dup_" + unique.toLowerCase();

        long dictionaryId = createVenueType(adminToken, itemCode, itemName, itemValue, 1);

        MvcResult duplicateNameResult = mockMvc.perform(post("/api/dictionaries")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeCode", "VENUE_TYPE",
                                "itemCode", "DUP_NAME_" + unique,
                                "itemName", itemName,
                                "itemValue", "dup_name_" + unique.toLowerCase(),
                                "sortNo", 33,
                                "status", 1,
                                "remark", "重复名称"
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(duplicateNameResult, ErrorCodes.BAD_REQUEST, "同一字典类型下，编码、名称或取值不能重复");

        MvcResult duplicateCodeResult = mockMvc.perform(post("/api/dictionaries")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeCode", "VENUE_TYPE",
                                "itemCode", itemCode,
                                "itemName", "重复编码类型" + unique,
                                "itemValue", "dup_code_" + unique.toLowerCase(),
                                "sortNo", 34,
                                "status", 1,
                                "remark", "重复编码"
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(duplicateCodeResult, ErrorCodes.BAD_REQUEST, "同一字典类型下，编码、名称或取值不能重复");

        MvcResult duplicateValueResult = mockMvc.perform(post("/api/dictionaries")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeCode", "VENUE_TYPE",
                                "itemCode", "DUP_VALUE_" + unique,
                                "itemName", "重复取值类型" + unique,
                                "itemValue", itemValue,
                                "sortNo", 35,
                                "status", 1,
                                "remark", "重复取值"
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(duplicateValueResult, ErrorCodes.BAD_REQUEST, "同一字典类型下，编码、名称或取值不能重复");

        mockMvc.perform(delete("/api/dictionaries/{id}", dictionaryId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
    }

    private Optional<JsonNode> findVenueByRoomNo(JsonNode records, String roomNo) {
        if (records == null || !records.isArray()) {
            return Optional.empty();
        }
        for (JsonNode record : records) {
            if (roomNo.equals(record.path("roomNo").asText())) {
                return Optional.of(record);
            }
        }
        return Optional.empty();
    }

    private Optional<JsonNode> findVenueById(JsonNode records, long venueId) {
        if (records == null || !records.isArray()) {
            return Optional.empty();
        }
        for (JsonNode record : records) {
            if (venueId == record.path("id").asLong()) {
                return Optional.of(record);
            }
        }
        return Optional.empty();
    }

    private Optional<JsonNode> findEquipmentById(JsonNode records, long equipmentId) {
        if (records == null || !records.isArray()) {
            return Optional.empty();
        }
        for (JsonNode record : records) {
            if (equipmentId == record.path("equipmentId").asLong()) {
                return Optional.of(record);
            }
        }
        return Optional.empty();
    }

    private long createBuilding(String adminToken, String buildingCode, String buildingName, int statusValue) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", buildingCode,
                                "buildingName", buildingName,
                                "campusCode", "MAIN",
                                "address", "活动中心东侧",
                                "floorCount", 6,
                                "status", statusValue
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        return readData(result).get("id").asLong();
    }

    private long createVenue(String adminToken, long buildingId, String unique, String venueName) throws Exception {
        return createVenue(adminToken, buildingId, unique, venueName, "MULTI_ROOM");
    }

    private long createVenue(String adminToken, long buildingId, String unique, String venueName, String venueType) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 3),
                                Map.entry("floorLabel", "3层"),
                                Map.entry("roomNo", "A303-" + unique),
                                Map.entry("doorplateNo", "A303-" + unique),
                                Map.entry("name", venueName),
                                Map.entry("type", venueType),
                                Map.entry("capacity", 60),
                                Map.entry("location", "东侧活动区"),
                                Map.entry("openTime", "08:00"),
                                Map.entry("closeTime", "18:00"),
                                Map.entry("supportsRecurring", 1)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        return readData(result).get("id").asLong();
    }

    private long createVenueType(String adminToken, String itemCode, String itemName, String itemValue, int sortNo) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/dictionaries")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "typeCode", "VENUE_TYPE",
                                "itemCode", itemCode,
                                "itemName", itemName,
                                "itemValue", itemValue,
                                "sortNo", sortNo,
                                "status", 1,
                                "remark", "测试类型"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        return readData(result).get("id").asLong();
    }

    private long createEquipment(String adminToken, String equipmentCode, String equipmentName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/equipment-catalog")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "equipmentCode", equipmentCode,
                                "equipmentName", equipmentName,
                                "equipmentCategory", "SPORTS",
                                "unitName", "台",
                                "reservableFlag", 1,
                                "conflictFlag", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        return readData(result).get("id").asLong();
    }

    private long createTemplate(String adminToken, String unique) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/activity-templates")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "templateCode", "TMP" + unique,
                                "name", "设施模板" + unique,
                                "category", "SPORT",
                                "defaultCapacity", 20,
                                "defaultDurationMinutes", 120,
                                "allowWaiting", 1,
                                "bookingOpenMinutesBefore", 10080,
                                "bookingCloseMinutesBefore", 0,
                                "cancelDeadlineMinutesBefore", 0,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        return readData(result).get("id").asLong();
    }

    private String loginAndGetToken(String identity, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/password/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identity", identity,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        JsonNode data = readData(result);
        return data.get("token").asText();
    }

    private JsonNode readData(MvcResult result) throws Exception {
        return readRoot(result).get("data");
    }

    private JsonNode readRoot(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }

    private void assertSuccessEnvelope(MvcResult result) throws Exception {
        JsonNode root = readRoot(result);
        assertTrue(root.get("success").asBoolean());
        assertEquals(ErrorCodes.SUCCESS, root.get("code").asText());
        assertFalse(root.get("requestId").asText().isBlank());
        assertEquals(root.get("requestId").asText(), result.getResponse().getHeader(RequestTraceContext.REQUEST_ID_HEADER));
        assertFalse(root.get("timestamp").asText().isBlank());
    }

    private void assertFailureEnvelope(MvcResult result, String code, String message) throws Exception {
        JsonNode root = readRoot(result);
        assertFalse(root.get("success").asBoolean());
        assertEquals(code, root.get("code").asText());
        assertEquals(message, root.get("message").asText());
        assertFalse(root.get("requestId").asText().isBlank());
        assertEquals(root.get("requestId").asText(), result.getResponse().getHeader(RequestTraceContext.REQUEST_ID_HEADER));
        assertFalse(root.get("timestamp").asText().isBlank());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String uniqueKey() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
