package com.olderadmin.dto.activity;

import com.olderadmin.dto.common.BasePageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
public class UserActivityOccurrenceQuery extends BasePageQuery {

    private Long venueId;

    private Long templateId;

    private String category = "";

    private String keyword = "";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;

    private boolean onlyBookable = false;
}
