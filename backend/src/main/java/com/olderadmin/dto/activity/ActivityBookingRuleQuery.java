package com.olderadmin.dto.activity;

import com.olderadmin.dto.common.BasePageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ActivityBookingRuleQuery extends BasePageQuery {
    private String keyword = "";
    private String approvalMode = "";
    private Integer status;
}
