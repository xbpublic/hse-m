package com.olderadmin.dto.facility;

import com.olderadmin.dto.common.BasePageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
public class EquipmentCatalogQuery extends BasePageQuery {
    private String keyword = "";
    private String equipmentCategory = "";
    private Integer status;
    private Integer reservableFlag;
    private Integer conflictFlag;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate createdStart;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate createdEnd;
}
