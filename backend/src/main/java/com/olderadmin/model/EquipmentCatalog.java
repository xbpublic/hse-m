package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "equipment_catalog")
public class EquipmentCatalog extends BaseEntity {
    @Column(nullable = false, unique = true, length = 40)
    private String equipmentCode;

    @Column(nullable = false, length = 80)
    private String equipmentName;

    @Column(nullable = false, length = 40)
    private String equipmentCategory;

    @Column(nullable = false, length = 20)
    private String unitName = "台";

    @Column(nullable = false)
    private Integer reservableFlag = 1;

    @Column(nullable = false)
    private Integer conflictFlag = 1;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 500)
    private String description;
}
