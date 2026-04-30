package com.olderadmin.security;

import com.olderadmin.service.PermissionService;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Aspect
@Component
@RequiredArgsConstructor
public class PermissionGuard {

    private final PermissionService permissionService;

    @Before("@annotation(requirePermission)")
    public void checkPermission(JoinPoint joinPoint, RequirePermission requirePermission) {
        UserPrincipal principal = SecurityUtils.currentUser();
        if (principal == null || principal.getRoleCode() == null) {
            throw new AccessDeniedException("无权限访问");
        }
        if (!permissionService.hasPermission(principal.getRoleCode(), requirePermission.value())) {
            throw new AccessDeniedException("无权限访问");
        }
    }
}
