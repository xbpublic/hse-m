package com.olderadmin.dto.activity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ActivityOccurrenceReplaceRequest {

    @NotBlank(message = "replacementMode不能为空")
    @Pattern(
            regexp = "CANCEL_OLD_AND_CREATE_NEW|MOVE_OLD_TO_NEW_TIME|MOVE_OLD_TO_NEW_VENUE",
            message = "replacementMode取值不合法")
    private String replacementMode;

    @Valid
    @NotNull(message = "newOccurrence不能为空")
    private NewOccurrence newOccurrence;

    @NotBlank(message = "reason不能为空")
    @Size(max = 500, message = "reason长度不能超过 500")
    private String reason;

    private Boolean notifyUsers;

    @Size(max = 64, message = "clientRequestId长度不能超过 64")
    private String clientRequestId;

    @Data
    public static class NewOccurrence {

        @NotNull(message = "templateId不能为空")
        private Long templateId;

        @NotBlank(message = "title不能为空")
        @Size(max = 120, message = "title长度不能超过 120")
        private String title;

        @NotNull(message = "venueId不能为空")
        private Long venueId;

        @NotNull(message = "startTime不能为空")
        private LocalDateTime startTime;

        @NotNull(message = "endTime不能为空")
        private LocalDateTime endTime;

        @NotNull(message = "capacityTotal不能为空")
        @Min(value = 1, message = "capacityTotal必须大于 0")
        private Integer capacityTotal;
    }
}
