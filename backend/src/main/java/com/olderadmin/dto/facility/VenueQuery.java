package com.olderadmin.dto.facility;

import com.olderadmin.dto.common.BasePageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class VenueQuery extends BasePageQuery {
    private String keyword = "";
    private Long buildingId;
    private Integer status;
}
