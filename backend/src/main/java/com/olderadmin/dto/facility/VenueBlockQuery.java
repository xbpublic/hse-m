package com.olderadmin.dto.facility;

import com.olderadmin.dto.common.BasePageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
public class VenueBlockQuery extends BasePageQuery {
    private String keyword = "";
    private Long venueId;
    private String blockType = "";
    private Integer status;
    private LocalDate startDate;
    private LocalDate endDate;
}
