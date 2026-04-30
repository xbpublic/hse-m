package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "data_dictionary")
public class DataDictionary extends BaseEntity {
    @Column(nullable = false, length = 50)
    private String typeCode;

    @Column(nullable = false, length = 50)
    private String itemCode;

    @Column(nullable = false, length = 80)
    private String itemName;

    @Column(length = 120)
    private String itemValue;

    @Column(nullable = false)
    private Integer sortNo = 1;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 300)
    private String remark;
}
