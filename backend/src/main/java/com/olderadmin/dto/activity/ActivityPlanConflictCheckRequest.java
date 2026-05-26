package com.olderadmin.dto.activity;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class ActivityPlanConflictCheckRequest {

    @NotBlank(message = "编排模式不能为空")
    @Pattern(regexp = "ONE_OFF|RECURRING", message = "编排模式取值不合法")
    @Size(max = 20, message = "编排模式长度不能超过 20")
    private String mode;

    @NotNull(message = "活动模板ID不能为空")
    private Long templateId;

    @Size(max = 120, message = "活动标题长度不能超过 120")
    private String title;

    @NotNull(message = "场地ID不能为空")
    private Long venueId;

    private Long timetableTemplateId;

    private Long timetableSlotId;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private LocalDate startDate;

    private LocalDate endDate;

    @Pattern(regexp = "([01]?\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?", message = "开始时间格式不正确")
    @Size(max = 8, message = "开始时间格式长度不能超过 8")
    private String startClock;

    @Pattern(regexp = "([01]?\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?", message = "结束时间格式不正确")
    @Size(max = 8, message = "结束时间格式长度不能超过 8")
    private String endClock;

    private List<@NotNull(message = "星期值不能为空") @Min(value = 1, message = "星期取值必须在1到7之间") @Max(value = 7, message = "星期取值必须在1到7之间") Integer> daysOfWeek;

    @Size(max = 64, message = "讲师姓名长度不能超过 64")
    private String instructorName;
}
