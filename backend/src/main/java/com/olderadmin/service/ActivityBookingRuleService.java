package com.olderadmin.service;

import com.olderadmin.common.PageResponse;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.dto.activity.ActivityBookingRuleQuery;
import com.olderadmin.dto.activity.ActivityBookingRuleRequest;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityBookingRule;
import com.olderadmin.repository.ActivityBookingRuleRepository;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.repository.ActivityPlanRepository;
import com.olderadmin.repository.ActivityTemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ActivityBookingRuleService {

    private static final List<String> SUPPORTED_APPROVAL_MODES = List.of("AUTO", "MANUAL");

    private final ActivityBookingRuleRepository activityBookingRuleRepository;
    private final ActivityTemplateRepository activityTemplateRepository;
    private final ActivityPlanRepository activityPlanRepository;
    private final ActivityOccurrenceRepository activityOccurrenceRepository;

    public PageResponse<ActivityBookingRule> list(ActivityBookingRuleQuery query) {
        String keyword = safeText(query.getKeyword());
        String approvalMode = safeText(query.getApprovalMode()).toUpperCase();
        List<ActivityBookingRule> filtered = activityBookingRuleRepository.findAll().stream()
                .filter(item -> keyword.isBlank()
                        || contains(item.getRuleName(), keyword)
                        || contains(item.getDescription(), keyword))
                .filter(item -> approvalMode.isBlank() || approvalMode.equalsIgnoreCase(item.getApprovalMode()))
                .filter(item -> query.getStatus() == null || query.getStatus().equals(item.getStatus()))
                .sorted(Comparator.comparing(ActivityBookingRule::getStatus, Comparator.nullsLast(Integer::compareTo)).reversed()
                        .thenComparing(ActivityBookingRule::getId, Comparator.reverseOrder()))
                .toList();
        return paginate(filtered, query.currentPage(), query.currentPageSize());
    }

    public Optional<ActivityBookingRule> listById(Long id) {
        return activityBookingRuleRepository.findById(id);
    }

    public ActivityBookingRule requireEnabledRule(Long id, String scene) {
        ActivityBookingRule rule = activityBookingRuleRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_NOT_FOUND, "预约规则不存在"));
        if (rule.getStatus() == null || rule.getStatus() != 1) {
            throw new BizException(HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_DISABLED, "预约规则已停用，不可用于" + scene);
        }
        return rule;
    }

    @Transactional
    public ActivityBookingRule create(ActivityBookingRuleRequest request) {
        ActivityBookingRule entity = new ActivityBookingRule();
        apply(entity, request, null);
        return activityBookingRuleRepository.save(entity);
    }

    @Transactional
    public ActivityBookingRule update(Long id, ActivityBookingRuleRequest request) {
        ActivityBookingRule entity = activityBookingRuleRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_NOT_FOUND, "预约规则不存在"));
        apply(entity, request, id);
        return activityBookingRuleRepository.save(entity);
    }

    @Transactional
    public ActivityBookingRule delete(Long id) {
        ActivityBookingRule entity = activityBookingRuleRepository.findById(id)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND,
                        ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_NOT_FOUND, "预约规则不存在"));
        if (activityTemplateRepository.existsByBookingRuleId(id)
                || activityPlanRepository.existsByBookingRuleId(id)
                || activityOccurrenceRepository.existsByBookingRuleId(id)) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_REFERENCED, "预约规则已被模板或计划引用，不可删除");
        }
        activityBookingRuleRepository.delete(entity);
        return entity;
    }

    private void apply(ActivityBookingRule entity, ActivityBookingRuleRequest request, Long currentId) {
        String ruleName = trimToNull(request.getRuleName());
        if (ruleName == null) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "预约规则名称不能为空");
        }
        activityBookingRuleRepository.findByRuleName(ruleName)
                .filter(item -> currentId == null || !item.getId().equals(currentId))
                .ifPresent(item -> {
                    throw new BizException(HttpStatus.CONFLICT,
                            ErrorCodes.ACTIVITY_PLAN_BOOKING_RULE_NAME_DUPLICATED, "预约规则名称已存在");
                });

        validateBinaryFlag(request.getAllowWaiting(), "是否允许候补标记不合法");
        validateBinaryFlag(request.getAllowCancel(), "是否允许取消标记不合法");
        validateBinaryFlag(request.getRealNameRequired(), "是否要求实名标记不合法");
        validateBinaryFlag(request.getAllowUserOverlapBooking(), "是否允许时间冲突预约标记不合法");
        validateBinaryFlag(request.getAllowGroupBooking(), "是否允许团体预约标记不合法");
        validateBinaryFlag(request.getStatus(), "预约规则状态不合法");

        String approvalMode = trimToNull(request.getApprovalMode());
        if (approvalMode == null) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "审批模式不能为空");
        }
        String normalizedApprovalMode = approvalMode.toUpperCase();
        if (!SUPPORTED_APPROVAL_MODES.contains(normalizedApprovalMode)) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "审批模式仅支持 AUTO 或 MANUAL");
        }

        int dailyLimit = defaultIfNull(request.getMaxBookingPerUserPerDay(), 2);
        int weeklyLimit = defaultIfNull(request.getMaxBookingPerUserPerWeek(), 5);
        if (weeklyLimit < dailyLimit) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "用户单周预约上限不能小于单日预约上限");
        }

        int allowCancel = defaultIfNull(request.getAllowCancel(), 1);
        int cancelDeadlineMinutes = allowCancel == 0 ? 0 : defaultIfNull(request.getCancelDeadlineMinutes(), 120);
        int allowGroupBooking = defaultIfNull(request.getAllowGroupBooking(), 0);
        int maxGroupSize = allowGroupBooking == 0 ? 1 : defaultIfNull(request.getMaxGroupSize(), 1);
        if (maxGroupSize <= 0) {
            throw new BizException(ErrorCodes.INVALID_PARAM, "团体预约人数上限必须大于 0");
        }

        entity.setRuleName(ruleName);
        entity.setAdvanceBookingDays(defaultIfNull(request.getAdvanceBookingDays(), 7));
        entity.setMaxBookingPerUserPerDay(dailyLimit);
        entity.setMaxBookingPerUserPerWeek(weeklyLimit);
        entity.setAllowWaiting(defaultIfNull(request.getAllowWaiting(), 1));
        entity.setAllowCancel(allowCancel);
        entity.setCancelDeadlineMinutes(cancelDeadlineMinutes);
        entity.setRealNameRequired(defaultIfNull(request.getRealNameRequired(), 1));
        entity.setApprovalMode(normalizedApprovalMode);
        entity.setAllowUserOverlapBooking(defaultIfNull(request.getAllowUserOverlapBooking(), 0));
        entity.setAllowGroupBooking(allowGroupBooking);
        entity.setMaxGroupSize(maxGroupSize);
        entity.setStatus(defaultIfNull(request.getStatus(), 1));
        entity.setDescription(trimToNull(request.getDescription()));
    }

    private void validateBinaryFlag(Integer value, String message) {
        if (value != null && value != 0 && value != 1) {
            throw new BizException(ErrorCodes.INVALID_PARAM, message);
        }
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Integer defaultIfNull(Integer value, Integer defaultValue) {
        return value == null ? defaultValue : value;
    }

    private <T> PageResponse<T> paginate(List<T> source, int page, int pageSize) {
        int fromIndex = Math.max((page - 1) * pageSize, 0);
        int toIndex = Math.min(fromIndex + pageSize, source.size());
        List<T> records = fromIndex >= source.size() ? List.of() : source.subList(fromIndex, toIndex);
        return PageResponse.<T>builder()
                .records(records)
                .total(source.size())
                .page(page)
                .size(pageSize)
                .pageSize(pageSize)
                .build();
    }
}
