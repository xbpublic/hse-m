package com.olderadmin.controller;

import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.RequestSourceResolver;
import com.olderadmin.exception.BizException;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.security.UserPrincipal;
import com.olderadmin.service.LoginCaptchaService;
import com.olderadmin.service.OperationLogService;
import com.olderadmin.service.UnifiedAuthService;
import com.olderadmin.service.WechatAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "统一认证", description = "统一认证、管理员密码登录、图形验证码、刷新与退出相关接口")
public class UnifiedAuthController {

    private final UnifiedAuthService unifiedAuthService;
    private final RequestSourceResolver requestSourceResolver;
    private final OperationLogService operationLogService;
    private final WechatAuthService wechatAuthService;

    @Operation(summary = "登录前检查", description = "检查当前账号密码登录前是否需要图形验证码、是否已被暂时锁定。管理员 PC 端当前口径为 3 次失败后需验证码、5 次失败后锁定 15 分钟。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "检查成功")
    @PostMapping("/precheck")
    public ApiResponse<UnifiedAuthService.PrecheckResult> precheck(@RequestBody PrecheckRequest request) {
        return ApiResponse.ok(unifiedAuthService.precheck(request.getLoginType(), request.getIdentity()));
    }

    @Operation(summary = "管理员/多端密码登录", description = "统一密码登录入口。管理员 PC 端触发验证码要求后，必须提交 captchaId 和 captchaCode。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "登录成功")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误、验证码错误或未提交验证码", content = @Content)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "423", description = "账号已锁定", content = @Content)
    @PostMapping("/password/login")
    public ApiResponse<UnifiedAuthService.LoginResult> passwordLogin(@RequestBody PasswordLoginRequest request, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UnifiedAuthService.LoginResult result = unifiedAuthService.passwordLogin(
                request.getIdentity(),
                request.getPassword(),
                request.getCaptchaId(),
                request.getCaptchaCode(),
                sourceInfo,
                request.getDeviceId(),
                request.getTraceId() == null ? UUID.randomUUID().toString() : request.getTraceId()
        );
        return ApiResponse.ok(result);
    }

