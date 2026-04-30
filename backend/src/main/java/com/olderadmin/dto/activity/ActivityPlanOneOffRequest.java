package com.olderadmin.dto.activity;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ActivityPlanOneOffRequest {

    @NotNull(message = "活动模板ID不能为空")
    private Long templateId;

    private Long bookingRuleId;

    @Size(max = 120, message = "计划名称长度不能超过 120")
    private String title;

    @NotNull(message = "场地ID不能为空")
    private Long venueId;

    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endTime;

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

    @Size(max = 64, message = "clientRequestId长度不能超过 64")
    private String clientRequestId;
}
