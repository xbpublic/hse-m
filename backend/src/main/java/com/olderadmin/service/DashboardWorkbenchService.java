package com.olderadmin.service;

import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.repository.NotificationRepository;
import com.olderadmin.repository.ReservationRepository;
import com.olderadmin.repository.UserAccountRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardWorkbenchService {

    private static final List<String> SCHEDULE_ATTENTION_STATUSES = List.of("DRAFT", "LOCKED", "CANCELLED");

    private final UserAccountRepository userAccountRepository;
    private final ReservationRepository reservationRepository;
    private final ActivityOccurrenceRepository activityOccurrenceRepository;
    private final NotificationRepository notificationRepository;

    public WorkbenchOverview overview() {
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);

        Map<String, WorkbenchCard> cards = Map.of(
                "userAudit", new WorkbenchCard(
                        "待处理",
                        userAccountRepository.countByUserTypeAndVerifyStatus("ELDER", "PENDING"),
                        "条",
                        "今日新增",
                        userAccountRepository.countByUserTypeAndVerifyStatusAndCreatedAtBetween("ELDER", "PENDING", todayStart, tomorrowStart),
                        "/elder-users?verifyStatus=PENDING"
                ),
                "reservationReview", new WorkbenchCard(
                        "今日",
                        reservationRepository.countByStartTimeBetween(todayStart, tomorrowStart),
                        "笔",
                        "待确认",
                        reservationRepository.countByStatus("PENDING"),
                        "/reservations?status=PENDING"
                ),
                "scheduleEdit", new WorkbenchCard(
                        "本周",
                        activityOccurrenceRepository.countByOccurrenceDateBetweenAndOccurrenceStatusIn(weekStart, weekEnd, SCHEDULE_ATTENTION_STATUSES),
                        "项",
                        "课程总数",
                        activityOccurrenceRepository.countByOccurrenceDateBetween(weekStart, weekEnd),
                        "/activity-schedules?tab=timetable"
                ),
                "contentPush", new WorkbenchCard(
                        "通知",
                        notificationRepository.count(),
                        "条",
                        "今日发布",
                        notificationRepository.countByPublishTimeBetween(todayStart, tomorrowStart),
                        "/notifications?action=create"
                ),
                "bigScreen", new WorkbenchCard(
                        "模拟",
                        1,
                        "版",
                        "待发布",
                        1,
                        "/big-screen"
                )
        );

        return new WorkbenchOverview(LocalDateTime.now(), cards);
    }

    @Data
    public static class WorkbenchOverview {
        private final LocalDateTime updatedAt;
        private final Map<String, WorkbenchCard> cards;
    }

    @Data
    public static class WorkbenchCard {
        private final String status;
        private final long primaryValue;
        private final String primaryUnit;
        private final String secondaryLabel;
        private final long secondaryValue;
        private final String targetPath;
    }
}
