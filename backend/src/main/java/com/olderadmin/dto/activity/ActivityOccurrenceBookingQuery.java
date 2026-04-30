package com.olderadmin.dto.activity;

import com.olderadmin.dto.common.BasePageQuery;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ActivityOccurrenceBookingQuery extends BasePageQuery {

    @Pattern(regexp = "^$|BOOKED|WAITING|CANCELLED|CHECKED_IN", message = "bookingStatus取值不合法")
    private String bookingStatus = "";

    private String keyword = "";
}
