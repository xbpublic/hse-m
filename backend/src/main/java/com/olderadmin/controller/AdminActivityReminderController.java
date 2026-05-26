package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.model.WechatSubscriptionSendLog;
import com.olderadmin.repository.WechatSubscriptionSendLogRepository;
import com.olderadmin.service.WechatActivityReminderService;
import jakarta.persistence.criteria.Predicate;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/admin/activity-reminders")
@RequiredArgsConstructor
public class AdminActivityReminderController {

    private final WechatActivityReminderService wechatActivityReminderService;
    private final WechatSubscriptionSendLogRepository sendLogRepository;

    @GetMapping("/send-logs")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<PageResponse<WechatSubscriptionSendLog>> sendLogs(@RequestParam(defaultValue = "1") int page,
                                                                         @RequestParam(defaultValue = "20") int size,
                                                                         @RequestParam(required = false) String reminderDate,
                                                                         @RequestParam(required = false) String reminderType,
                                                                         @RequestParam(required = false) String sendStatus,
                                                                         @RequestParam(required = false) Long userId,
                                                                         @RequestParam(required = false) Long bookingId) {
        Pageable pageable = PageRequest.of(Math.max(page, 1) - 1, Math.max(size, 1), Sort.by(Sort.Direction.DESC, "id"));
        Page<WechatSubscriptionSendLog> records = sendLogRepository.findAll(buildSpecification(reminderDate, reminderType, sendStatus, userId, bookingId), pageable);
        return ApiResponse.ok(PageResponse.from(records));
    }

    @PostMapping("/run")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ApiResponse<WechatActivityReminderService.ReminderRunSummary> run(@RequestBody RunReminderRequest request) {
        String reminderType = StringUtils.hasText(request.getReminderType()) ? request.getReminderType() : "TODAY";
        LocalDate reminderDate = StringUtils.hasText(request.getReminderDate())
                ? LocalDate.parse(request.getReminderDate())
                : ("TOMORROW".equalsIgnoreCase(reminderType) ? LocalDate.now().plusDays(1) : LocalDate.now());
        return ApiResponse.ok(wechatActivityReminderService.sendReminders(reminderType, reminderDate));
    }

    private Specification<WechatSubscriptionSendLog> buildSpecification(String reminderDate,
                                                                        String reminderType,
                                                                        String sendStatus,
                                                                        Long userId,
                                                                        Long bookingId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (StringUtils.hasText(reminderDate)) {
                predicates.add(cb.equal(root.get("reminderDate"), LocalDate.parse(reminderDate)));
            }
            if (StringUtils.hasText(reminderType)) {
                predicates.add(cb.equal(root.get("reminderType"), reminderType.toUpperCase()));
            }
            if (StringUtils.hasText(sendStatus)) {
                predicates.add(cb.equal(root.get("sendStatus"), sendStatus.toUpperCase()));
            }
            if (userId != null) {
                predicates.add(cb.equal(root.get("userId"), userId));
            }
            if (bookingId != null) {
                predicates.add(cb.equal(root.get("bookingId"), bookingId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Data
    public static class RunReminderRequest {
        private String reminderType;
        private String reminderDate;
    }
}
