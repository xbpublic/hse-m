package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "role_permission", indexes = {
        @Index(name = "idx_role_perm", columnList = "roleCode,permissionCode")
})
public class RolePermission extends BaseEntity {

    @Column(nullable = false, length = 20)
    private String roleCode;

    @Column(nullable = false, length = 80)
    private String permissionCode;
}
