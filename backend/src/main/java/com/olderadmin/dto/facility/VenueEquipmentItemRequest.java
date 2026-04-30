package com.olderadmin.dto.facility;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class VenueEquipmentItemRequest {

    @NotNull(message = "设备ID不能为空")
    private Long equipmentId;

    @Min(value = 0, message = "设备数量不能为负数")
    private Integer quantityTotal;

    @Min(value = 0, message = "设备数量不能为负数")
    private Integer quantityAvailable;

    private Integer reservableFlag;

    private Integer conflictFlag;

    private Integer status;

    @Size(max = 300, message = "备注长度不能超过 300")
    private String remark;
}
