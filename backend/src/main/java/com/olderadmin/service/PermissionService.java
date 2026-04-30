package com.olderadmin.service;

import com.olderadmin.repository.RolePermissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PermissionService {

    private final RolePermissionRepository rolePermissionRepository;

    public boolean hasPermission(String roleCode, String permissionCode) {
        return rolePermissionRepository.existsByRoleCodeAndPermissionCode(roleCode, permissionCode);
    }
}
