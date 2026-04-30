package com.olderadmin.dto.activity;

import com.olderadmin.dto.common.BasePageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import jakarta.validation.constraints.Pattern;

@Data
@EqualsAndHashCode(callSuper = true)
public class ActivityPlanQuery extends BasePageQuery {

    private String keyword = "";

    @Pattern(regexp = "^$|ONE_OFF|RECURRING", message = "planType取值不合法")
    private String planType = "";

    private Long templateId;
    private Long venueId;

    @Pattern(regexp = "^$|ACTIVE|PAUSED|CANCELLED|FINISHED", message = "planStatus取值不合法")
    private String planStatus = "";

    @Pattern(regexp = "^$|DRAFT|PUBLISHED|OFFLINE", message = "publishStatus取值不合法")
    private String publishStatus = "";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;
}
