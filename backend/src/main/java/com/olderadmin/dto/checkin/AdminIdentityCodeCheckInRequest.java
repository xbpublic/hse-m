package com.olderadmin.dto.checkin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminIdentityCodeCheckInRequest {

    @NotBlank(message = "qrContent不能为空")
    @Size(max = 200, message = "qrContent长度不能超过200")
    private String qrContent;

    private Long bookingId;

    @NotBlank(message = "sceneCode不能为空")
    @Pattern(regexp = "ACTIVITY_CHECK_IN", message = "sceneCode取值不合法")
    private String sceneCode;

    @Size(max = 64, message = "deviceId长度不能超过64")
    private String deviceId;

    @Size(max = 100, message = "deviceName长度不能超过100")
    private String deviceName;

    @Size(max = 64, message = "gateCode长度不能超过64")
    private String gateCode;

    @Size(max = 300, message = "remark长度不能超过300")
    private String remark;

    @Size(max = 64, message = "clientRequestId长度不能超过64")
    private String clientRequestId;
}
