package com.olderadmin.dto.activity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ActivityPlanStatusChangeRequest {

    @NotBlank(message = "planStatus不能为空")
    @Pattern(regexp = "ACTIVE|PAUSED|CANCELLED", message = "planStatus取值不合法")
    private String planStatus;

    @Size(max = 500, message = "备注长度不能超过 500")
    private String remark;

    @Size(max = 64, message = "clientRequestId长度不能超过 64")
    private String clientRequestId;
}
