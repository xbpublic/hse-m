package com.olderadmin.dto.facility;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class VenueBlockRequest {

    @NotNull(message = "场地ID不能为空")
    private Long venueId;

    @NotBlank(message = "封场类型不能为空")
    @Size(max = 30, message = "封场类型长度不能超过 30")
    private String blockType;

    @NotBlank(message = "封场名称不能为空")
    @Size(max = 100, message = "封场名称长度不能超过 100")
    private String blockName;

    @NotNull(message = "封场开始时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "封场结束时间不能为空")
    private LocalDateTime endTime;

    @Size(max = 500, message = "封场原因长度不能超过 500")
    private String reason;

    @Size(max = 64, message = "clientRequestId长度不能超过 64")
    private String clientRequestId;
}
