package com.olderadmin.dto.activity;

import com.olderadmin.dto.common.BasePageQuery;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
public class ActivityOccurrenceQuery extends BasePageQuery {

    private Long planId;
    private Long templateId;
    private Long venueId;

    @Pattern(regexp = "^$|DRAFT|PUBLISHED|FULL|LOCKED|CANCELLED|FINISHED", message = "status取值不合法")
    private String status = "";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;

    private String keyword = "";
}
