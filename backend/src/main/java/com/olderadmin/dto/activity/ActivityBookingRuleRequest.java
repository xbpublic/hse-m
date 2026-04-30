package com.olderadmin.dto.activity;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ActivityBookingRuleRequest {

    @NotBlank(message = "预约规则名称不能为空")
    @Size(max = 80, message = "预约规则名称长度不能超过 80")
    private String ruleName;

    @Min(value = 0, message = "可提前预约天数不能小于 0")
    @Max(value = 365, message = "可提前预约天数不能超过 365")
    private Integer advanceBookingDays;

    @Min(value = 1, message = "用户单日预约上限不能小于 1")
    @Max(value = 99, message = "用户单日预约上限不能超过 99")
    private Integer maxBookingPerUserPerDay;

    @Min(value = 1, message = "用户单周预约上限不能小于 1")
    @Max(value = 999, message = "用户单周预约上限不能超过 999")
    private Integer maxBookingPerUserPerWeek;

    private Integer allowWaiting;

    private Integer allowCancel;

    @Min(value = 0, message = "取消截止分钟数不能小于 0")
    @Max(value = 43200, message = "取消截止分钟数不能超过 43200")
    private Integer cancelDeadlineMinutes;

    private Integer realNameRequired;

    @NotBlank(message = "审批模式不能为空")
    @Size(max = 20, message = "审批模式长度不能超过 20")
    private String approvalMode;

    private Integer allowUserOverlapBooking;

    private Integer allowGroupBooking;

    @Min(value = 1, message = "团体预约人数上限不能小于 1")
    @Max(value = 999, message = "团体预约人数上限不能超过 999")
    private Integer maxGroupSize;

    private Integer status;

    @Size(max = 500, message = "规则说明长度不能超过 500")
    private String description;
}
