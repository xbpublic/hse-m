package com.olderadmin.dto.activity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class ActivityTimetableTemplateRequest {

    @NotBlank(message = "课程表模板编码不能为空")
    @Size(max = 40, message = "课程表模板编码长度不能超过 40")
    private String templateCode;

    @NotBlank(message = "课程表模板名称不能为空")
    @Size(max = 100, message = "课程表模板名称长度不能超过 100")
    private String templateName;

    @Pattern(regexp = "ENABLED|DISABLED", message = "课程表模板状态不合法")
    private String status = "ENABLED";

    @Size(max = 500, message = "课程表模板说明长度不能超过 500")
    private String description;

    @Valid
    private List<SlotRequest> slots = new ArrayList<>();

    @Data
    public static class SlotRequest {
        private Long id;

        @NotBlank(message = "时段分组不能为空")
        @Size(max = 40, message = "时段分组长度不能超过 40")
        private String periodName;

        @NotBlank(message = "节次名称不能为空")
        @Size(max = 80, message = "节次名称长度不能超过 80")
        private String slotName;

        private LocalTime startClock;

        private LocalTime endClock;

        private Integer sortOrder;

        @Pattern(regexp = "ENABLED|DISABLED", message = "课程表时段状态不合法")
        private String status = "ENABLED";
    }
}
