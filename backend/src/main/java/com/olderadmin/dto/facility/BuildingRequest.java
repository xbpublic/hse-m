package com.olderadmin.dto.facility;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class BuildingRequest {

    @NotBlank(message = "楼栋编码不能为空")
    @Size(max = 40, message = "楼栋编码长度不能超过 40")
    private String buildingCode;

    @NotBlank(message = "楼栋名称不能为空")
    @Size(max = 80, message = "楼栋名称长度不能超过 80")
    private String buildingName;

    @Size(max = 40, message = "园区编码长度不能超过 40")
    private String campusCode;

    @Size(max = 200, message = "楼栋地址长度不能超过 200")
    private String address;

    @Min(value = 0, message = "楼层数不能小于 0")
    @Max(value = 200, message = "楼层数不能超过 200")
    private Integer floorCount;

    private Integer status;

    @Size(max = 500, message = "备注长度不能超过 500")
    private String description;
}
