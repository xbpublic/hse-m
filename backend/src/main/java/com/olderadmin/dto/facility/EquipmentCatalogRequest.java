package com.olderadmin.dto.facility;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class EquipmentCatalogRequest {

    @NotBlank(message = "设备编码不能为空")
    @Size(max = 40, message = "设备编码长度不能超过 40")
    private String equipmentCode;

    @NotBlank(message = "设备名称不能为空")
    @Size(max = 80, message = "设备名称长度不能超过 80")
    private String equipmentName;

    @NotBlank(message = "设备分类不能为空")
    @Size(max = 40, message = "设备分类长度不能超过 40")
    private String equipmentCategory;

    @Size(max = 20, message = "计量单位长度不能超过 20")
    private String unitName;

    private Integer reservableFlag;

    private Integer conflictFlag;

    private Integer status;

    @Size(max = 500, message = "备注长度不能超过 500")
    private String description;
}
