package com.olderadmin.dto.activity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ActivityOccurrenceCancelRequest {

    @NotBlank(message = "cancelReason不能为空")
    @Size(max = 500, message = "cancelReason长度不能超过 500")
    private String cancelReason;

    private Boolean notifyUsers;

    @Size(max = 64, message = "clientRequestId长度不能超过 64")
    private String clientRequestId;
}
