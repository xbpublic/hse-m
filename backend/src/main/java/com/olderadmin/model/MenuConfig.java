package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "menu_config")
public class MenuConfig extends BaseEntity {
    @Column(nullable = false, unique = true, length = 80)
    private String path;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 100)
    private String requiredRoles;

    @Column(nullable = false)
    private Integer sortNo = 1;

    @Column(nullable = false)
    private Integer visible = 1;

    @Column(length = 300)
    private String remark;
}
