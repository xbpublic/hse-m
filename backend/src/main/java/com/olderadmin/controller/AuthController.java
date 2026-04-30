package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.AdminUser;
import com.olderadmin.repository.AdminUserRepository;
import com.olderadmin.security.JwtTokenProvider;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.security.UserPrincipal;
import com.olderadmin.service.LoginLogService;
import com.olderadmin.service.OperationLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final LoginLogService loginLogService;
    private final OperationLogService operationLogService;
    private final RequestSourceResolver requestSourceResolver;

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody LoginRequest request, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        String ip = sourceInfo.getRealIp();
        String userAgent = sourceInfo.getUserAgent();
        AdminUser user = adminUserRepository.findByUsername(request.getUsername()).orElse(null);
        if (user == null) {
            loginLogService.save(request.getUsername(), null, "FAILED", ip, userAgent, "用户名不存在");
            throw new BizException("用户名或密码错误");
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            loginLogService.save(request.getUsername(), user.getRealName(), "FAILED", ip, userAgent, "密码错误");
            throw new BizException("用户名或密码错误");
        }
        if (user.getStatus() != 1) {
            loginLogService.save(request.getUsername(), user.getRealName(), "FAILED", ip, userAgent, "账号已禁用");
            throw new BizException("该账号已禁用");
        }
        UserPrincipal principal = new UserPrincipal(user.getId(), user.getUsername(), user.getRealName(), user.getRoleCode());
        String token = jwtTokenProvider.generateToken(principal);
        loginLogService.save(request.getUsername(), user.getRealName(), "SUCCESS", ip, userAgent, null);
        return ApiResponse.ok(Map.of(
                "token", token,
                "user", principal
        ));
    }

    @GetMapping("/me")
    public ApiResponse<UserPrincipal> me() {
        UserPrincipal principal = SecurityUtils.currentUser();
        AdminUser user = adminUserRepository.findById(principal.getUserId())
                .orElseThrow(() -> new BizException("用户不存在"));
        return ApiResponse.ok(new UserPrincipal(user.getId(), user.getUsername(), user.getRealName(), user.getRoleCode()));
    }

    @GetMapping("/profile")
    public ApiResponse<ProfileResponse> profile() {
        UserPrincipal principal = SecurityUtils.currentUser();
        AdminUser user = adminUserRepository.findById(principal.getUserId())
                .orElseThrow(() -> new BizException("用户不存在"));
        return ApiResponse.ok(ProfileResponse.from(user));
    }

    @PutMapping("/profile")
    public ApiResponse<ProfileResponse> updateProfile(@Valid @RequestBody UpdateProfileRequest request, HttpServletRequest httpServletRequest) {
        UserPrincipal principal = SecurityUtils.currentUser();
        AdminUser user = adminUserRepository.findById(principal.getUserId())
                .orElseThrow(() -> new BizException("用户不存在"));
        user.setRealName(request.getRealName());
        user.setPhone(request.getPhone());
        AdminUser saved = adminUserRepository.save(user);
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(saved.getRealName(), "个人中心", "更新资料", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(saved.getUsername(), "profile", null, null));
        return ApiResponse.ok(ProfileResponse.from(saved));
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request, HttpServletRequest httpServletRequest) {
        UserPrincipal principal = SecurityUtils.currentUser();
        AdminUser user = adminUserRepository.findById(principal.getUserId())
                .orElseThrow(() -> new BizException("用户不存在"));
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            loginLogService.save(user.getUsername(), user.getRealName(), "FAILED", sourceInfo.getRealIp(), sourceInfo.getUserAgent(), "修改密码失败：旧密码错误");
            throw new BizException("原密码不正确");
        }
        if (request.getOldPassword().equals(request.getNewPassword())) {
            throw new BizException("新密码不能与旧密码相同");
        }
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        adminUserRepository.save(user);
        operationLogService.save(user.getRealName(), "个人中心", "修改密码", "SUCCESS", sourceInfo,
                operationLogService.buildDetail(user.getUsername(), "profile", null, null));
        return ApiResponse.ok("密码修改成功", null);
    }

    @Data
    public static class LoginRequest {
        @NotBlank
        private String username;
        @NotBlank
        private String password;
    }

    @Data
    public static class UpdateProfileRequest {
        @NotBlank
        private String realName;
        private String phone;
    }

    @Data
    public static class ChangePasswordRequest {
        @NotBlank
        private String oldPassword;
        @NotBlank
        private String newPassword;
    }

    @Data
    public static class ProfileResponse {
        private Long id;
        private String username;
        private String realName;
        private String phone;
        private String roleCode;
        private Integer status;

        public static ProfileResponse from(AdminUser user) {
            ProfileResponse response = new ProfileResponse();
            response.setId(user.getId());
            response.setUsername(user.getUsername());
            response.setRealName(user.getRealName());
            response.setPhone(user.getPhone());
            response.setRoleCode(user.getRoleCode());
            response.setStatus(user.getStatus());
            return response;
        }
    }
}