    @Operation(summary = "获取图形验证码", description = "生成管理员 PC 端密码登录图形验证码。响应返回 captchaId、Base64 编码的 SVG 图像、过期秒数。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "获取成功")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "获取验证码过于频繁", content = @Content)
    @PostMapping("/captcha")
    public ApiResponse<LoginCaptchaService.CaptchaChallenge> issueCaptcha(@RequestBody CaptchaRequest request,
                                                                          HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        return ApiResponse.ok(unifiedAuthService.issuePasswordLoginCaptcha(
                request.getIdentity(),
                request.getDeviceId(),
                sourceInfo
        ));
    }

    @PostMapping("/sms/send")
    public ApiResponse<UnifiedAuthService.SmsSendResult> smsSend(@RequestBody SmsSendRequest request, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        return ApiResponse.ok(unifiedAuthService.sendSmsCode(
                request.getMobile(),
                request.getScene(),
                sourceInfo.getRealIp(),
                request.getDeviceId()
        ));
    }

    @PostMapping("/sms/login")
    public ApiResponse<UnifiedAuthService.LoginResult> smsLogin(@RequestBody SmsLoginRequest request, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UnifiedAuthService.LoginResult result = unifiedAuthService.smsLogin(
                request.getMobile(),
                request.getSmsCode(),
                sourceInfo,
                request.getDeviceId(),
                request.getTraceId() == null ? UUID.randomUUID().toString() : request.getTraceId()
        );
        return ApiResponse.ok(result);
    }

    @Deprecated(since = "2026-04")
    @PostMapping("/sms/register")
    public ApiResponse<UnifiedAuthService.LoginResult> smsRegister(@RequestBody SmsRegisterRequest request, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UnifiedAuthService.LoginResult result = unifiedAuthService.smsRegister(
                request.getMobile(),
                request.getSmsCode(),
                request.getRealName(),
                request.getGender(),
                request.getBirthDate(),
                request.getFormerUnit(),
                request.getRankLevel(),
                request.getIdCardNo(),
                request.getIdCardFrontUrl(),
                request.getIdCardBackUrl(),
                request.getTraceId() == null ? UUID.randomUUID().toString() : request.getTraceId(),
                sourceInfo,
                request.getDeviceId()
        );
        return ApiResponse.ok("注册成功", result);
    }

    @PostMapping("/wechat/login")
    public ApiResponse<UnifiedAuthService.WechatLoginResult> wechatLogin(@RequestBody WechatLoginRequest request, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UnifiedAuthService.WechatLoginResult result = unifiedAuthService.wechatLogin(
                request.getCode(),
                request.getOpenid(),
                request.getUnionid(),
                sourceInfo,
                request.getDeviceId(),
                request.getTraceId() == null ? UUID.randomUUID().toString() : request.getTraceId()
        );
        return ApiResponse.ok(result);
    }

    @Deprecated(since = "2026-04")
    @PostMapping("/wechat/register")
    public ApiResponse<UnifiedAuthService.LoginResult> wechatRegister(@RequestBody WechatRegisterRequest request, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UnifiedAuthService.LoginResult result = unifiedAuthService.wechatRegister(
                request.getOpenid(),
                request.getUnionid(),
                request.getMobile(),
                request.getRealName(),
                request.getGender(),
                request.getBirthDate(),
                request.getFormerUnit(),
                request.getRankLevel(),
                request.getIdCardNo(),
                request.getIdCardFrontUrl(),
                request.getIdCardBackUrl(),
                request.getTraceId() == null ? UUID.randomUUID().toString() : request.getTraceId(),
                sourceInfo,
                request.getDeviceId()
        );
        return ApiResponse.ok("注册成功", result);
    }

    @PostMapping("/elder/register")
    public ApiResponse<UnifiedAuthService.LoginResult> elderRegister(@RequestBody ElderRegisterRequest request, HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        UnifiedAuthService.LoginResult result = unifiedAuthService.elderRegister(
                request.getMobile(),
                request.getSmsCode(),
                request.getRealName(),
                request.getGender(),
                request.getBirthDate(),
                request.getFormerUnit(),
                request.getRankLevel(),
                request.getIdCardNo(),
                request.getOpenid(),
                request.getUnionid(),
                request.getTraceId() == null ? UUID.randomUUID().toString() : request.getTraceId(),
                sourceInfo,
                request.getDeviceId()
        );
        return ApiResponse.ok("注册成功", result);
    }

    @PostMapping("/elder/wechat-login")
    public ApiResponse<UnifiedAuthService.ElderWechatLoginResult> elderWechatLogin(@RequestBody ElderWechatLoginRequest request,
                                                                                   HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        return ApiResponse.ok(unifiedAuthService.elderWechatLogin(
                request.getLoginCode(),
                request.getPhoneCode(),
                request.getEncryptedData(),
                request.getIv(),
                sourceInfo,
                request.getDeviceId(),
                request.getTraceId() == null ? UUID.randomUUID().toString() : request.getTraceId()
        ));
    }

    @PostMapping("/elder/complete-profile")
    public ApiResponse<UnifiedAuthService.LoginResult> completeElderProfile(@RequestBody CompleteElderProfileRequest request,
                                                                            HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        return ApiResponse.ok("资料提交成功", unifiedAuthService.completeElderProfile(
                request.getRegisterToken(),
                request.getRealName(),
                request.getGender(),
                request.getBirthDate(),
                request.getIdCardNo(),
                request.getFormerUnit(),
                request.getRankLevel(),
                request.getTraceId() == null ? UUID.randomUUID().toString() : request.getTraceId(),
                sourceInfo,
                request.getDeviceId()
        ));
    }

    @Operation(summary = "刷新登录态", description = "使用 refreshToken 刷新 access token。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "刷新成功")
    @PostMapping("/token/refresh")
    public ApiResponse<UnifiedAuthService.RefreshTokenResult> refreshToken(@RequestBody RefreshTokenRequest request,
                                                                           HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        return ApiResponse.ok(unifiedAuthService.refreshToken(request.getRefreshToken(), request.getDeviceId(), sourceInfo));
    }

    @Operation(summary = "退出登录", description = "退出当前登录态。正式联调时应同时提交 refreshToken 和 Authorization: Bearer <当前 accessToken>，以便立即拉黑当前 accessToken。")
    @SecurityRequirement(name = "bearerAuth")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "退出成功")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody RefreshTokenRequest request, HttpServletRequest httpServletRequest) {
        unifiedAuthService.logout(request.getRefreshToken(), resolveBearerToken(httpServletRequest));
        return ApiResponse.ok("已退出登录", null);
    }

