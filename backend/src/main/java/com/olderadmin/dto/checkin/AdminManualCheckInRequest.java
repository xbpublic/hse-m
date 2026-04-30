package com.olderadmin.dto.checkin;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminManualCheckInRequest {

    @Size(max = 64, message = "deviceId长度不能超过64")
    private String deviceId;

    @Size(max = 64, message = "gateCode长度不能超过64")
    private String gateCode;

    @Size(max = 300, message = "remark长度不能超过300")
    private String remark;

    @Size(max = 64, message = "clientRequestId长度不能超过64")
    private String clientRequestId;
}
