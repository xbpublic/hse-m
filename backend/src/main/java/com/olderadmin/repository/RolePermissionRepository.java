package com.olderadmin.repository;

import com.olderadmin.model.RolePermission;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RolePermissionRepository extends JpaRepository<RolePermission, Long> {
    boolean existsByRoleCodeAndPermissionCode(String roleCode, String permissionCode);
}