    @PostMapping("/debug/wechat-phone")
    public ApiResponse<WechatAuthService.PhoneExchangeResult> debugWechatPhone(@RequestBody WechatPhoneDebugRequest request) {
        return ApiResponse.ok(wechatAuthService.exchangePhoneCode(request.getPhoneCode()));
    }

    @PostMapping("/debug/wechat-phone-legacy")
    public ApiResponse<WechatAuthService.LegacyPhoneDecryptResult> debugWechatPhoneLegacy(@RequestBody WechatPhoneLegacyDebugRequest request) {
        return ApiResponse.ok(wechatAuthService.decryptLegacyPhone(request.getLoginCode(), request.getEncryptedData(), request.getIv()));
    }

    @GetMapping("/bindings")
    public ApiResponse<List<Map<String, Object>>> currentBindings() {
        UserPrincipal principal = SecurityUtils.currentUser();
        return ApiResponse.ok(unifiedAuthService.activeBindings(principal.getUserId()).stream().map(item -> {
            Map<String, Object> map = new HashMap<>();
            map.put("id", item.getId());
            map.put("authType", item.getAuthType());
            map.put("authSubject", maskSubject(item.getAuthType(), item.getAuthSubject()));
            map.put("isPrimary", item.getIsPrimary());
            map.put("lastUsedAt", item.getLastUsedAt());
            return map;
        }).toList());
    }

    @PostMapping("/bind/password")
    public ApiResponse<Void> bindPassword(@RequestBody BindPasswordRequest request, HttpServletRequest httpServletRequest) {
        UserPrincipal principal = SecurityUtils.currentUser();
        unifiedAuthService.bindPassword(principal.getUserId(), request.getUsername(), request.getPassword());
        logBindingAction(principal, "绑定密码登录", "bindPassword", "username=" + request.getUsername(), httpServletRequest);
        return ApiResponse.ok("绑定成功", null);
    }

    @PostMapping("/unbind")
    public ApiResponse<Void> unbind(@RequestBody UnbindRequest request, HttpServletRequest httpServletRequest) {
        UserPrincipal principal = SecurityUtils.currentUser();
        unifiedAuthService.unbind(principal.getUserId(), request.getAuthType());
        logBindingAction(principal, "解绑登录方式", request.getAuthType(), null, httpServletRequest);
        return ApiResponse.ok("解绑成功", null);
    }

    @PatchMapping("/admin/users/{id}/unlock")
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    public ApiResponse<Void> unlockUser(@PathVariable Long id) {
        throw new BizException("预留接口：将在后续账号治理阶段落地");
    }

    private String maskSubject(String authType, String subject) {
        if (subject == null) return "";
        if ("SMS".equals(authType) || subject.matches("^1\\d{10}$")) {
            return subject.length() >= 7 ? subject.substring(0, 3) + "****" + subject.substring(subject.length() - 4) : subject;
        }
        if (subject.length() > 10) {
            return subject.substring(0, 3) + "****" + subject.substring(subject.length() - 3);
        }
        return subject;
    }

    private void logBindingAction(UserPrincipal principal,
                                  String action,
                                  String target,
                                  String extra,
                                  HttpServletRequest httpServletRequest) {
        RequestSourceInfo sourceInfo = requestSourceResolver.resolve(httpServletRequest);
        operationLogService.save(principal.getRealName(), "统一认证", action, "SUCCESS", sourceInfo,
                operationLogService.buildDetail(target, "authBindings", null, extra));
    }

