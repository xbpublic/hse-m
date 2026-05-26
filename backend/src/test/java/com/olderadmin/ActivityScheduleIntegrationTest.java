package com.olderadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.RequestTraceContext;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.repository.QrCodeTicketRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
class ActivityScheduleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private QrCodeTicketRepository qrCodeTicketRepository;

    @Test
    void adminSchedulingAndElderBookingFlowWork() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(3).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult oneOffPlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "舞蹈课" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("instructorName", "张老师" + unique),
                                Map.entry("organizerName", "王老师" + unique),
                                Map.entry("capacityTotal", 12),
                                Map.entry("allowWaiting", 1),
                                Map.entry("bookingOpenMinutesBefore", 43200),
                                Map.entry("bookingCloseMinutesBefore", 0),
                                Map.entry("cancelDeadlineMinutesBefore", 0),
                                Map.entry("notice", "请提前十分钟到场"),
                                Map.entry("remark", "核心链路中文联调"),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "ad-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode oneOffPlan = readData(oneOffPlanResult);
        assertSuccessEnvelope(oneOffPlanResult);
        assertEquals(1, oneOffPlan.get("generatedCount").asInt());
        long occurrenceId = oneOffPlan.get("occurrenceIds").get(0).asLong();

        MvcResult timetableResult = mockMvc.perform(get("/api/admin/activity-occurrences/timetable/week")
                        .header("Authorization", bearer(adminToken))
                        .param("weekStart", mondayOf(startTime.toLocalDate())))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode timetable = readData(timetableResult);
        assertSuccessEnvelope(timetableResult);
        assertTrue(timetable.get("venues").isArray());
        assertTrue(timetable.toString().contains("舞蹈课" + unique));

        String elderMobile = uniquePhone();
        String elderToken = registerApprovedElderAndGetToken(adminToken, elderMobile, "测试老干部");
        MvcResult profileResult = mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode profile = readData(profileResult);
        assertSuccessEnvelope(profileResult);
        long elderId = profile.get("id").asLong();

        mockMvc.perform(patch("/api/admin/elder-users/{id}/approve", elderId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "开通活动预约权限"))))
                .andExpect(status().isOk());

        MvcResult userWeekResult = mockMvc.perform(get("/api/user/activity-occurrences/week")
                        .header("Authorization", bearer(elderToken))
                        .param("weekStart", mondayOf(startTime.toLocalDate()))
                        .param("onlyBookable", "true"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode userWeek = readData(userWeekResult);
        assertSuccessEnvelope(userWeekResult);
        assertTrue(userWeek.toString().contains("舞蹈课" + unique));

        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "eb-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode booking = readData(bookingResult);
        assertSuccessEnvelope(bookingResult);
        assertEquals("BOOKED", booking.get("bookingStatus").asText());
        long bookingId = booking.get("bookingId").asLong();

        MvcResult duplicateBookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "eb-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(duplicateBookingResult);
        assertEquals(bookingId, readData(duplicateBookingResult).get("bookingId").asLong());

        MvcResult myBookingsResult = mockMvc.perform(get("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .param("page", "1")
                        .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode myBookings = readData(myBookingsResult);
        assertSuccessEnvelope(myBookingsResult);
        assertEquals(5, myBookings.get("pageSize").asInt());
        assertEquals(5, myBookings.get("size").asInt());
        assertTrue(myBookings.get("records").toString().contains("舞蹈课" + unique));

        MvcResult bookingDetailResult = mockMvc.perform(get("/api/user/activity-bookings/{id}", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode bookingDetail = readData(bookingDetailResult);
        assertSuccessEnvelope(bookingDetailResult);
        assertEquals("舞蹈课" + unique, bookingDetail.get("occurrenceTitle").asText());
        assertTrue(bookingDetail.get("canCancel").asBoolean());

        MvcResult cancelledResult = mockMvc.perform(patch("/api/user/activity-bookings/{id}/cancel", bookingId)
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reason", "临时有事无法参加",
                                "clientRequestId", "cancel-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode cancelled = readData(cancelledResult);
        assertSuccessEnvelope(cancelledResult);
        assertEquals("CANCELLED", cancelled.get("bookingStatus").asText());

        MvcResult occurrenceDetailResult = mockMvc.perform(get("/api/admin/activity-occurrences/{id}", occurrenceId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode occurrenceDetail = readData(occurrenceDetailResult);
        assertSuccessEnvelope(occurrenceDetailResult);
        assertEquals(0, occurrenceDetail.get("capacityBooked").asInt());
    }

    @Test
    void timetableTemplateSlotShouldDriveRecurringCourseTime() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDate nextMonday = LocalDate.now().plusWeeks(2)
                .minusDays(LocalDate.now().plusWeeks(2).getDayOfWeek().getValue() - 1L);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult timetableResult = mockMvc.perform(post("/api/admin/activity-timetable-templates")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "templateCode", "TT" + unique,
                                "templateName", "标准课表" + unique,
                                "status", "ENABLED",
                                "description", "上午一节、下午一节",
                                "slots", List.of(
                                        Map.of("periodName", "上午", "slotName", "第一节", "startClock", "08:30", "endClock", "09:30", "sortOrder", 1, "status", "ENABLED"),
                                        Map.of("periodName", "下午", "slotName", "第四节", "startClock", "14:30", "endClock", "15:30", "sortOrder", 2, "status", "ENABLED")
                                )
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(timetableResult);
        JsonNode timetable = readData(timetableResult);
        long timetableTemplateId = timetable.get("id").asLong();
        long slotId = timetable.get("slots").get(1).get("id").asLong();

        MvcResult conflictResult = mockMvc.perform(post("/api/admin/activity-plans/conflict-check")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mode", "RECURRING",
                                "templateId", templateId,
                                "title", "书法基础班" + unique,
                                "venueId", venueId,
                                "timetableTemplateId", timetableTemplateId,
                                "timetableSlotId", slotId,
                                "startDate", nextMonday.toString(),
                                "endDate", nextMonday.plusWeeks(2).toString(),
                                "daysOfWeek", List.of(1),
                                "instructorName", "陈老师" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(conflictResult);
        JsonNode conflict = readData(conflictResult);
        assertEquals(3, conflict.get("previewCount").asInt());
        assertTrue(conflict.get("previewItems").get(0).get("startTime").asText().contains("14:30"));

        MvcResult recurringResult = mockMvc.perform(post("/api/admin/activity-plans/recurring")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "书法基础班" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("timetableTemplateId", timetableTemplateId),
                                Map.entry("timetableSlotId", slotId),
                                Map.entry("startDate", nextMonday.toString()),
                                Map.entry("endDate", nextMonday.plusWeeks(2).toString()),
                                Map.entry("daysOfWeek", List.of(1)),
                                Map.entry("capacityTotal", 18),
                                Map.entry("allowWaiting", 1),
                                Map.entry("instructorName", "陈老师" + unique),
                                Map.entry("clientRequestId", "tt-recurring-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(recurringResult);
        JsonNode recurring = readData(recurringResult);
        assertEquals(3, recurring.get("generatedCount").asInt());
        long occurrenceId = recurring.get("occurrenceIds").get(0).asLong();

        MvcResult occurrenceResult = mockMvc.perform(get("/api/admin/activity-occurrences/{id}", occurrenceId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(occurrenceResult);
        JsonNode occurrence = readData(occurrenceResult);
        assertEquals(timetableTemplateId, occurrence.get("timetableTemplateId").asLong());
        assertEquals(slotId, occurrence.get("timetableSlotId").asLong());
        assertEquals("第四节", occurrence.get("timetableSlotName").asText());
        assertTrue(occurrence.get("startTime").asText().contains("14:30"));
        assertTrue(occurrence.get("endTime").asText().contains("15:30"));

        MvcResult boardResult = mockMvc.perform(get("/api/admin/activity-occurrences/timetable/week")
                        .header("Authorization", bearer(adminToken))
                        .param("weekStart", mondayOf(nextMonday))
                        .param("venueId", String.valueOf(venueId)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(boardResult);
        JsonNode board = readData(boardResult);
        assertEquals(1, board.get("venues").size());
        assertTrue(board.toString().contains("第四节"));
        assertTrue(board.toString().contains("RECURRING"));
    }

    @Test
    void publicMiniappOccurrenceAndCourseEnrollmentApisShouldWork() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDate nextMonday = LocalDate.now().plusWeeks(3)
                .minusDays(LocalDate.now().plusWeeks(3).getDayOfWeek().getValue() - 1L);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique, null, "COURSE");

        MvcResult planResult = mockMvc.perform(post("/api/admin/activity-plans/recurring")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "智能手机课" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startDate", nextMonday.toString()),
                                Map.entry("endDate", nextMonday.plusWeeks(1).toString()),
                                Map.entry("startClock", "09:00:00"),
                                Map.entry("endClock", "10:00:00"),
                                Map.entry("daysOfWeek", List.of(1)),
                                Map.entry("capacityTotal", 6),
                                Map.entry("allowWaiting", 0),
                                Map.entry("bookingOpenMinutesBefore", 43200),
                                Map.entry("bookingCloseMinutesBefore", 0),
                                Map.entry("cancelDeadlineMinutesBefore", 0),
                                Map.entry("publishStatus", "PUBLISHED"),
                                Map.entry("clientRequestId", "miniapp-course-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(planResult);
        long planId = readData(planResult).get("planId").asLong();

        MvcResult publicResult = mockMvc.perform(get("/api/public/miniapp/activity-occurrences")
                        .param("startDate", nextMonday.toString())
                        .param("endDate", nextMonday.plusWeeks(1).toString())
                        .param("keyword", unique))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(publicResult);
        JsonNode publicData = readData(publicResult);
        assertTrue(publicData.get("total").asLong() >= 1);
        assertFalse(publicData.toString().contains("userMobile"));
        assertFalse(publicData.toString().contains("realName"));

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "课程会员" + unique);
        MvcResult courseListResult = mockMvc.perform(get("/api/user/course-plans")
                        .header("Authorization", bearer(elderToken))
                        .param("keyword", unique))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(courseListResult);
        JsonNode courseList = readData(courseListResult);
        assertTrue(courseList.get("total").asLong() >= 1);
        JsonNode course = findPlanById(courseList.get("records"), planId);
        assertEquals("COURSE", course.get("category").asText());
        assertTrue(course.get("canEnroll").asBoolean());

        MvcResult enrollmentResult = mockMvc.perform(post("/api/user/course-enrollments")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "planId", planId,
                                "clientRequestId", "course-enroll-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(enrollmentResult);
        JsonNode enrollment = readData(enrollmentResult);
        assertEquals(planId, enrollment.get("planId").asLong());
        assertTrue(enrollment.get("bookedOccurrenceCount").asInt() >= 1);

        mockMvc.perform(post("/api/user/course-enrollments")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "planId", planId,
                                "clientRequestId", "course-enroll-repeat-" + unique
                        ))))
                .andExpect(status().isConflict());
    }

    @Test
    void userOccurrenceListShouldSupportMultiConditionQuery() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDate nextMonday = LocalDate.now().plusWeeks(1).minusDays(LocalDate.now().plusWeeks(1).getDayOfWeek().getValue() - 1L);
        LocalDateTime danceStart = nextMonday.atTime(9, 0);
        LocalDateTime danceEnd = danceStart.plusHours(2);
        LocalDateTime fullDanceStart = nextMonday.plusDays(1).atTime(10, 0);
        LocalDateTime fullDanceEnd = fullDanceStart.plusHours(2);
        LocalDateTime lectureStart = nextMonday.plusDays(2).atTime(14, 0);
        LocalDateTime lectureEnd = lectureStart.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long danceTemplateId = createTemplate(adminToken, unique + "D", null, "DANCE");
        long lectureTemplateId = createTemplate(adminToken, unique + "L", null, "LECTURE");

        long availableDanceOccurrenceId = createOneOffOccurrence(adminToken, danceTemplateId, venueId,
                "舞蹈基础课" + unique, danceStart, danceEnd, 3, 0, "user-occ-dance-available-" + unique);
        long fullDanceOccurrenceId = createOneOffOccurrence(adminToken, danceTemplateId, venueId,
                "舞蹈进阶课" + unique, fullDanceStart, fullDanceEnd, 1, 0, "user-occ-dance-full-" + unique);
        createOneOffOccurrence(adminToken, lectureTemplateId, venueId,
                "健康讲座" + unique, lectureStart, lectureEnd, 5, 0, "user-occ-lecture-" + unique);

        String bookedElderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "占满名额用户" + unique);
        MvcResult fullBookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(bookedElderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", fullDanceOccurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "user-occ-fill-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(fullBookingResult);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "活动筛选用户" + unique);
        MvcResult listResult = mockMvc.perform(get("/api/user/activity-occurrences")
                        .header("Authorization", bearer(elderToken))
                        .param("startDate", nextMonday.toString())
                        .param("endDate", nextMonday.plusDays(6).toString())
                        .param("category", "DANCE")
                        .param("keyword", unique)
                        .param("onlyBookable", "true")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(listResult);
        JsonNode listData = readData(listResult);
        assertEquals(10, listData.get("pageSize").asInt());
        assertEquals(1, listData.get("total").asInt());
        assertEquals(availableDanceOccurrenceId, listData.get("records").get(0).get("occurrenceId").asLong());
        assertEquals("DANCE", listData.get("records").get(0).get("category").asText());
        assertTrue(listData.get("records").get(0).get("bookable").asBoolean());
    }

    @Test
    void bookingCodeShouldBeReusableAndBecomeUnavailableAfterBookingCancelled() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(5).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, venueId,
                "预约码复用测试" + unique, startTime, endTime, 6, 0, "booking-code-occ-" + unique);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "预约码用户" + unique);
        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "booking-code-create-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingResult);
        long bookingId = readData(bookingResult).get("bookingId").asLong();

        MvcResult detailResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        assertTrue(readData(detailResult).get("bookingCodeAvailable").asBoolean());

        MvcResult firstCodeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstCodeResult);
        JsonNode firstCode = readData(firstCodeResult);
        assertEquals("BOOKING", firstCode.get("codeType").asText());
        assertFalse(firstCode.get("reused").asBoolean());
        assertTrue(firstCode.get("qrContent").asText().startsWith("OA|BOOKING|"));
        String firstTicketNo = firstCode.get("ticketNo").asText();
        assertFalse(firstTicketNo.isBlank());

        MvcResult secondCodeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(secondCodeResult);
        JsonNode secondCode = readData(secondCodeResult);
        assertEquals(firstTicketNo, secondCode.get("ticketNo").asText());
        assertTrue(secondCode.get("reused").asBoolean());

        MvcResult cancelResult = mockMvc.perform(patch("/api/user/activity-bookings/{bookingId}/cancel", bookingId)
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reason", "人工取消预约码测试",
                                "clientRequestId", "booking-code-cancel-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(cancelResult);

        MvcResult afterCancelDetailResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(afterCancelDetailResult);
        assertFalse(readData(afterCancelDetailResult).get("bookingCodeAvailable").asBoolean());

        MvcResult afterCancelCodeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        assertFailureEnvelope(afterCancelCodeResult,
                ErrorCodes.ACTIVITY_CHECK_IN_BOOKING_CODE_UNAVAILABLE,
                "当前预约不可生成预约码");
    }

    @Test
    void bookingCodeShouldBecomeUnavailableAfterOccurrenceCancelled() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(6).withHour(10).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, venueId,
                "预约码场次取消测试" + unique, startTime, endTime, 8, 0, "booking-code-occ-cancel-" + unique);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "场次取消预约码用户" + unique);
        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "booking-code-occ-cancel-create-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingResult);
        long bookingId = readData(bookingResult).get("bookingId").asLong();

        MvcResult beforeCancelCodeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(beforeCancelCodeResult);

        MvcResult occurrenceCancelResult = mockMvc.perform(patch("/api/admin/activity-occurrences/{occurrenceId}/cancel", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "cancelReason", "预约码联动取消场次",
                                "notifyUsers", true,
                                "clientRequestId", "booking-code-occ-cancel-admin-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(occurrenceCancelResult);

        MvcResult afterCancelCodeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        assertFailureEnvelope(afterCancelCodeResult,
                ErrorCodes.ACTIVITY_CHECK_IN_BOOKING_CODE_UNAVAILABLE,
                "当前预约不可生成预约码");
    }

    @Test
    void scanResolveAndConsumeShouldCheckInBookingSuccessfully() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusMinutes(40).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, venueId,
                "扫码签到测试" + unique, startTime, endTime, 8, 0, "scan-check-in-occ-" + unique);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "扫码签到用户" + unique);
        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "scan-check-in-booking-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingResult);
        long bookingId = readData(bookingResult).get("bookingId").asLong();

        MvcResult codeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(codeResult);
        JsonNode codeData = readData(codeResult);
        String qrContent = codeData.get("qrContent").asText();
        String ticketNo = codeData.get("ticketNo").asText();

        MvcResult resolveResult = mockMvc.perform(post("/api/admin/check-in/scan")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "scan-resolve-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrContent", qrContent,
                                "scanMode", "RESOLVE",
                                "sceneCode", "ACTIVITY_CHECK_IN",
                                "deviceId", "mini-program-admin-001",
                                "deviceName", "现场签到小程序",
                                "gateCode", "ACTIVITY-A303",
                                "remark", "先验码后确认"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(resolveResult);
        JsonNode resolveData = readData(resolveResult);
        assertEquals("BOOKING", resolveData.get("codeType").asText());
        assertEquals(bookingId, resolveData.get("bookingId").asLong());
        assertTrue(resolveData.get("canCheckIn").asBoolean());
        assertFalse(resolveData.get("alreadyCheckedIn").asBoolean());

        MvcResult consumeResult = mockMvc.perform(post("/api/admin/check-in/scan")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "scan-consume-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrContent", qrContent,
                                "scanMode", "CONSUME",
                                "sceneCode", "ACTIVITY_CHECK_IN",
                                "deviceId", "mini-program-admin-001",
                                "deviceName", "现场签到小程序",
                                "gateCode", "ACTIVITY-A303",
                                "remark", "工作人员确认签到"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(consumeResult);
        JsonNode consumeData = readData(consumeResult);
        assertEquals("CHECKED_IN", consumeData.get("bookingStatus").asText());
        assertTrue(consumeData.get("alreadyCheckedIn").asBoolean());
        assertEquals("SCAN", consumeData.get("checkInMethod").asText());
        assertFalse(consumeData.get("checkInTime").asText().isBlank());

        MvcResult detailResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        JsonNode detailData = readData(detailResult);
        assertEquals("CHECKED_IN", detailData.get("bookingStatus").asText());
        assertEquals("SCAN", detailData.get("checkInMethod").asText());
        assertFalse(detailData.get("bookingCodeAvailable").asBoolean());
        assertFalse(detailData.get("checkInAt").asText().isBlank());

        MvcResult checkedInBookings = mockMvc.perform(get("/api/admin/activity-occurrences/{occurrenceId}/bookings", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .param("bookingStatus", "CHECKED_IN")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(checkedInBookings);
        JsonNode checkedInList = readData(checkedInBookings);
        assertEquals(1, checkedInList.get("total").asInt());
        assertEquals("CHECKED_IN", checkedInList.get("records").get(0).get("bookingStatus").asText());

        assertEquals("CONSUMED", qrCodeTicketRepository.findByTicketNo(ticketNo).orElseThrow().getTicketStatus());

        MvcResult repeatConsumeResult = mockMvc.perform(post("/api/admin/check-in/scan")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "scan-consume-repeat-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrContent", qrContent,
                                "scanMode", "CONSUME",
                                "sceneCode", "ACTIVITY_CHECK_IN",
                                "deviceId", "mini-program-admin-002",
                                "deviceName", "现场签到小程序",
                                "gateCode", "ACTIVITY-A303",
                                "remark", "重复扫码验证"
                        ))))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        assertFailureEnvelope(repeatConsumeResult,
                ErrorCodes.ACTIVITY_CHECK_IN_ALREADY_DONE,
                "已完成签到，请勿重复操作");
    }

    @Test
    void identityCodeShouldSupportSingleBookingDirectCheckIn() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusMinutes(35).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(1);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, venueId,
                "身份码单活动签到测试" + unique, startTime, endTime, 10, 0, "identity-single-occ-" + unique);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "身份码签到用户" + unique);
        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "identity-single-booking-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingResult);
        long bookingId = readData(bookingResult).get("bookingId").asLong();

        MvcResult firstIdentityCodeResult = mockMvc.perform(get("/api/user/identity-codes/current")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstIdentityCodeResult);
        JsonNode firstIdentityCode = readData(firstIdentityCodeResult);
        assertEquals("IDENTITY", firstIdentityCode.get("codeType").asText());
        assertTrue(firstIdentityCode.get("qrContent").asText().startsWith("OA|IDENTITY|"));
        String identityQrContent = firstIdentityCode.get("qrContent").asText();
        String identityTicketNo = firstIdentityCode.get("ticketNo").asText();
        assertFalse(firstIdentityCode.get("reused").asBoolean());

        MvcResult secondIdentityCodeResult = mockMvc.perform(get("/api/user/identity-codes/current")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(secondIdentityCodeResult);
        JsonNode secondIdentityCode = readData(secondIdentityCodeResult);
        assertEquals(identityTicketNo, secondIdentityCode.get("ticketNo").asText());
        assertTrue(secondIdentityCode.get("reused").asBoolean());

        MvcResult scanResult = mockMvc.perform(post("/api/admin/identity-codes/scan")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "identity-scan-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrContent", identityQrContent,
                                "sceneCode", "ACTIVITY_CHECK_IN",
                                "deviceId", "mini-program-admin-identity-001",
                                "deviceName", "现场身份码签到小程序",
                                "gateCode", "ACTIVITY-IDENTITY-A1",
                                "remark", "身份码直达单场活动"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(scanResult);
        JsonNode scanData = readData(scanResult);
        assertEquals("IDENTITY", scanData.get("codeType").asText());
        assertEquals("CHECK_IN", scanData.get("nextAction").asText());
        assertTrue(scanData.get("canDirectCheckIn").asBoolean());
        assertEquals(1, scanData.get("candidateCount").asInt());
        assertEquals(bookingId, scanData.get("autoSelectedBookingId").asLong());

        MvcResult checkInResult = mockMvc.perform(post("/api/admin/identity-codes/check-in")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "identity-check-in-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrContent", identityQrContent,
                                "sceneCode", "ACTIVITY_CHECK_IN",
                                "deviceId", "mini-program-admin-identity-001",
                                "deviceName", "现场身份码签到小程序",
                                "gateCode", "ACTIVITY-IDENTITY-A1",
                                "remark", "身份码直接签到"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(checkInResult);
        JsonNode checkInData = readData(checkInResult);
        assertEquals("IDENTITY", checkInData.get("codeType").asText());
        assertEquals(bookingId, checkInData.get("bookingId").asLong());
        assertEquals("CHECKED_IN", checkInData.get("bookingStatus").asText());
        assertEquals("SCAN", checkInData.get("checkInMethod").asText());

        MvcResult detailResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        JsonNode detailData = readData(detailResult);
        assertEquals("CHECKED_IN", detailData.get("bookingStatus").asText());
        assertEquals("SCAN", detailData.get("checkInMethod").asText());
        assertFalse(detailData.get("bookingCodeAvailable").asBoolean());
    }

    @Test
    void identityCodeScanShouldRequireBookingSelectionWhenMultipleBookingsMatch() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime firstStart = LocalDateTime.now().plusMinutes(20).withSecond(0).withNano(0);
        LocalDateTime firstEnd = firstStart.plusHours(1);
        LocalDateTime secondStart = firstStart.plusMinutes(20);
        LocalDateTime secondEnd = secondStart.plusHours(1);

        long bookingRuleId = createBookingRule(adminToken, "身份码并发规则" + unique, "AUTO",
                1, 1, 1, 0, 1, 7, 120, 1);
        long buildingId = createBuilding(adminToken, unique);
        long firstVenueId = createVenue(adminToken, buildingId, unique + "A");
        long secondVenueId = createVenue(adminToken, buildingId, unique + "B");
        long templateId = createTemplate(adminToken, unique, bookingRuleId);
        long firstOccurrenceId = createOneOffOccurrence(adminToken, templateId, firstVenueId,
                "身份码多活动A" + unique, firstStart, firstEnd, 12, 0, "identity-multi-occ-a-" + unique);
        long secondOccurrenceId = createOneOffOccurrence(adminToken, templateId, secondVenueId,
                "身份码多活动B" + unique, secondStart, secondEnd, 12, 0, "identity-multi-occ-b-" + unique);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "身份码多活动用户" + unique);
        MvcResult firstBookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", firstOccurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "identity-multi-booking-a-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstBookingResult);
        long firstBookingId = readData(firstBookingResult).get("bookingId").asLong();

        MvcResult secondBookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", secondOccurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "identity-multi-booking-b-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(secondBookingResult);
        long secondBookingId = readData(secondBookingResult).get("bookingId").asLong();
        assertNotEquals(firstBookingId, secondBookingId);

        MvcResult identityCodeResult = mockMvc.perform(get("/api/user/identity-codes/current")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(identityCodeResult);
        String identityQrContent = readData(identityCodeResult).get("qrContent").asText();

        MvcResult scanResult = mockMvc.perform(post("/api/admin/identity-codes/scan")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "identity-multi-scan-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrContent", identityQrContent,
                                "sceneCode", "ACTIVITY_CHECK_IN",
                                "deviceId", "mini-program-admin-identity-002",
                                "deviceName", "现场身份码签到小程序",
                                "gateCode", "ACTIVITY-IDENTITY-B1",
                                "remark", "身份码命中多场活动"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(scanResult);
        JsonNode scanData = readData(scanResult);
        assertEquals("IDENTITY", scanData.get("codeType").asText());
        assertEquals("SELECT_BOOKING", scanData.get("nextAction").asText());
        assertFalse(scanData.get("canDirectCheckIn").asBoolean());
        assertTrue(scanData.get("autoSelectedBookingId").isNull());
        assertEquals(2, scanData.get("candidateCount").asInt());
        assertEquals(2, scanData.get("candidates").size());

        MvcResult missingSelectionResult = mockMvc.perform(post("/api/admin/identity-codes/check-in")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "identity-multi-checkin-missing-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrContent", identityQrContent,
                                "sceneCode", "ACTIVITY_CHECK_IN",
                                "deviceId", "mini-program-admin-identity-002",
                                "deviceName", "现场身份码签到小程序",
                                "gateCode", "ACTIVITY-IDENTITY-B1",
                                "remark", "多活动场景未选活动"
                        ))))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        assertFailureEnvelope(missingSelectionResult,
                ErrorCodes.ACTIVITY_CHECK_IN_IDENTITY_BOOKING_REQUIRED,
                "当前身份码对应多场活动，请选择后再签到");

        MvcResult selectedCheckInResult = mockMvc.perform(post("/api/admin/identity-codes/check-in")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "identity-multi-checkin-selected-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrContent", identityQrContent,
                                "bookingId", secondBookingId,
                                "sceneCode", "ACTIVITY_CHECK_IN",
                                "deviceId", "mini-program-admin-identity-002",
                                "deviceName", "现场身份码签到小程序",
                                "gateCode", "ACTIVITY-IDENTITY-B1",
                                "remark", "多活动场景选择后签到"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(selectedCheckInResult);
        JsonNode selectedCheckInData = readData(selectedCheckInResult);
        assertEquals("IDENTITY", selectedCheckInData.get("codeType").asText());
        assertEquals(secondBookingId, selectedCheckInData.get("bookingId").asLong());
        assertEquals("CHECKED_IN", selectedCheckInData.get("bookingStatus").asText());

        MvcResult firstDetailResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}", firstBookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstDetailResult);
        assertEquals("BOOKED", readData(firstDetailResult).get("bookingStatus").asText());

        MvcResult secondDetailResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}", secondBookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(secondDetailResult);
        assertEquals("CHECKED_IN", readData(secondDetailResult).get("bookingStatus").asText());
    }

    @Test
    void manualCheckInShouldInvalidateBookingCodeAndSupportIdempotentReplay() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusMinutes(40).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, venueId,
                "手动签到测试" + unique, startTime, endTime, 8, 0, "manual-check-in-occ-" + unique);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "手动签到用户" + unique);
        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "manual-check-in-booking-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingResult);
        long bookingId = readData(bookingResult).get("bookingId").asLong();

        MvcResult codeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(codeResult);
        String ticketNo = readData(codeResult).get("ticketNo").asText();

        String requestId = "manual-check-in-" + unique;
        MvcResult manualResult = mockMvc.perform(patch("/api/admin/activity-bookings/{bookingId}/check-in", bookingId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "deviceId", "mini-program-admin-003",
                                "gateCode", "ACTIVITY-B101",
                                "remark", "二维码破损，人工补签到"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(manualResult);
        JsonNode manualData = readData(manualResult);
        assertEquals("CHECKED_IN", manualData.get("bookingStatus").asText());
        assertEquals("MANUAL", manualData.get("checkInMethod").asText());
        assertFalse(manualData.get("checkInTime").asText().isBlank());

        MvcResult replayResult = mockMvc.perform(patch("/api/admin/activity-bookings/{bookingId}/check-in", bookingId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "deviceId", "mini-program-admin-003",
                                "gateCode", "ACTIVITY-B101",
                                "remark", "二维码破损，人工补签到"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(replayResult);
        assertEquals(manualData.get("checkInTime").asText(), readData(replayResult).get("checkInTime").asText());

        MvcResult detailResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        JsonNode detailData = readData(detailResult);
        assertEquals("CHECKED_IN", detailData.get("bookingStatus").asText());
        assertEquals("MANUAL", detailData.get("checkInMethod").asText());
        assertFalse(detailData.get("bookingCodeAvailable").asBoolean());

        MvcResult afterManualCodeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        assertFailureEnvelope(afterManualCodeResult,
                ErrorCodes.ACTIVITY_CHECK_IN_BOOKING_CODE_UNAVAILABLE,
                "当前预约不可生成预约码");

        assertEquals("INVALIDATED", qrCodeTicketRepository.findByTicketNo(ticketNo).orElseThrow().getTicketStatus());
    }

    @Test
    void concurrentBookingCodeRequestsShouldReuseSingleActiveTicket() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(7).withHour(15).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, venueId,
                "预约码并发测试" + unique, startTime, endTime, 8, 0, "booking-code-occ-concurrent-" + unique);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "预约码并发用户" + unique);
        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "booking-code-concurrent-create-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingResult);
        long bookingId = readData(bookingResult).get("bookingId").asLong();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<String> task = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            MvcResult codeResult = mockMvc.perform(get("/api/user/activity-bookings/{bookingId}/booking-code", bookingId)
                            .header("Authorization", bearer(elderToken)))
                    .andExpect(status().isOk())
                    .andReturn();
            assertSuccessEnvelope(codeResult);
            return readData(codeResult).get("ticketNo").asText();
        };
        Future<String> firstFuture = executor.submit(task);
        Future<String> secondFuture = executor.submit(task);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        String firstTicket = firstFuture.get(5, TimeUnit.SECONDS);
        String secondTicket = secondFuture.get(5, TimeUnit.SECONDS);
        executor.shutdownNow();

        assertEquals(firstTicket, secondTicket);
        assertNotNull(firstTicket);
        assertFalse(firstTicket.isBlank());
        assertEquals(1, qrCodeTicketRepository
                .findByBookingIdAndCodeTypeAndTicketStatusOrderByIdDesc(bookingId, "BOOKING", "ACTIVE")
                .size());
    }

    @Test
    void deleteUnusedTemplateShouldSucceed() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        long templateId = createTemplate(adminToken, unique);

        MvcResult deleteResult = mockMvc.perform(delete("/api/admin/activity-templates/{id}", templateId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(deleteResult);

        MvcResult deleteAgainResult = mockMvc.perform(delete("/api/admin/activity-templates/{id}", templateId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isNotFound())
                .andReturn();
        assertFailureEnvelope(deleteAgainResult, ErrorCodes.ACTIVITY_PLAN_TEMPLATE_NOT_FOUND, "活动模板不存在");
    }

    @Test
    void deleteReferencedTemplateShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(5).withHour(10).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult createPlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "模板引用删除校验" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("instructorName", "教师" + unique),
                                Map.entry("organizerName", "管理员" + unique),
                                Map.entry("capacityTotal", 15),
                                Map.entry("allowWaiting", 1),
                                Map.entry("bookingOpenMinutesBefore", 43200),
                                Map.entry("bookingCloseMinutesBefore", 0),
                                Map.entry("cancelDeadlineMinutesBefore", 0),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "plan-ref-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(createPlanResult);

        MvcResult deleteResult = mockMvc.perform(delete("/api/admin/activity-templates/{id}", templateId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andReturn();
        assertFailureEnvelope(deleteResult, ErrorCodes.ACTIVITY_PLAN_TEMPLATE_REFERENCED, "活动模板已被计划引用，不可删除");
    }

    @Test
    void updateTemplateWithDuplicateCodeShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        long firstTemplateId = createTemplate(adminToken, unique + "A");
        long secondTemplateId = createTemplate(adminToken, unique + "B");

        MvcResult listResult = mockMvc.perform(get("/api/admin/activity-templates")
                        .header("Authorization", bearer(adminToken))
                        .param("page", "1")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(listResult);
        JsonNode templates = readData(listResult);
        assertEquals(20, templates.get("pageSize").asInt());
        assertEquals(20, templates.get("size").asInt());

        JsonNode firstTemplate = findTemplateById(templates, firstTemplateId);
        JsonNode secondTemplate = findTemplateById(templates, secondTemplateId);

        MvcResult updateResult = mockMvc.perform(put("/api/admin/activity-templates/{id}", secondTemplateId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateCode", firstTemplate.get("templateCode").asText()),
                                Map.entry("name", secondTemplate.get("name").asText()),
                                Map.entry("category", secondTemplate.path("category").isNull() ? "" : secondTemplate.path("category").asText()),
                                Map.entry("tags", secondTemplate.path("tags").isNull() ? "" : secondTemplate.path("tags").asText()),
                                Map.entry("description", secondTemplate.path("description").isNull() ? "" : secondTemplate.path("description").asText()),
                                Map.entry("notice", secondTemplate.path("notice").isNull() ? "" : secondTemplate.path("notice").asText()),
                                Map.entry("defaultCapacity", secondTemplate.get("defaultCapacity").asInt()),
                                Map.entry("defaultDurationMinutes", secondTemplate.get("defaultDurationMinutes").asInt()),
                                Map.entry("allowWaiting", secondTemplate.get("allowWaiting").asInt()),
                                Map.entry("allowUserTimeConflict", secondTemplate.path("allowUserTimeConflict").asInt()),
                                Map.entry("bookingOpenMinutesBefore", secondTemplate.get("bookingOpenMinutesBefore").asInt()),
                                Map.entry("bookingCloseMinutesBefore", secondTemplate.get("bookingCloseMinutesBefore").asInt()),
                                Map.entry("cancelDeadlineMinutesBefore", secondTemplate.get("cancelDeadlineMinutesBefore").asInt()),
                                Map.entry("status", secondTemplate.get("status").asInt())
                        ))))
                .andExpect(status().isConflict())
                .andReturn();
        assertFailureEnvelope(updateResult, ErrorCodes.ACTIVITY_PLAN_TEMPLATE_CODE_DUPLICATED, "活动模板编码已存在");
    }

    @Test
    void bookingRuleCrudAndIdempotencyShouldWork() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String requestId = "booking-rule-" + unique;

        MvcResult firstCreateResult = mockMvc.perform(post("/api/admin/booking-rules")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("ruleName", "春季课程规则" + unique),
                                Map.entry("advanceBookingDays", 10),
                                Map.entry("maxBookingPerUserPerDay", 2),
                                Map.entry("maxBookingPerUserPerWeek", 6),
                                Map.entry("allowWaiting", 1),
                                Map.entry("allowCancel", 1),
                                Map.entry("cancelDeadlineMinutes", 180),
                                Map.entry("realNameRequired", 1),
                                Map.entry("approvalMode", "AUTO"),
                                Map.entry("allowUserOverlapBooking", 0),
                                Map.entry("allowGroupBooking", 1),
                                Map.entry("maxGroupSize", 8),
                                Map.entry("status", 1),
                                Map.entry("description", "用于春季班排课的默认预约规则")
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstCreateResult);
        JsonNode firstCreated = readData(firstCreateResult);
        long ruleId = firstCreated.get("id").asLong();

        MvcResult secondCreateResult = mockMvc.perform(post("/api/admin/booking-rules")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("ruleName", "春季课程规则" + unique),
                                Map.entry("advanceBookingDays", 10),
                                Map.entry("maxBookingPerUserPerDay", 2),
                                Map.entry("maxBookingPerUserPerWeek", 6),
                                Map.entry("allowWaiting", 1),
                                Map.entry("allowCancel", 1),
                                Map.entry("cancelDeadlineMinutes", 180),
                                Map.entry("realNameRequired", 1),
                                Map.entry("approvalMode", "AUTO"),
                                Map.entry("allowUserOverlapBooking", 0),
                                Map.entry("allowGroupBooking", 1),
                                Map.entry("maxGroupSize", 8),
                                Map.entry("status", 1),
                                Map.entry("description", "用于春季班排课的默认预约规则")
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(secondCreateResult);
        assertEquals(ruleId, readData(secondCreateResult).get("id").asLong());

        MvcResult listResult = mockMvc.perform(get("/api/admin/booking-rules")
                        .header("Authorization", bearer(adminToken))
                        .param("keyword", unique)
                        .param("approvalMode", "AUTO")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(listResult);
        JsonNode listData = readData(listResult);
        assertTrue(listData.get("records").isArray());
        assertEquals(10, listData.get("pageSize").asInt());
        assertTrue(listData.get("records").toString().contains("春季课程规则" + unique));

        MvcResult updateResult = mockMvc.perform(put("/api/admin/booking-rules/{id}", ruleId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("ruleName", "春季课程规则-更新" + unique),
                                Map.entry("advanceBookingDays", 14),
                                Map.entry("maxBookingPerUserPerDay", 3),
                                Map.entry("maxBookingPerUserPerWeek", 9),
                                Map.entry("allowWaiting", 0),
                                Map.entry("allowCancel", 0),
                                Map.entry("cancelDeadlineMinutes", 0),
                                Map.entry("realNameRequired", 1),
                                Map.entry("approvalMode", "MANUAL"),
                                Map.entry("allowUserOverlapBooking", 1),
                                Map.entry("allowGroupBooking", 0),
                                Map.entry("maxGroupSize", 1),
                                Map.entry("status", 1),
                                Map.entry("description", "更新后的预约规则")
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(updateResult);
        JsonNode updated = readData(updateResult);
        assertEquals("春季课程规则-更新" + unique, updated.get("ruleName").asText());
        assertEquals("MANUAL", updated.get("approvalMode").asText());
        assertEquals(0, updated.get("allowCancel").asInt());
        assertEquals(0, updated.get("cancelDeadlineMinutes").asInt());

        MvcResult deleteResult = mockMvc.perform(delete("/api/admin/booking-rules/{id}", ruleId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(deleteResult);

        MvcResult deleteAgainResult = mockMvc.perform(delete("/api/admin/booking-rules/{id}", ruleId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isNotFound())
                .andReturn();
        assertFailureEnvelope(deleteAgainResult, ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_NOT_FOUND, "预约规则不存在");
    }

    @Test
    void createBookingRuleWithDuplicateNameShouldFail() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String ruleName = "讲座预约规则" + unique;

        createBookingRule(adminToken, ruleName, "AUTO");

        MvcResult result = mockMvc.perform(post("/api/admin/booking-rules")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("ruleName", ruleName),
                                Map.entry("advanceBookingDays", 7),
                                Map.entry("maxBookingPerUserPerDay", 2),
                                Map.entry("maxBookingPerUserPerWeek", 5),
                                Map.entry("allowWaiting", 1),
                                Map.entry("allowCancel", 1),
                                Map.entry("cancelDeadlineMinutes", 120),
                                Map.entry("realNameRequired", 1),
                                Map.entry("approvalMode", "AUTO"),
                                Map.entry("allowUserOverlapBooking", 0),
                                Map.entry("allowGroupBooking", 0),
                                Map.entry("maxGroupSize", 1),
                                Map.entry("status", 1),
                                Map.entry("description", "重复名称校验")
                        ))))
                .andExpect(status().isConflict())
                .andReturn();
        assertFailureEnvelope(result, ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_NAME_DUPLICATED, "预约规则名称已存在");
    }

    @Test
    void templateDefaultRuleAndPlanExplicitRuleShouldRespectPriority() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(6).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long templateRuleId = createBookingRule(adminToken, "模板默认规则" + unique, "AUTO",
                0, 1, 0, 0, 1, 0, 60, 1);
        long explicitRuleId = createBookingRule(adminToken, "计划显式规则" + unique, "AUTO",
                1, 0, 1, 1, 3, 0, 0, 1);
        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique, templateRuleId);

        MvcResult templatePlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "模板默认规则场次" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("bookingOpenMinutesBefore", 43200),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "template-rule-plan-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(templatePlanResult);
        long templateOccurrenceId = readData(templatePlanResult).get("occurrenceIds").get(0).asLong();

        MvcResult explicitPlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("bookingRuleId", explicitRuleId),
                                Map.entry("title", "计划显式规则场次" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("bookingOpenMinutesBefore", 10080),
                                Map.entry("startTime", startTime.plusDays(1).toString()),
                                Map.entry("endTime", endTime.plusDays(1).toString()),
                                Map.entry("clientRequestId", "explicit-rule-plan-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(explicitPlanResult);
        long explicitOccurrenceId = readData(explicitPlanResult).get("occurrenceIds").get(0).asLong();

        MvcResult templateOccurrenceDetailResult = mockMvc.perform(get("/api/admin/activity-occurrences/{id}", templateOccurrenceId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(templateOccurrenceDetailResult);
        JsonNode templateOccurrence = readData(templateOccurrenceDetailResult);
        assertEquals(templateRuleId, templateOccurrence.get("bookingRuleId").asLong());
        assertEquals(0, templateOccurrence.get("allowGroupBooking").asInt());
        assertEquals(1, templateOccurrence.get("allowCancel").asInt());

        MvcResult explicitOccurrenceDetailResult = mockMvc.perform(get("/api/admin/activity-occurrences/{id}", explicitOccurrenceId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(explicitOccurrenceDetailResult);
        JsonNode explicitOccurrence = readData(explicitOccurrenceDetailResult);
        assertEquals(explicitRuleId, explicitOccurrence.get("bookingRuleId").asLong());
        assertEquals(1, explicitOccurrence.get("allowGroupBooking").asInt());
        assertEquals(3, explicitOccurrence.get("maxGroupSize").asInt());
        assertEquals(0, explicitOccurrence.get("allowCancel").asInt());
        assertEquals(1, explicitOccurrence.get("allowUserOverlapBooking").asInt());
        assertEquals(1, explicitOccurrence.get("allowWaiting").asInt());

        String elderMobile = uniquePhone();
        String elderToken = registerApprovedElderAndGetToken(adminToken, elderMobile, "规则优先级测试用户");
        long elderId = readData(mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn()).get("id").asLong();
        mockMvc.perform(patch("/api/admin/elder-users/{id}/approve", elderId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "开通规则测试预约权限"))))
                .andExpect(status().isOk());

        MvcResult groupBookingRejected = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", templateOccurrenceId,
                                "seatCount", 2,
                                "clientRequestId", "template-default-booking-" + unique
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(groupBookingRejected, ErrorCodes.BAD_REQUEST, "当前场次不支持多人预约");

        MvcResult groupBookingAccepted = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", explicitOccurrenceId,
                                "seatCount", 2,
                                "clientRequestId", "explicit-rule-booking-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(groupBookingAccepted);
        long bookingId = readData(groupBookingAccepted).get("bookingId").asLong();

        MvcResult cancelRejected = mockMvc.perform(patch("/api/user/activity-bookings/{id}/cancel", bookingId)
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reason", "规则测试取消",
                                "clientRequestId", "explicit-rule-cancel-" + unique
                        ))))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        assertFailureEnvelope(cancelRejected, ErrorCodes.ACTIVITY_BOOKING_STATUS_INVALID, "当前场次不允许取消预约");
    }

    @Test
    void disabledRuleShouldNotAffectExistingPlanSnapshotButShouldBlockNewInheritanceAndDeletion() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(6).withHour(14).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long defaultRuleId = createBookingRule(adminToken, "待停用规则" + unique, "AUTO",
                1, 1, 0, 0, 1, 0, 60, 1);
        long overrideRuleId = createBookingRule(adminToken, "停用后覆盖规则" + unique, "AUTO",
                1, 1, 1, 0, 1, 0, 30, 1);
        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique + "D", defaultRuleId);

        MvcResult firstPlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "停用前已生成计划" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("bookingOpenMinutesBefore", 43200),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "snapshot-plan-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstPlanResult);
        long firstOccurrenceId = readData(firstPlanResult).get("occurrenceIds").get(0).asLong();

        MvcResult disableRuleResult = mockMvc.perform(put("/api/admin/booking-rules/{id}", defaultRuleId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("ruleName", "待停用规则" + unique),
                                Map.entry("advanceBookingDays", 7),
                                Map.entry("maxBookingPerUserPerDay", 2),
                                Map.entry("maxBookingPerUserPerWeek", 5),
                                Map.entry("allowWaiting", 1),
                                Map.entry("allowCancel", 1),
                                Map.entry("cancelDeadlineMinutes", 60),
                                Map.entry("realNameRequired", 1),
                                Map.entry("approvalMode", "AUTO"),
                                Map.entry("allowUserOverlapBooking", 0),
                                Map.entry("allowGroupBooking", 0),
                                Map.entry("maxGroupSize", 1),
                                Map.entry("status", 0),
                                Map.entry("description", "停用默认规则")
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(disableRuleResult);
        assertEquals(0, readData(disableRuleResult).get("status").asInt());

        String elderMobile = uniquePhone();
        String elderToken = registerApprovedElderAndGetToken(adminToken, elderMobile, "停用策略测试用户");
        long elderId = readData(mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn()).get("id").asLong();
        mockMvc.perform(patch("/api/admin/elder-users/{id}/approve", elderId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "开通停用策略测试权限"))))
                .andExpect(status().isOk());

        MvcResult existingPlanBookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", firstOccurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "snapshot-booking-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(existingPlanBookingResult);

        MvcResult inheritedDisabledRuleResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "停用后继承默认规则" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startTime", startTime.plusDays(1).toString()),
                                Map.entry("endTime", endTime.plusDays(1).toString()),
                                Map.entry("clientRequestId", "disabled-inherit-plan-" + unique)
                        ))))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        assertFailureEnvelope(inheritedDisabledRuleResult, ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_DISABLED, "预约规则已停用，不可用于活动计划");

        MvcResult overridePlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("bookingRuleId", overrideRuleId),
                                Map.entry("title", "停用后使用显式覆盖规则" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startTime", startTime.plusDays(2).toString()),
                                Map.entry("endTime", endTime.plusDays(2).toString()),
                                Map.entry("clientRequestId", "override-plan-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(overridePlanResult);

        MvcResult deleteReferencedRuleResult = mockMvc.perform(delete("/api/admin/booking-rules/{id}", defaultRuleId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andReturn();
        assertFailureEnvelope(deleteReferencedRuleResult, ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_REFERENCED, "预约规则已被模板或计划引用，不可删除");
    }

    @Test
    void adminPlanManagementInterfacesShouldWork() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDate startDate = LocalDate.now().plusDays(10);
        while (startDate.getDayOfWeek().getValue() != 1) {
            startDate = startDate.plusDays(1);
        }
        LocalDate endDate = startDate.plusWeeks(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult createPlanResult = mockMvc.perform(post("/api/admin/activity-plans/recurring")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "春季课程计划" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startDate", startDate.toString()),
                                Map.entry("endDate", endDate.toString()),
                                Map.entry("startClock", "09:00:00"),
                                Map.entry("endClock", "11:00:00"),
                                Map.entry("daysOfWeek", java.util.List.of(1)),
                                Map.entry("capacityTotal", 20),
                                Map.entry("allowWaiting", 1),
                                Map.entry("publishStatus", "PUBLISHED"),
                                Map.entry("clientRequestId", "plan-manage-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(createPlanResult);
        long planId = readData(createPlanResult).get("planId").asLong();

        MvcResult listResult = mockMvc.perform(get("/api/admin/activity-plans")
                        .header("Authorization", bearer(adminToken))
                        .param("keyword", unique)
                        .param("publishStatus", "PUBLISHED")
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(listResult);
        JsonNode listData = readData(listResult);
        assertEquals(10, listData.get("pageSize").asInt());
        JsonNode planRecord = findPlanById(listData.get("records"), planId);
        assertEquals("PUBLISHED", planRecord.get("publishStatus").asText());
        assertEquals("ACTIVE", planRecord.get("planStatus").asText());
        assertTrue(planRecord.get("occurrenceSummary").get("totalCount").asInt() >= 2);

        MvcResult detailResult = mockMvc.perform(get("/api/admin/activity-plans/{planId}", planId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        JsonNode detail = readData(detailResult);
        assertEquals("PUBLISHED", detail.get("publishStatus").asText());
        assertEquals("ACTIVE", detail.get("planStatus").asText());
        assertEquals(1, detail.get("recurrences").size());
        assertTrue(detail.get("occurrenceSummary").get("totalCount").asInt() >= 2);

        MvcResult offlineResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/publish", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "publishStatus", "OFFLINE",
                                "remark", "临时下线"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(offlineResult);
        JsonNode offlineData = readData(offlineResult);
        assertEquals("PUBLISHED", offlineData.get("previousPublishStatus").asText());
        assertEquals("ACTIVE", offlineData.get("previousPlanStatus").asText());
        assertEquals("OFFLINE", offlineData.get("publishStatus").asText());
        assertTrue(offlineData.get("transitionApplied").asBoolean());
        assertEquals("临时下线", offlineData.get("remark").asText());

        MvcResult offlineDetailResult = mockMvc.perform(get("/api/admin/activity-plans/{planId}", planId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode offlineDetail = readData(offlineDetailResult);
        assertEquals("OFFLINE", offlineDetail.get("publishStatus").asText());
        assertEquals("临时下线", offlineDetail.get("remark").asText());
        assertTrue(offlineDetail.get("occurrenceSummary").get("lockedCount").asInt() >= 2);

        MvcResult pauseResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/status", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "planStatus", "PAUSED",
                                "remark", "暑期暂停"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(pauseResult);
        JsonNode pauseData = readData(pauseResult);
        assertEquals("OFFLINE", pauseData.get("previousPublishStatus").asText());
        assertEquals("ACTIVE", pauseData.get("previousPlanStatus").asText());
        assertEquals("PAUSED", pauseData.get("planStatus").asText());
        assertTrue(pauseData.get("transitionApplied").asBoolean());
        assertEquals("暑期暂停", pauseData.get("remark").asText());

        MvcResult pausedDetailResult = mockMvc.perform(get("/api/admin/activity-plans/{planId}", planId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pausedDetail = readData(pausedDetailResult);
        assertEquals("PAUSED", pausedDetail.get("planStatus").asText());
        assertTrue(pausedDetail.get("occurrenceSummary").get("lockedCount").asInt() >= 2);

        MvcResult publishAgainResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/publish", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "publishStatus", "PUBLISHED",
                                "remark", "恢复上线"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(publishAgainResult);
        JsonNode publishAgainData = readData(publishAgainResult);
        assertEquals("OFFLINE", publishAgainData.get("previousPublishStatus").asText());
        assertEquals("PAUSED", publishAgainData.get("previousPlanStatus").asText());
        assertEquals("PUBLISHED", publishAgainData.get("publishStatus").asText());
        assertTrue(publishAgainData.get("transitionApplied").asBoolean());
        assertEquals("恢复上线", publishAgainData.get("remark").asText());

        MvcResult resumeResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/status", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "planStatus", "ACTIVE",
                                "remark", "恢复排课"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(resumeResult);
        JsonNode resumeData = readData(resumeResult);
        assertEquals("PUBLISHED", resumeData.get("previousPublishStatus").asText());
        assertEquals("PAUSED", resumeData.get("previousPlanStatus").asText());
        assertEquals("ACTIVE", resumeData.get("planStatus").asText());
        assertTrue(resumeData.get("transitionApplied").asBoolean());
        assertEquals("恢复排课", resumeData.get("remark").asText());

        MvcResult resumedDetailResult = mockMvc.perform(get("/api/admin/activity-plans/{planId}", planId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode resumedDetail = readData(resumedDetailResult);
        assertEquals("PUBLISHED", resumedDetail.get("publishStatus").asText());
        assertEquals("ACTIVE", resumedDetail.get("planStatus").asText());
        assertEquals("恢复排课", resumedDetail.get("remark").asText());
        assertTrue(resumedDetail.get("occurrenceSummary").get("publishedCount").asInt() >= 2);
    }

    @Test
    void cancelledPlanShouldRejectFurtherPublishChange() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(8).withHour(15).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult createPlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "计划取消测试" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "plan-cancel-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(createPlanResult);
        long planId = readData(createPlanResult).get("planId").asLong();

        MvcResult cancelResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/status", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "planStatus", "CANCELLED",
                                "remark", "活动取消"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(cancelResult);
        assertEquals("CANCELLED", readData(cancelResult).get("planStatus").asText());

        MvcResult detailResult = mockMvc.perform(get("/api/admin/activity-plans/{planId}", planId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        assertEquals(1, readData(detailResult).get("occurrenceSummary").get("cancelledCount").asInt());

        MvcResult publishResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/publish", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "publishStatus", "PUBLISHED",
                                "remark", "尝试重新上线"
                        ))))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        assertFailureEnvelope(publishResult, ErrorCodes.ACTIVITY_PLAN_STATUS_INVALID, "当前计划状态不允许调整发布状态");
    }

    @Test
    void oneOffPlanShouldSupportHeaderIdempotency() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String requestId = "one-off-idem-" + unique;
        LocalDateTime startTime = LocalDateTime.now().plusDays(9).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        Map<String, Object> requestBody = Map.ofEntries(
                Map.entry("templateId", templateId),
                Map.entry("title", "幂等单次计划" + unique),
                Map.entry("venueId", venueId),
                Map.entry("startTime", startTime.toString()),
                Map.entry("endTime", endTime.toString()),
                Map.entry("clientRequestId", "one-off-body-" + unique)
        );

        MvcResult firstResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstResult);
        JsonNode firstData = readData(firstResult);

        MvcResult replayResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(replayResult);
        JsonNode replayData = readData(replayResult);
        assertEquals(firstData.get("planId").asLong(), replayData.get("planId").asLong());
        assertEquals(firstData.get("planCode").asText(), replayData.get("planCode").asText());
        assertEquals(firstData.get("occurrenceIds").get(0).asLong(), replayData.get("occurrenceIds").get(0).asLong());

        MvcResult conflictResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "幂等单次计划改动" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startTime", startTime.plusDays(1).toString()),
                                Map.entry("endTime", endTime.plusDays(1).toString()),
                                Map.entry("clientRequestId", "one-off-body-" + unique)
                        ))))
                .andExpect(status().isConflict())
                .andReturn();
        assertFailureEnvelope(conflictResult, ErrorCodes.RESOURCE_CONFLICT, "X-Request-Id 已被其他请求占用，请更换后重试");
    }

    @Test
    void recurringPlanShouldSupportClientRequestIdFallbackIdempotency() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDate startDate = LocalDate.now().plusDays(12);
        while (startDate.getDayOfWeek().getValue() != 2) {
            startDate = startDate.plusDays(1);
        }
        LocalDate endDate = startDate.plusWeeks(1);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        Map<String, Object> requestBody = Map.ofEntries(
                Map.entry("templateId", templateId),
                Map.entry("title", "幂等长期计划" + unique),
                Map.entry("venueId", venueId),
                Map.entry("startDate", startDate.toString()),
                Map.entry("endDate", endDate.toString()),
                Map.entry("startClock", "14:00:00"),
                Map.entry("endClock", "16:00:00"),
                Map.entry("daysOfWeek", java.util.List.of(2)),
                Map.entry("clientRequestId", "recurring-idem-" + unique)
        );

        MvcResult firstResult = mockMvc.perform(post("/api/admin/activity-plans/recurring")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstResult);
        JsonNode firstData = readData(firstResult);

        MvcResult replayResult = mockMvc.perform(post("/api/admin/activity-plans/recurring")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(replayResult);
        JsonNode replayData = readData(replayResult);
        assertEquals(firstData.get("planId").asLong(), replayData.get("planId").asLong());
        assertEquals(firstData.get("generatedCount").asInt(), replayData.get("generatedCount").asInt());
        assertEquals(firstData.get("skippedCount").asInt(), replayData.get("skippedCount").asInt());
    }

    @Test
    void planMutationShouldSupportIdempotentReplayAndConflictGuard() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String publishRequestId = "publish-idem-" + unique;
        LocalDateTime startTime = LocalDateTime.now().plusDays(11).withHour(10).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult createPlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "计划幂等流转" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "mutation-plan-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(createPlanResult);
        long planId = readData(createPlanResult).get("planId").asLong();

        Map<String, Object> publishBody = Map.of(
                "publishStatus", "OFFLINE",
                "remark", "临时下线"
        );
        MvcResult firstPublishResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/publish", planId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, publishRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(publishBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstPublishResult);
        JsonNode firstPublishData = readData(firstPublishResult);
        assertEquals("PUBLISHED", firstPublishData.get("previousPublishStatus").asText());
        assertEquals("ACTIVE", firstPublishData.get("previousPlanStatus").asText());
        assertTrue(firstPublishData.get("transitionApplied").asBoolean());
        assertEquals("临时下线", firstPublishData.get("remark").asText());

        MvcResult replayPublishResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/publish", planId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, publishRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(publishBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(replayPublishResult);
        JsonNode replayPublishData = readData(replayPublishResult);
        assertEquals(firstPublishData.toString(), replayPublishData.toString());

        MvcResult publishConflictResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/publish", planId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, publishRequestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "publishStatus", "DRAFT",
                                "remark", "错误复用请求号"
                        ))))
                .andExpect(status().isConflict())
                .andReturn();
        assertFailureEnvelope(publishConflictResult, ErrorCodes.RESOURCE_CONFLICT, "X-Request-Id 已被其他请求占用，请更换后重试");

        Map<String, Object> statusBody = Map.of(
                "planStatus", "PAUSED",
                "remark", "暂停测试",
                "clientRequestId", "status-idem-" + unique
        );
        MvcResult firstStatusResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/status", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstStatusResult);
        JsonNode firstStatusData = readData(firstStatusResult);
        assertEquals("OFFLINE", firstStatusData.get("previousPublishStatus").asText());
        assertEquals("ACTIVE", firstStatusData.get("previousPlanStatus").asText());
        assertTrue(firstStatusData.get("transitionApplied").asBoolean());
        assertEquals("暂停测试", firstStatusData.get("remark").asText());

        MvcResult replayStatusResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/status", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(replayStatusResult);
        JsonNode replayStatusData = readData(replayStatusResult);
        assertEquals(firstStatusData.toString(), replayStatusData.toString());
    }

    @Test
    void publishMutationShouldPersistRemarkWhenStatusIsUnchanged() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(13).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult createPlanResult = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "同态备注更新" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", "same-publish-" + unique)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(createPlanResult);
        long planId = readData(createPlanResult).get("planId").asLong();

        MvcResult publishResult = mockMvc.perform(patch("/api/admin/activity-plans/{planId}/publish", planId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "publishStatus", "PUBLISHED",
                                "remark", "补充上线备注"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(publishResult);
        JsonNode publishData = readData(publishResult);
        assertEquals("PUBLISHED", publishData.get("previousPublishStatus").asText());
        assertEquals("ACTIVE", publishData.get("previousPlanStatus").asText());
        assertFalse(publishData.get("transitionApplied").asBoolean());
        assertEquals("补充上线备注", publishData.get("remark").asText());
        assertEquals(0, publishData.get("affectedOccurrenceCount").asInt());

        MvcResult detailResult = mockMvc.perform(get("/api/admin/activity-plans/{planId}", planId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        assertEquals("补充上线备注", readData(detailResult).get("remark").asText());
    }

    @Test
    void activityPlanDtoValidationShouldRejectInvalidPublishStatusOnCreate() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(6).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(1);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);

        MvcResult result = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", "非法发布态校验" + unique),
                                Map.entry("venueId", venueId),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("publishStatus", "OFFLINE"),
                                Map.entry("clientRequestId", "invalid-publish-" + unique)
                        ))))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(result, ErrorCodes.INVALID_PARAM, "创建计划时发布状态仅支持 DRAFT 或 PUBLISHED");
    }

    @Test
    void activityPlanQueryValidationShouldRejectInvalidPlanStatus() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");

        MvcResult result = mockMvc.perform(get("/api/admin/activity-plans")
                        .header("Authorization", bearer(adminToken))
                        .param("planStatus", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(result, ErrorCodes.INVALID_PARAM, "planStatus取值不合法");
    }

    @Test
    void adminOccurrenceCancellationAndQueryInterfacesShouldWork() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(14).withHour(9).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);

        long buildingId = createBuilding(adminToken, unique);
        long venueId = createVenue(adminToken, buildingId, unique);
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, venueId, "取消测试活动" + unique, startTime, endTime, 6, 1, "occ-cancel-plan-" + unique);

        MvcResult listResult = mockMvc.perform(get("/api/admin/activity-occurrences")
                        .header("Authorization", bearer(adminToken))
                        .param("keyword", unique)
                        .param("page", "1")
                        .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(listResult);
        JsonNode listData = readData(listResult);
        assertEquals(5, listData.get("pageSize").asInt());
        JsonNode listRecord = findOccurrenceById(listData.get("records"), occurrenceId);
        assertEquals("PUBLISHED", listRecord.get("status").asText());

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "李阿姨" + unique);
        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "occ-cancel-book-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingResult);

        MvcResult cancelResult = mockMvc.perform(patch("/api/admin/activity-occurrences/{occurrenceId}/cancel", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, "occ-cancel-" + unique)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "cancelReason", "场地临时维修",
                                "notifyUsers", true
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(cancelResult);
        JsonNode cancelData = readData(cancelResult);
        assertEquals("PUBLISHED", cancelData.get("previousOccurrenceStatus").asText());
        assertEquals("CANCELLED", cancelData.get("occurrenceStatus").asText());
        assertEquals(1, cancelData.get("affectedBookingCount").asInt());
        assertTrue(cancelData.get("notified").asBoolean());
        assertTrue(cancelData.get("transitionApplied").asBoolean());

        MvcResult detailResult = mockMvc.perform(get("/api/admin/activity-occurrences/{occurrenceId}", occurrenceId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        JsonNode detailData = readData(detailResult);
        assertEquals("CANCELLED", detailData.get("status").asText());
        assertEquals(1, detailData.get("bookings").size());
        assertEquals("CANCELLED", detailData.get("bookings").get(0).get("bookingStatus").asText());
        assertEquals("场地临时维修", detailData.get("bookings").get(0).get("cancelReason").asText());

        MvcResult bookingListResult = mockMvc.perform(get("/api/admin/activity-occurrences/{occurrenceId}/bookings", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .param("bookingStatus", "CANCELLED")
                        .param("page", "1")
                        .param("pageSize", "1"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingListResult);
        JsonNode bookingListData = readData(bookingListResult);
        assertEquals(1, bookingListData.get("pageSize").asInt());
        assertEquals(1, bookingListData.get("total").asInt());
        assertEquals("CANCELLED", bookingListData.get("records").get(0).get("bookingStatus").asText());
    }

    @Test
    void adminOccurrenceRescheduleShouldUpdateBookingSnapshots() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(15).withHour(10).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);
        LocalDateTime newStartTime = startTime.plusDays(1);
        LocalDateTime newEndTime = endTime.plusDays(1);

        long buildingId = createBuilding(adminToken, unique);
        long oldVenueId = createVenue(adminToken, buildingId, unique + "A");
        long newVenueId = createVenue(adminToken, buildingId, unique + "B");
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, oldVenueId, "改期测试活动" + unique, startTime, endTime, 8, 1, "occ-reschedule-plan-" + unique);

        String elderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "王阿姨" + unique);
        MvcResult bookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(elderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", occurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "occ-reschedule-book-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingResult);

        MvcResult rescheduleResult = mockMvc.perform(patch("/api/admin/activity-occurrences/{occurrenceId}/reschedule", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "newVenueId", newVenueId,
                                "newStartTime", newStartTime.toString(),
                                "newEndTime", newEndTime.toString(),
                                "reason", "临时调课",
                                "notifyUsers", true,
                                "clientRequestId", "occ-reschedule-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(rescheduleResult);
        JsonNode rescheduleData = readData(rescheduleResult);
        assertEquals(occurrenceId, rescheduleData.get("oldOccurrenceId").asLong());
        assertEquals(occurrenceId, rescheduleData.get("occurrenceId").asLong());
        assertEquals(oldVenueId, rescheduleData.get("previousVenueId").asLong());
        assertEquals(newVenueId, rescheduleData.get("newVenueId").asLong());
        assertEquals(1, rescheduleData.get("migratedBookingCount").asInt());
        assertEquals(newStartTime, LocalDateTime.parse(rescheduleData.get("newStartTime").asText()));

        MvcResult detailResult = mockMvc.perform(get("/api/admin/activity-occurrences/{occurrenceId}", occurrenceId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(detailResult);
        JsonNode detailData = readData(detailResult);
        assertEquals(newVenueId, detailData.get("venueId").asLong());
        assertEquals(newStartTime, LocalDateTime.parse(detailData.get("startTime").asText()));
        assertEquals(newEndTime, LocalDateTime.parse(detailData.get("endTime").asText()));

        MvcResult bookingListResult = mockMvc.perform(get("/api/admin/activity-occurrences/{occurrenceId}/bookings", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(bookingListResult);
        JsonNode bookingList = readData(bookingListResult);
        assertEquals(newStartTime, LocalDateTime.parse(bookingList.get("records").get(0).get("occurrenceStartTime").asText()));
        assertEquals(newEndTime, LocalDateTime.parse(bookingList.get("records").get(0).get("occurrenceEndTime").asText()));
    }

    @Test
    void occurrenceRescheduleShouldSupportIdempotentReplayAndConflictGuard() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String requestId = "occ-reschedule-idem-" + unique;
        LocalDateTime startTime = LocalDateTime.now().plusDays(16).withHour(14).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);
        LocalDateTime newStartTime = startTime.plusDays(1);
        LocalDateTime newEndTime = endTime.plusDays(1);

        long buildingId = createBuilding(adminToken, unique);
        long oldVenueId = createVenue(adminToken, buildingId, unique + "C");
        long newVenueId = createVenue(adminToken, buildingId, unique + "D");
        long templateId = createTemplate(adminToken, unique);
        long occurrenceId = createOneOffOccurrence(adminToken, templateId, oldVenueId, "幂等改期活动" + unique, startTime, endTime, 6, 1, "occ-reschedule-idem-plan-" + unique);

        Map<String, Object> requestBody = Map.of(
                "newVenueId", newVenueId,
                "newStartTime", newStartTime.toString(),
                "newEndTime", newEndTime.toString(),
                "reason", "统一调课",
                "notifyUsers", false,
                "clientRequestId", "occ-reschedule-body-" + unique
        );

        MvcResult firstResult = mockMvc.perform(patch("/api/admin/activity-occurrences/{occurrenceId}/reschedule", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstResult);
        JsonNode firstData = readData(firstResult);

        MvcResult replayResult = mockMvc.perform(patch("/api/admin/activity-occurrences/{occurrenceId}/reschedule", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(replayResult);
        JsonNode replayData = readData(replayResult);
        assertEquals(firstData.toString(), replayData.toString());

        MvcResult conflictResult = mockMvc.perform(patch("/api/admin/activity-occurrences/{occurrenceId}/reschedule", occurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .header(RequestTraceContext.REQUEST_ID_HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "newVenueId", newVenueId,
                                "newStartTime", newStartTime.plusDays(1).toString(),
                                "newEndTime", newEndTime.plusDays(1).toString(),
                                "reason", "错误复用请求号",
                                "notifyUsers", false,
                                "clientRequestId", "occ-reschedule-body-" + unique
                        ))))
                .andExpect(status().isConflict())
                .andReturn();
        assertFailureEnvelope(conflictResult, ErrorCodes.RESOURCE_CONFLICT, "X-Request-Id 已被其他请求占用，请更换后重试");
    }

    @Test
    void adminOccurrenceReplaceShouldCreateNewOccurrenceAndMigrateBookings() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime startTime = LocalDateTime.now().plusDays(17).withHour(9).withMinute(30).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plusHours(2);
        LocalDateTime replacementStartTime = startTime.plusDays(2);
        LocalDateTime replacementEndTime = endTime.plusDays(2);

        long buildingId = createBuilding(adminToken, unique);
        long oldVenueId = createVenue(adminToken, buildingId, unique + "E");
        long newVenueId = createVenue(adminToken, buildingId, unique + "F");
        long oldTemplateId = createTemplate(adminToken, unique + "OLD");
        long newTemplateId = createTemplate(adminToken, unique + "NEW");
        long oldOccurrenceId = createOneOffOccurrence(adminToken, oldTemplateId, oldVenueId, "原课程" + unique, startTime, endTime, 2, 1, "occ-replace-plan-" + unique);

        String firstElderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "赵阿姨" + unique);
        String secondElderToken = registerApprovedElderAndGetToken(adminToken, uniquePhone(), "孙阿姨" + unique);

        MvcResult firstBookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(firstElderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", oldOccurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "occ-replace-book-a-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(firstBookingResult);
        assertEquals("BOOKED", readData(firstBookingResult).get("bookingStatus").asText());

        MvcResult secondBookingResult = mockMvc.perform(post("/api/user/activity-bookings")
                        .header("Authorization", bearer(secondElderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "occurrenceId", oldOccurrenceId,
                                "seatCount", 1,
                                "clientRequestId", "occ-replace-book-b-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(secondBookingResult);
        assertEquals("BOOKED", readData(secondBookingResult).get("bookingStatus").asText());

        MvcResult replaceResult = mockMvc.perform(post("/api/admin/activity-occurrences/{occurrenceId}/replace", oldOccurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "replacementMode", "CANCEL_OLD_AND_CREATE_NEW",
                                "newOccurrence", Map.of(
                                        "templateId", newTemplateId,
                                        "title", "政府专题讲座" + unique,
                                        "venueId", newVenueId,
                                        "startTime", replacementStartTime.toString(),
                                        "endTime", replacementEndTime.toString(),
                                        "capacityTotal", 2
                                ),
                                "reason", "政府部门临时使用",
                                "notifyUsers", true,
                                "clientRequestId", "occ-replace-" + unique
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(replaceResult);
        JsonNode replaceData = readData(replaceResult);
        long newOccurrenceId = replaceData.get("newOccurrenceId").asLong();
        assertNotEquals(oldOccurrenceId, newOccurrenceId);
        assertEquals("FULL", replaceData.get("oldOccurrenceStatus").asText());
        assertEquals(2, replaceData.get("migratedBookingCount").asInt());
        assertTrue(replaceData.get("notified").asBoolean());

        MvcResult oldDetailResult = mockMvc.perform(get("/api/admin/activity-occurrences/{occurrenceId}", oldOccurrenceId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(oldDetailResult);
        JsonNode oldDetail = readData(oldDetailResult);
        assertEquals("CANCELLED", oldDetail.get("status").asText());
        assertEquals(0, oldDetail.get("bookings").size());

        MvcResult newDetailResult = mockMvc.perform(get("/api/admin/activity-occurrences/{occurrenceId}", newOccurrenceId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(newDetailResult);
        JsonNode newDetail = readData(newDetailResult);
        assertEquals("政府专题讲座" + unique, newDetail.get("title").asText());
        assertEquals(newVenueId, newDetail.get("venueId").asLong());
        assertEquals("FULL", newDetail.get("status").asText());

        MvcResult newBookingListResult = mockMvc.perform(get("/api/admin/activity-occurrences/{occurrenceId}/bookings", newOccurrenceId)
                        .header("Authorization", bearer(adminToken))
                        .param("page", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(newBookingListResult);
        JsonNode newBookingList = readData(newBookingListResult);
        assertEquals(2, newBookingList.get("total").asInt());
        assertEquals("BOOKED", newBookingList.get("records").get(0).get("bookingStatus").asText());
        assertEquals("BOOKED", newBookingList.get("records").get(1).get("bookingStatus").asText());
    }

    @Test
    void activityOccurrenceQueryValidationShouldRejectInvalidStatus() throws Exception {
        String adminToken = loginAndGetToken("admin", "Admin@123456");

        MvcResult result = mockMvc.perform(get("/api/admin/activity-occurrences")
                        .header("Authorization", bearer(adminToken))
                        .param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFailureEnvelope(result, ErrorCodes.INVALID_PARAM, "status取值不合法");
    }

    private long createBuilding(String adminToken, String unique) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/buildings")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "buildingCode", "BLD" + unique,
                                "buildingName", "A座" + unique,
                                "campusCode", "MAIN",
                                "address", "综合楼北侧",
                                "floorCount", 5
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        JsonNode building = readData(result);
        return building.get("id").asLong();
    }

    private long createVenue(String adminToken, long buildingId, String unique) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/venues")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("buildingId", buildingId),
                                Map.entry("floorNo", 3),
                                Map.entry("floorLabel", "3层"),
                                Map.entry("roomNo", "A303-" + unique),
                                Map.entry("doorplateNo", "A303-" + unique),
                                Map.entry("name", "舞蹈教室" + unique),
                                Map.entry("type", "DANCE"),
                                Map.entry("capacity", 30),
                                Map.entry("location", "东区三层"),
                                Map.entry("openTime", "08:00"),
                                Map.entry("closeTime", "20:00"),
                                Map.entry("supportsRecurring", 1)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        JsonNode venue = readData(result);
        return venue.get("id").asLong();
    }

    private long createTemplate(String adminToken, String unique) throws Exception {
        return createTemplate(adminToken, unique, null);
    }

    private long createTemplate(String adminToken, String unique, Long bookingRuleId) throws Exception {
        return createTemplate(adminToken, unique, bookingRuleId, "SPORT");
    }

    private long createTemplate(String adminToken, String unique, Long bookingRuleId, String category) throws Exception {
        Map<String, Object> request = new java.util.LinkedHashMap<>();
        request.put("templateCode", "TMP" + unique);
        request.put("name", "舞蹈模板" + unique);
        request.put("category", category);
        request.put("bookingRuleId", bookingRuleId);
        request.put("defaultCapacity", 20);
        request.put("defaultDurationMinutes", 120);
        request.put("allowWaiting", 1);
        request.put("bookingOpenMinutesBefore", 10080);
        request.put("bookingCloseMinutesBefore", 0);
        request.put("cancelDeadlineMinutesBefore", 0);
        request.put("status", 1);
        MvcResult result = mockMvc.perform(post("/api/admin/activity-templates")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        JsonNode template = readData(result);
        return template.get("id").asLong();
    }

    private long createOneOffOccurrence(String adminToken,
                                        long templateId,
                                        long venueId,
                                        String title,
                                        LocalDateTime startTime,
                                        LocalDateTime endTime,
                                        int capacityTotal,
                                        int allowWaiting,
                                        String clientRequestId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/activity-plans/one-off")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("templateId", templateId),
                                Map.entry("title", title),
                                Map.entry("venueId", venueId),
                                Map.entry("capacityTotal", capacityTotal),
                                Map.entry("allowWaiting", allowWaiting),
                                Map.entry("bookingOpenMinutesBefore", 43200),
                                Map.entry("bookingCloseMinutesBefore", 0),
                                Map.entry("cancelDeadlineMinutesBefore", 0),
                                Map.entry("startTime", startTime.toString()),
                                Map.entry("endTime", endTime.toString()),
                                Map.entry("clientRequestId", clientRequestId)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        return readData(result).get("occurrenceIds").get(0).asLong();
    }

    private long createBookingRule(String adminToken, String ruleName, String approvalMode) throws Exception {
        return createBookingRule(adminToken, ruleName, approvalMode, 1, 1, 0, 0, 1, 7, 120, 1);
    }

    private long createBookingRule(String adminToken,
                                   String ruleName,
                                   String approvalMode,
                                   int allowWaiting,
                                   int allowCancel,
                                   int allowUserOverlapBooking,
                                   int allowGroupBooking,
                                   int maxGroupSize,
                                   int advanceBookingDays,
                                   int cancelDeadlineMinutes,
                                   int statusValue) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/booking-rules")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("ruleName", ruleName),
                                Map.entry("advanceBookingDays", advanceBookingDays),
                                Map.entry("maxBookingPerUserPerDay", 2),
                                Map.entry("maxBookingPerUserPerWeek", 5),
                                Map.entry("allowWaiting", allowWaiting),
                                Map.entry("allowCancel", allowCancel),
                                Map.entry("cancelDeadlineMinutes", cancelDeadlineMinutes),
                                Map.entry("realNameRequired", 1),
                                Map.entry("approvalMode", approvalMode),
                                Map.entry("allowUserOverlapBooking", allowUserOverlapBooking),
                                Map.entry("allowGroupBooking", allowGroupBooking),
                                Map.entry("maxGroupSize", maxGroupSize),
                                Map.entry("status", statusValue),
                                Map.entry("description", "测试预约规则")
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        return readData(result).get("id").asLong();
    }

    private String registerElderAndGetToken(String mobile, String realName) throws Exception {
        String code = sendSmsCode(mobile);
        MvcResult result = mockMvc.perform(post("/api/auth/sms/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", mobile,
                                "smsCode", code,
                                "realName", realName,
                                "gender", "MALE",
                                "birthDate", "1956-01-01",
                                "formerUnit", "老干部活动中心",
                                "rankLevel", "一级调研员"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        JsonNode data = readData(result);
        return data.get("token").asText();
    }

    private String registerApprovedElderAndGetToken(String adminToken, String mobile, String realName) throws Exception {
        String elderToken = registerElderAndGetToken(mobile, realName);
        MvcResult profileResult = mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", bearer(elderToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(profileResult);
        JsonNode profileData = readData(profileResult);
        long elderUserId = profileData.hasNonNull("userId")
                ? profileData.get("userId").asLong()
                : profileData.get("id").asLong();

        MvcResult approveResult = mockMvc.perform(patch("/api/admin/elder-users/{id}/approve", elderUserId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "reason", "测试自动审核通过"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(approveResult);
        return elderToken;
    }

    private String sendSmsCode(String mobile) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mobile", mobile,
                                "scene", "REGISTER"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertSuccessEnvelope(result);
        JsonNode data = readData(result);
        return data.get("debugCode").asText();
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

    private JsonNode findTemplateById(JsonNode templates, long templateId) {
        JsonNode records = templates.has("records") ? templates.get("records") : templates;
        for (JsonNode template : records) {
            if (template.path("id").asLong() == templateId) {
                return template;
            }
        }
        throw new IllegalStateException("未找到活动模板: " + templateId);
    }

    private JsonNode findPlanById(JsonNode plans, long planId) {
        for (JsonNode plan : plans) {
            if (plan.path("planId").asLong() == planId) {
                return plan;
            }
        }
        throw new IllegalStateException("未找到活动计划: " + planId);
    }

    private JsonNode findOccurrenceById(JsonNode occurrences, long occurrenceId) {
        for (JsonNode occurrence : occurrences) {
            if (occurrence.path("occurrenceId").asLong() == occurrenceId) {
                return occurrence;
            }
        }
        throw new IllegalStateException("未找到活动场次: " + occurrenceId);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String mondayOf(LocalDate date) {
        return date.minusDays(date.getDayOfWeek().getValue() - 1L).toString();
    }

    private String uniquePhone() {
        String suffix = String.valueOf(Math.abs(UUID.randomUUID().hashCode()));
        suffix = (suffix + "00000000").substring(0, 8);
        return "139" + suffix;
    }
}
