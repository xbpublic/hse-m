package com.olderadmin.dto.facility;

import com.olderadmin.dto.common.BasePageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class EquipmentCatalogQuery extends BasePageQuery {
    private String keyword = "";
    private String equipmentCategory = "";
    private Integer status;
}
