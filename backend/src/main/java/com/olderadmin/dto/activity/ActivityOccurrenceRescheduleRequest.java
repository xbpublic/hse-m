package com.olderadmin.dto.activity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ActivityOccurrenceRescheduleRequest {

    private Long newVenueId;

    @NotNull(message = "newStartTime不能为空")
    private LocalDateTime newStartTime;

    @NotNull(message = "newEndTime不能为空")
    private LocalDateTime newEndTime;

    @NotBlank(message = "reason不能为空")
    @Size(max = 500, message = "reason长度不能超过 500")
    private String reason;

    private Boolean notifyUsers;

    @Size(max = 64, message = "clientRequestId长度不能超过 64")
    private String clientRequestId;
}
