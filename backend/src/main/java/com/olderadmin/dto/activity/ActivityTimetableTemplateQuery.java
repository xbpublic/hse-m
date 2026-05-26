package com.olderadmin.dto.activity;

import com.olderadmin.dto.common.BasePageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ActivityTimetableTemplateQuery extends BasePageQuery {
    private String keyword = "";
    private String status;
}
