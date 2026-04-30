package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.PageResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.AdminUser;
import com.olderadmin.repository.AdminUserRepository;
import com.olderadmin.security.RequirePermission;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<PageResponse<AdminUser>> list(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<AdminUser> records = adminUserRepository.findAll(pageable);
        return ApiResponse.ok(PageResponse.from(records));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @RequirePermission("USER_CREATE")
    public ApiResponse<AdminUser> create(@RequestBody CreateUserRequest request, HttpServletRequest httpServletRequest) {
        if (adminUserRepository.findByUsername(request.getUsername()).isPresent()) {
            throw new BizException("用户名已存在");
        }
        AdminUser user = new AdminUser();
        user.setUsername(request.getUsername());
        user.setRealName(request.getRealName());
        user.setPhone(request.getPhone());
        user.setRoleCode(request.getRoleCode());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        AdminUser saved = adminUserRepository.save(user);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "用户管理", "新增用户", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getUsername(), "list", null, "roleCode=" + saved.getRoleCode()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @RequirePermission("USER_UPDATE")
    public ApiResponse<AdminUser> update(@PathVariable Long id, @RequestBody UpdateUserRequest request, HttpServletRequest httpServletRequest) {
        AdminUser user = adminUserRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        user.setRealName(request.getRealName());
        user.setPhone(request.getPhone());
        user.setRoleCode(request.getRoleCode());
        user.setStatus(request.getStatus());
        AdminUser saved = adminUserRepository.save(user);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "用户管理", "更新用户", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getUsername(), "list", null, "roleCode=" + saved.getRoleCode()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @RequirePermission("USER_DELETE")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpServletRequest httpServletRequest) {
        AdminUser user = adminUserRepository.findById(id).orElseThrow(() -> new BizException("用户不存在"));
        adminUserRepository.deleteById(id);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(SecurityUtils.currentUser().getRealName(), "用户管理", "删除用户", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(user.getUsername(), "list", null, "id=" + id));
        return ApiResponse.ok("删除成功", null);
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR','OPERATOR')")
    public ApiResponse<List<String>> roleList() {
        return ApiResponse.ok(List.of("ADMIN", "AUDITOR", "OPERATOR"));
    }

    @Data
    public static class CreateUserRequest {
        @NotBlank
        private String username;
        @NotBlank
        private String realName;
        @NotBlank
        private String password;
        private String phone;
        private String roleCode = "OPERATOR";
    }

    @Data
    public static class UpdateUserRequest {
        private String realName;
        private String phone;
        private String roleCode;
        private Integer status;
    }
}
