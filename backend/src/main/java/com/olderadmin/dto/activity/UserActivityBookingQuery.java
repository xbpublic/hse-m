package com.olderadmin.dto.activity;

import com.olderadmin.dto.common.BasePageQuery;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
public class UserActivityBookingQuery extends BasePageQuery {

    @Pattern(regexp = "^$|BOOKED|WAITING|CANCELLED|CHECKED_IN", message = "bookingStatus取值不合法")
    private String bookingStatus = "";

    private String keyword = "";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;
}
