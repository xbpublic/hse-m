package com.olderadmin.dto.facility;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class VenueRequest {

    @NotNull(message = "请选择所属楼栋")
    private Long buildingId;

    @NotNull(message = "楼层不能为空")
    @Min(value = 0, message = "楼层不能小于 0")
    @Max(value = 200, message = "楼层不能超过 200")
    private Integer floorNo;

    @Size(max = 40, message = "楼层标签长度不能超过 40")
    private String floorLabel;

    @NotBlank(message = "房间号不能为空")
    @Size(max = 40, message = "房间号长度不能超过 40")
    private String roomNo;

    @Size(max = 60, message = "房间编码长度不能超过 60")
    private String roomCode;

    @Size(max = 60, message = "门牌号长度不能超过 60")
    private String doorplateNo;

    @NotBlank(message = "场地名称不能为空")
    @Size(max = 80, message = "场地名称长度不能超过 80")
    private String name;

    @NotBlank(message = "场地类型不能为空")
    @Size(max = 40, message = "场地类型长度不能超过 40")
    private String type;

    @NotNull(message = "场地容量不能为空")
    @Min(value = 1, message = "场地容量必须大于 0")
    @Max(value = 10000, message = "场地容量不能超过 10000")
    private Integer capacity;

    @Size(max = 200, message = "位置描述长度不能超过 200")
    private String location;

    @DecimalMin(value = "0.00", message = "面积不能小于 0")
    private BigDecimal areaSquareMeters;

    @Size(max = 10, message = "开放时间格式不正确")
    private String openTime;

    @Size(max = 10, message = "关闭时间格式不正确")
    private String closeTime;

    private Integer status;

    @Size(max = 500, message = "备注长度不能超过 500")
    private String description;

    private Integer supportsRecurring;

    @Min(value = 0, message = "最短预约时长不能小于 0")
    private Integer minBookingMinutes;

    @Min(value = 0, message = "最长预约时长不能小于 0")
    private Integer maxBookingMinutes;

    private Long managerUserId;
}
