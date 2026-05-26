package com.olderadmin.dto.activity;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class ActivityPlanRecurringRequest {

    @NotNull(message = "活动模板ID不能为空")
    private Long templateId;

    private Long bookingRuleId;

    @Size(max = 120, message = "计划名称长度不能超过 120")
    private String title;

    @NotNull(message = "场地ID不能为空")
    private Long venueId;

    private Long timetableTemplateId;

    private Long timetableSlotId;

    @NotNull(message = "开始日期不能为空")
    private LocalDate startDate;

    @NotNull(message = "结束日期不能为空")
    private LocalDate endDate;

    @Pattern(regexp = "([01]?\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?", message = "开始时间格式不正确")
    @Size(max = 8, message = "开始时间格式长度不能超过 8")
    private String startClock;

    @Pattern(regexp = "([01]?\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?", message = "结束时间格式不正确")
    @Size(max = 8, message = "结束时间格式长度不能超过 8")
    private String endClock;

    private List<@NotNull(message = "星期值不能为空") @Min(value = 1, message = "星期取值必须在1到7之间") @Max(value = 7, message = "星期取值必须在1到7之间") Integer> daysOfWeek;

    @Min(value = 1, message = "场次容量必须大于 0")
    @Max(value = 10000, message = "场次容量不能超过 10000")
    private Integer capacityTotal;

    @Min(value = 0, message = "是否允许候补取值不合法")
    @Max(value = 1, message = "是否允许候补取值不合法")
    private Integer allowWaiting;

    @Min(value = 0, message = "预约开放提前分钟数不能小于 0")
    @Max(value = 525600, message = "预约开放提前分钟数不能超过 525600")
    private Integer bookingOpenMinutesBefore;

    @Min(value = 0, message = "预约截止提前分钟数不能小于 0")
    @Max(value = 525600, message = "预约截止提前分钟数不能超过 525600")
    private Integer bookingCloseMinutesBefore;

    @Min(value = 0, message = "取消截止提前分钟数不能小于 0")
    @Max(value = 525600, message = "取消截止提前分钟数不能超过 525600")
    private Integer cancelDeadlineMinutesBefore;

    @Pattern(regexp = "DRAFT|PUBLISHED", message = "创建计划时发布状态仅支持 DRAFT 或 PUBLISHED")
    @Size(max = 20, message = "发布状态长度不能超过 20")
    private String publishStatus;

    @Size(max = 64, message = "讲师姓名长度不能超过 64")
    private String instructorName;

    @Size(max = 64, message = "组织人姓名长度不能超过 64")
    private String organizerName;

    @Size(max = 500, message = "活动须知长度不能超过 500")
    private String notice;

    @Size(max = 500, message = "备注长度不能超过 500")
    private String remark;

    private Boolean skipConflicts;

    @Size(max = 64, message = "clientRequestId长度不能超过 64")
    private String clientRequestId;
}
