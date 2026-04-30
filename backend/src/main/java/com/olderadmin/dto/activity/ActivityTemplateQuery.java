package com.olderadmin.dto.activity;

import com.olderadmin.dto.common.BasePageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ActivityTemplateQuery extends BasePageQuery {

    private String keyword = "";

    private String category = "";

    private Long bookingRuleId;

    @Min(value = 0, message = "status取值不合法")
    @Max(value = 1, message = "status取值不合法")
    private Integer status;
}