    private String resolveBearerToken(HttpServletRequest httpServletRequest) {
        String authorization = httpServletRequest.getHeader(HttpHeaders.AUTHORIZATION);
        if (!StringUtils.hasText(authorization) || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return authorization.substring(7);
    }

    @Data
    @Schema(name = "AuthPrecheckRequest", description = "登录前检查请求体")
    public static class PrecheckRequest {
        @NotBlank
        @Schema(description = "登录方式，当前密码登录固定传 PASSWORD", example = "PASSWORD")
        private String loginType;
        @NotBlank
        @Schema(description = "登录标识，管理员通常为用户名", example = "admin")
        private String identity;
    }

    @Data
    @Schema(name = "AuthPasswordLoginRequest", description = "统一密码登录请求体")
    public static class PasswordLoginRequest {
        @NotBlank
        @Schema(description = "登录标识，管理员通常为用户名", example = "admin")
        private String identity;
        @NotBlank
        @Schema(description = "密码", example = "Admin@123456")
        private String password;
        @Schema(description = "图形验证码挑战标识。管理员 PC 端触发验证码要求后必填", example = "cpt_01HXYZABCDEF")
        private String captchaId;
        @Schema(description = "图形验证码内容。管理员 PC 端触发验证码要求后必填", example = "A7K9")
        private String captchaCode;
        @Schema(description = "设备标识，建议前端稳定传递", example = "pc-chrome-admin-001")
        private String deviceId;
        @Schema(description = "链路追踪标识，便于日志排查", example = "trace-admin-login-001")
        private String traceId;
    }

    @Data
    @Schema(name = "AuthCaptchaRequest", description = "图形验证码获取请求体")
    public static class CaptchaRequest {
        @NotBlank
        @Schema(description = "登录标识，管理员通常为用户名", example = "admin")
        private String identity;
        @Schema(description = "验证码场景，当前固定为 PASSWORD_LOGIN", example = "PASSWORD_LOGIN")
        private String scene;
        @Schema(description = "设备标识，建议与登录请求保持一致", example = "pc-chrome-admin-001")
        private String deviceId;
        @Schema(description = "链路追踪标识，便于日志排查", example = "trace-auth-captcha-001")
        private String traceId;
    }

    @Data
    public static class SmsSendRequest {
        @NotBlank
        private String mobile;
        private String scene;
        private String deviceId;
    }

    @Data
    public static class SmsLoginRequest {
        @NotBlank
        private String mobile;
        @NotBlank
        private String smsCode;
        private String deviceId;
        private String traceId;
    }

    @Data
    public static class SmsRegisterRequest {
        @NotBlank
        private String mobile;
        @NotBlank
        private String smsCode;
        @NotBlank
        private String realName;
        @NotBlank
        private String gender;
        @NotBlank
        private String birthDate;
        private String formerUnit;
        private String rankLevel;
        private String idCardNo;
        private String idCardFrontUrl;
        private String idCardBackUrl;
        private String deviceId;
        private String traceId;
    }

    @Data
    public static class WechatLoginRequest {
        private String code;
        private String openid;
        private String unionid;
        private String deviceId;
        private String traceId;
    }

    @Data
    public static class WechatRegisterRequest {
        @NotBlank
        private String openid;
        private String unionid;
        @NotBlank
        private String mobile;
        @NotBlank
        private String realName;
        @NotBlank
        private String gender;
        @NotBlank
        private String birthDate;
        private String formerUnit;
        private String rankLevel;
        private String idCardNo;
        private String idCardFrontUrl;
        private String idCardBackUrl;
        private String deviceId;
        private String traceId;
    }

    @Data
    public static class ElderRegisterRequest {
        @NotBlank
        private String mobile;
        @NotBlank
        private String smsCode;
        @NotBlank
        private String realName;
        @NotBlank
        private String gender;
        @NotBlank
        private String birthDate;
        private String formerUnit;
        private String rankLevel;
        private String idCardNo;
        private String openid;
        private String unionid;
        private String deviceId;
        private String traceId;
    }

    @Data
    public static class ElderWechatLoginRequest {
        @NotBlank
        private String loginCode;
        private String phoneCode;
        private String encryptedData;
        private String iv;
        private String deviceId;
        private String traceId;
    }

    @Data
    public static class CompleteElderProfileRequest {
        @NotBlank
        private String registerToken;
        @NotBlank
        private String realName;
        @NotBlank
        private String gender;
        @NotBlank
        private String birthDate;
        private String idCardNo;
        private String formerUnit;
        private String rankLevel;
        private String deviceId;
        private String traceId;
    }

    @Data
    @Schema(name = "AuthRefreshTokenRequest", description = "刷新或退出登录请求体")
    public static class RefreshTokenRequest {
        @NotBlank
        @Schema(description = "刷新令牌", example = "refresh-token-example")
        private String refreshToken;
        @Schema(description = "设备标识，刷新时建议传递", example = "pc-chrome-admin-001")
        private String deviceId;
    }

    @Data
    public static class WechatPhoneDebugRequest {
        @NotBlank
        private String phoneCode;
    }

    @Data
    public static class WechatPhoneLegacyDebugRequest {
        @NotBlank
        private String loginCode;
        @NotBlank
        private String encryptedData;
        @NotBlank
        private String iv;
    }

    @Data
    public static class BindPasswordRequest {
        @NotBlank
        private String username;
        @NotBlank
        private String password;
    }

    @Data
    public static class UnbindRequest {
        @NotBlank
        private String authType;
    }
}
