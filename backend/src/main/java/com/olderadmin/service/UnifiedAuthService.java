package com.olderadmin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.config.AuthChannelProperties;
import com.olderadmin.exception.BizException;
import com.olderadmin.service.ElderReviewHistoryService;
import com.olderadmin.model.AuthPolicy;
import com.olderadmin.model.AuthSecurityState;
import com.olderadmin.model.SmsCodeLog;
import com.olderadmin.model.UserAccount;
import com.olderadmin.model.UserAuthBinding;
import com.olderadmin.repository.AuthPolicyRepository;
import com.olderadmin.repository.AuthSecurityStateRepository;
import com.olderadmin.repository.SmsCodeLogRepository;
import com.olderadmin.repository.UserAccountRepository;
import com.olderadmin.repository.UserAuthBindingRepository;
import com.olderadmin.security.AccessTokenBlacklistService;
import com.olderadmin.security.JwtTokenProvider;
import com.olderadmin.security.UserPrincipal;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class UnifiedAuthService {

    private final UserAccountRepository userAccountRepository;
    private final UserAuthBindingRepository userAuthBindingRepository;
    private final AuthSecurityStateRepository authSecurityStateRepository;
    private final AuthPolicyRepository authPolicyRepository;
    private final SmsCodeLogRepository smsCodeLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final LoginAuditService loginAuditService;
    private final AuthChannelProperties authChannelProperties;
    private final ElderReviewHistoryService elderReviewHistoryService;
    private final TokenSessionService tokenSessionService;
    private final WechatAuthService wechatAuthService;
    private final AccessTokenBlacklistService accessTokenBlacklistService;
    private final LoginCaptchaService loginCaptchaService;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    public PrecheckResult precheck(String loginType, String identity) {
        if (!"PASSWORD".equalsIgnoreCase(loginType)) {
            return new PrecheckResult(false, false, false, null);
        }
        UserAuthBinding binding = userAuthBindingRepository
                .findByAuthTypeAndAuthSubjectAndBindingStatus("PASSWORD", identity, "ACTIVE")
                .orElse(null);
        if (binding == null) {
            return new PrecheckResult(false, false, false, null);
        }
        UserAccount user = userAccountRepository.findById(binding.getUserId()).orElse(null);
        if (user == null) {
            return new PrecheckResult(false, false, false, null);
        }
        AuthPolicy policy = resolvePolicy(user.getUserType(), user.getRoleCode());
        AuthSecurityState state = getOrCreateSecurityState(user.getId());
        boolean locked = state.getLockUntil() != null && state.getLockUntil().isAfter(LocalDateTime.now());
        boolean needCaptcha = state.getCaptchaRequired() == 1 || state.getFailCount() >= policy.getCaptchaAfterFailCount();
        boolean needMfa = policy.getRequireMfa() == 1;
        return new PrecheckResult(needCaptcha, needMfa, locked, state.getLockUntil());
    }

    public LoginResult passwordLogin(String identity,
                                     String password,
                                     String captchaId,
                                     String captchaCode,
                                     RequestSourceInfo sourceInfo,
                                     String deviceId,
                                     String traceId) {
        UserAuthBinding binding = userAuthBindingRepository
                .findByAuthTypeAndAuthSubjectAndBindingStatus("PASSWORD", identity, "ACTIVE")
                .orElse(null);
        String ip = sourceInfo == null ? null : sourceInfo.getRealIp();
        String userAgent = sourceInfo == null ? null : sourceInfo.getUserAgent();
        if (binding == null) {
            auditFailed(null, identity, null, "PASSWORD", ip, userAgent, deviceId, traceId, "AUTH_INVALID_CREDENTIAL", "用户名或密码错误");
            throw new BizException("用户名或密码错误");
        }
        UserAccount user = userAccountRepository.findById(binding.getUserId())
                .orElseThrow(() -> new BizException("账号不存在"));
        AuthPolicy policy = resolvePolicy(user.getUserType(), user.getRoleCode());
        ensureLoginMethodAllowed(policy, "PASSWORD");
        ensureAccountEnabled(user);

        AuthSecurityState state = getOrCreateSecurityState(user.getId());
        if (state.getLockUntil() != null && state.getLockUntil().isAfter(LocalDateTime.now())) {
            auditFailed(user.getId(), identity, user.getUserType(), "PASSWORD", ip, userAgent, deviceId, traceId, "AUTH_ACCOUNT_LOCKED", "账号已锁定");
            throw new BizException(HttpStatus.LOCKED, ErrorCodes.AUTH_ACCOUNT_LOCKED, "账号已锁定，请稍后再试");
        }
        boolean needCaptcha = state.getCaptchaRequired() == 1 || state.getFailCount() >= policy.getCaptchaAfterFailCount();
        if (needCaptcha && (captchaCode == null || captchaCode.isBlank() || captchaId == null || captchaId.isBlank())) {
            state.setCaptchaRequired(1);
            authSecurityStateRepository.save(state);
            auditFailed(user.getId(), identity, user.getUserType(), "PASSWORD", ip, userAgent, deviceId, traceId, "AUTH_CAPTCHA_REQUIRED", "需要验证码");
            throw new BizException(ErrorCodes.AUTH_CAPTCHA_REQUIRED, "请输入验证码后再登录");
        }
        if (needCaptcha) {
            loginCaptchaService.verifyPasswordLoginCaptcha(identity, deviceId, ip, captchaId, captchaCode);
        }
        if (!passwordEncoder.matches(password, binding.getCredentialHash())) {
            registerLoginFailure(state, policy, ip);
            auditFailed(user.getId(), identity, user.getUserType(), "PASSWORD", ip, userAgent, deviceId, traceId, "AUTH_INVALID_CREDENTIAL", "用户名或密码错误");
            throw new BizException("用户名或密码错误");
        }

        resetSecurityState(state);
        binding.setLastUsedAt(LocalDateTime.now());
        userAuthBindingRepository.save(binding);
        return loginSuccess(user, binding.getAuthSubject(), "PASSWORD", ip, userAgent, deviceId, traceId);
    }

    public LoginCaptchaService.CaptchaChallenge issuePasswordLoginCaptcha(String identity,
                                                                          String deviceId,
                                                                          RequestSourceInfo sourceInfo) {
        return loginCaptchaService.issuePasswordLoginCaptcha(identity, deviceId, sourceInfo == null ? null : sourceInfo.getRealIp());
    }

    public SmsSendResult sendSmsCode(String mobile, String scene, String ip, String deviceId) {
        String normalizedScene = (scene == null || scene.isBlank()) ? "LOGIN" : scene;
        int limit = resolvePolicy("ELDER", "ELDER").getSmsSendLimitPerHour();
        long sentCount = smsCodeLogRepository.countByMobileAndSceneAndCreatedAtAfter(mobile, normalizedScene, LocalDateTime.now().minusHours(1));
        if (sentCount >= limit) {
            throw new BizException("短信发送过于频繁，请稍后再试");
        }
        String code = String.format("%06d", ThreadLocalRandom.current().nextInt(0, 1000000));
        SmsCodeLog sms = new SmsCodeLog();
        sms.setMobile(mobile);
        sms.setScene(normalizedScene);
        sms.setCodeHash(passwordEncoder.encode(code));
        sms.setExpireAt(LocalDateTime.now().plusMinutes(5));
        sms.setSendIp(ip);
        sms.setSendDeviceId(deviceId);
        smsCodeLogRepository.save(sms);
        return new SmsSendResult(true, 300, authChannelProperties.getSms().isExposeDebugCode() ? code : null);
    }

    public LoginResult smsLogin(String mobile,
                                String smsCode,
                                RequestSourceInfo sourceInfo,
                                String deviceId,
                                String traceId) {
        String ip = sourceInfo == null ? null : sourceInfo.getRealIp();
        String userAgent = sourceInfo == null ? null : sourceInfo.getUserAgent();
        verifySmsCode(mobile, smsCode, "LOGIN");
        Optional<UserAccount> userOpt = userAccountRepository.findByMobile(mobile);
        if (userOpt.isEmpty()) {
            return LoginResult.needRegister("ELDER_REGISTER");
        }
        UserAccount user = userOpt.get();
        AuthPolicy policy = resolvePolicy(user.getUserType(), user.getRoleCode());
        ensureLoginMethodAllowed(policy, "SMS");
        ensureAccountEnabled(user);
        UserAuthBinding binding = userAuthBindingRepository
                .findByAuthTypeAndAuthSubjectAndBindingStatus("SMS", mobile, "ACTIVE")
                .orElseGet(() -> createBinding(user.getId(), "SMS", mobile, null, 0));
        binding.setLastUsedAt(LocalDateTime.now());
        userAuthBindingRepository.save(binding);
        return loginSuccess(user, mobile, "SMS", ip, userAgent, deviceId, traceId);
    }

    public LoginResult smsRegister(String mobile,
                                   String smsCode,
                                   String realName,
                                   String gender,
                                   String birthDate,
                                   String formerUnit,
                                   String rankLevel,
                                    String idCardNo,
                                    String idCardFrontUrl,
                                    String idCardBackUrl,
                                    String traceId,
                                    RequestSourceInfo sourceInfo,
                                    String deviceId) {
        String ip = sourceInfo == null ? null : sourceInfo.getRealIp();
        String userAgent = sourceInfo == null ? null : sourceInfo.getUserAgent();
        verifySmsCode(mobile, smsCode, "REGISTER");
        if (userAccountRepository.findByMobile(mobile).isPresent()) {
            throw new BizException("手机号已注册，请直接登录");
        }
        validateElderRegistration(realName, gender, birthDate);
        UserAccount user = new UserAccount();
        user.setUserType("ELDER");
        user.setRoleCode("ELDER");
        user.setDisplayName(realName);
        user.setRealName(realName);
        user.setMobile(mobile);
        user.setGender(gender);
        user.setBirthDate(parseBirthDate(birthDate));
        user.setFormerUnit(formerUnit);
        user.setRankLevel(rankLevel);
        user.setIdCardNo(idCardNo);
        user.setIdCardFrontUrl(idCardFrontUrl);
        user.setIdCardBackUrl(idCardBackUrl);
        user.setVerifyStatus("PENDING");
        user.setAccountStatus("ENABLED");
        UserAccount saved = userAccountRepository.save(user);
        createBinding(saved.getId(), "SMS", mobile, null, 1);
        elderReviewHistoryService.save(saved, "SUBMIT", "UNVERIFIED", saved.getVerifyStatus(), null, saved.getAccountStatus(), saved.getRealName(), "用户短信注册提交审核");
        return loginSuccess(saved, mobile, "SMS", ip, userAgent, deviceId, traceId);
    }

    public WechatLoginResult wechatLogin(String code,
                                         String openid,
                                         String unionid,
                                         RequestSourceInfo sourceInfo,
                                         String deviceId,
                                         String traceId) {
        String ip = sourceInfo == null ? null : sourceInfo.getRealIp();
        String userAgent = sourceInfo == null ? null : sourceInfo.getUserAgent();
        String resolvedOpenId = resolveOpenId(code, openid);
        UserAuthBinding binding = null;
        if (resolvedOpenId != null) {
            binding = userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", resolvedOpenId, "ACTIVE").orElse(null);
        }
        if (binding == null && unionid != null && !unionid.isBlank()) {
            binding = userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", unionid, "ACTIVE").orElse(null);
        }
        if (binding == null) {
            return WechatLoginResult.needRegister(resolvedOpenId, unionid);
        }
        UserAccount user = userAccountRepository.findById(binding.getUserId())
                .orElseThrow(() -> new BizException("用户不存在"));
        AuthPolicy policy = resolvePolicy(user.getUserType(), user.getRoleCode());
        ensureLoginMethodAllowed(policy, "WECHAT");
        ensureAccountEnabled(user);
        LoginResult loginResult = loginSuccess(user, user.getMobile(), "WECHAT", ip, userAgent, deviceId, traceId);
        return WechatLoginResult.loggedIn(loginResult);
    }

    public LoginResult wechatRegister(String openid,
                                      String unionid,
                                      String mobile,
                                      String realName,
                                      String gender,
                                      String birthDate,
                                      String formerUnit,
                                      String rankLevel,
                                      String idCardNo,
                                      String idCardFrontUrl,
                                      String idCardBackUrl,
                                      String traceId,
                                      RequestSourceInfo sourceInfo,
                                      String deviceId) {
        String ip = sourceInfo == null ? null : sourceInfo.getRealIp();
        String userAgent = sourceInfo == null ? null : sourceInfo.getUserAgent();
        if (openid == null || openid.isBlank()) {
            throw new BizException("openid 不能为空");
        }
        if (userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", openid, "ACTIVE").isPresent()) {
            throw new BizException("该微信已绑定账号");
        }

        validateElderRegistration(realName, gender, birthDate);
        UserAccount user = userAccountRepository.findByMobile(mobile).orElseGet(() -> {
            UserAccount account = new UserAccount();
            account.setUserType("ELDER");
            account.setRoleCode("ELDER");
            account.setDisplayName(realName);
            account.setRealName(realName);
            account.setMobile(mobile);
            account.setGender(gender);
            account.setBirthDate(parseBirthDate(birthDate));
            account.setFormerUnit(formerUnit);
            account.setRankLevel(rankLevel);
            account.setIdCardNo(idCardNo);
            account.setIdCardFrontUrl(idCardFrontUrl);
            account.setIdCardBackUrl(idCardBackUrl);
            account.setVerifyStatus("PENDING");
            account.setAccountStatus("ENABLED");
            return userAccountRepository.save(account);
        });

        user.setDisplayName(realName);
        user.setRealName(realName);
        user.setMobile(mobile);
        user.setGender(gender);
        user.setBirthDate(parseBirthDate(birthDate));
        user.setFormerUnit(formerUnit);
        user.setRankLevel(rankLevel);
        user.setIdCardNo(idCardNo);
        user.setIdCardFrontUrl(idCardFrontUrl);
        user.setIdCardBackUrl(idCardBackUrl);
        user.setVerifyStatus(user.getVerifyStatus() == null ? "PENDING" : user.getVerifyStatus());
        user.setAccountStatus(user.getAccountStatus() == null ? "ENABLED" : user.getAccountStatus());
        boolean newlyCreated = user.getId() == null;
        String originalVerifyStatus = user.getVerifyStatus();
        user = userAccountRepository.save(user);
        if (newlyCreated) {
            elderReviewHistoryService.save(user, "SUBMIT", "UNVERIFIED", user.getVerifyStatus(), null, user.getAccountStatus(), user.getRealName(), "用户微信注册提交审核");
        } else if ("PENDING".equalsIgnoreCase(originalVerifyStatus)) {
            elderReviewHistoryService.save(user, "SUBMIT", originalVerifyStatus, user.getVerifyStatus(), null, user.getAccountStatus(), user.getRealName(), "用户微信补充资料提交审核");
        }

        createBinding(user.getId(), "WECHAT", openid, null, 1);
        if (unionid != null && !unionid.isBlank()
                && userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", unionid, "ACTIVE").isEmpty()) {
            createBinding(user.getId(), "WECHAT", unionid, null, 0);
        }
        return loginSuccess(user, user.getMobile(), "WECHAT", ip, userAgent, deviceId, traceId);
    }

    public LoginResult elderRegister(String mobile,
                                     String smsCode,
                                     String realName,
                                     String gender,
                                     String birthDate,
                                     String formerUnit,
                                     String rankLevel,
                                     String idCardNo,
                                     String openid,
                                     String unionid,
                                     String traceId,
                                     RequestSourceInfo sourceInfo,
                                     String deviceId) {
        if ((openid == null || openid.isBlank()) && (unionid == null || unionid.isBlank())) {
            throw new BizException("老干部注册需要携带微信身份信息");
        }
        String ip = sourceInfo == null ? null : sourceInfo.getRealIp();
        String userAgent = sourceInfo == null ? null : sourceInfo.getUserAgent();
        verifySmsCode(mobile, smsCode, "REGISTER");
        validateElderRegistration(realName, gender, birthDate);
        ensureWechatSubjectAvailable(openid, unionid, null);

        UserAccount user = userAccountRepository.findByMobile(mobile).orElseGet(UserAccount::new);
        boolean isNew = user.getId() == null;
        if (!isNew && !"ELDER".equalsIgnoreCase(user.getUserType())) {
            throw new BizException("该手机号已绑定其他类型账号");
        }

        validateIdCardConflict(idCardNo, user.getId());

        user.setUserType("ELDER");
        user.setRoleCode("ELDER");
        user.setDisplayName(realName);
        user.setRealName(realName);
        user.setMobile(mobile);
        user.setGender(gender);
        user.setBirthDate(parseBirthDate(birthDate));
        user.setFormerUnit(formerUnit);
        user.setRankLevel(rankLevel);
        user.setIdCardNo(idCardNo);
        if (isNew || user.getVerifyStatus() == null || user.getVerifyStatus().isBlank() || "REJECTED".equalsIgnoreCase(user.getVerifyStatus()) || "UNVERIFIED".equalsIgnoreCase(user.getVerifyStatus())) {
            user.setVerifyStatus("PENDING");
        }
        if (user.getAccountStatus() == null || user.getAccountStatus().isBlank()) {
            user.setAccountStatus("ENABLED");
        }
        UserAccount saved = userAccountRepository.save(user);

        ensureBinding(saved.getId(), "SMS", mobile, null, 1);
        if (openid != null && !openid.isBlank()) {
            ensureBinding(saved.getId(), "WECHAT", openid, null, 1);
        }
        if (unionid != null && !unionid.isBlank()) {
            ensureBinding(saved.getId(), "WECHAT", unionid, null, 0);
        }

        if (isNew) {
            elderReviewHistoryService.save(saved, "SUBMIT", "UNVERIFIED", saved.getVerifyStatus(), null, saved.getAccountStatus(), saved.getRealName(), "老干部注册提交审核");
        }
        return loginSuccess(saved, saved.getMobile(), openid != null && !openid.isBlank() ? "WECHAT" : "SMS", ip, userAgent, deviceId, traceId);
    }

    public ElderWechatLoginResult elderWechatLogin(String loginCode,
                                                   String phoneCode,
                                                   String encryptedData,
                                                   String iv,
                                                   RequestSourceInfo sourceInfo,
                                                   String deviceId,
                                                   String traceId) {
        WechatAuthService.WechatIdentity identity = wechatAuthService.resolveIdentity(loginCode);
        String mobile = resolveWechatMobile(identity, phoneCode, encryptedData, iv);
        String ip = sourceInfo == null ? null : sourceInfo.getRealIp();
        String userAgent = sourceInfo == null ? null : sourceInfo.getUserAgent();
        String lockKey = "lock:elder:wechat-login:" + identity.getOpenid();
        if (!tryLock(lockKey, 10)) {
            throw new BizException("登录处理中，请稍后再试");
        }
        try {
            UserAuthBinding binding = findWechatBinding(identity.getOpenid(), identity.getUnionid());
            if (binding != null) {
                UserAccount user = userAccountRepository.findById(binding.getUserId()).orElseThrow(() -> new BizException("用户不存在"));
                return elderWechatLoginSuccess(user, ip, userAgent, deviceId, traceId);
            }
            Optional<UserAccount> userOpt = userAccountRepository.findByMobile(mobile);
            if (userOpt.isPresent()) {
                UserAccount user = userOpt.get();
                if (!"ELDER".equalsIgnoreCase(user.getUserType())) {
                    throw new BizException("该手机号已绑定其他类型账号");
                }
                ensureWechatSubjectAvailable(identity.getOpenid(), identity.getUnionid(), user.getId());
                ensureBinding(user.getId(), "SMS", mobile, null, 1);
                ensureBinding(user.getId(), "WECHAT", identity.getOpenid(), null, 1);
                if (identity.getUnionid() != null && !identity.getUnionid().isBlank()) {
                    ensureBinding(user.getId(), "WECHAT", identity.getUnionid(), null, 0);
                }
                return elderWechatLoginSuccess(user, ip, userAgent, deviceId, traceId);
            }
            RegisterPayload payload = new RegisterPayload();
            payload.setOpenid(identity.getOpenid());
            payload.setUnionid(identity.getUnionid());
            payload.setMobile(mobile);
            payload.setDeviceId(deviceId);
            payload.setTraceId(traceId);
            return ElderWechatLoginResult.completeProfile(storeRegisterPayload(payload), mobile);
        } finally {
            stringRedisTemplate.delete(lockKey);
        }
    }

    private String resolveWechatMobile(WechatAuthService.WechatIdentity identity,
                                       String phoneCode,
                                       String encryptedData,
                                       String iv) {
        if (StringUtils.hasText(encryptedData) && StringUtils.hasText(iv)) {
            WechatAuthService.LegacyPhoneDecryptResult result = wechatAuthService.decryptLegacyPhone(identity, encryptedData, iv);
            return result.getPhoneNumber();
        }
        if (StringUtils.hasText(phoneCode)) {
            return wechatAuthService.resolveMobile(phoneCode);
        }
        throw new BizException("微信手机号授权参数不完整");
    }

    private ElderWechatLoginResult elderWechatLoginSuccess(UserAccount user,
                                                           String ip,
                                                           String userAgent,
                                                           String deviceId,
                                                           String traceId) {
        AuthPolicy policy = resolvePolicy(user.getUserType(), user.getRoleCode());
        ensureLoginMethodAllowed(policy, "WECHAT");
        ensureAccountEnabled(user);
        return ElderWechatLoginResult.loginSuccess(loginSuccess(user, user.getMobile(), "WECHAT", ip, userAgent, deviceId, traceId));
    }

    public LoginResult completeElderProfile(String registerToken,
                                            String realName,
                                            String gender,
                                            String birthDate,
                                            String idCardNo,
                                            String formerUnit,
                                            String rankLevel,
                                            String traceId,
                                            RequestSourceInfo sourceInfo,
                                            String deviceId) {
        String lockKey = "lock:elder:complete-profile:" + registerToken;
        if (!tryLock(lockKey, 10)) {
            throw new BizException("注册处理中，请勿重复提交");
        }
        try {
            RegisterPayload payload = loadRegisterPayload(registerToken);
            if (payload.isUsed()) {
                throw new BizException("注册令牌已使用，请重新发起微信登录");
            }
            payload.setUsed(true);
            saveRegisterPayload(registerToken, payload, 1);
            return elderRegister(
                    payload.getMobile(),
                    issueInternalVerifiedCode(payload.getMobile()),
                    realName,
                    gender,
                    birthDate,
                    formerUnit,
                    rankLevel,
                    idCardNo,
                    payload.getOpenid(),
                    payload.getUnionid(),
                    traceId == null ? payload.getTraceId() : traceId,
                    sourceInfo,
                    deviceId == null ? payload.getDeviceId() : deviceId
            );
        } finally {
            stringRedisTemplate.delete(lockKey);
            stringRedisTemplate.delete(registerKey(registerToken));
        }
    }

    public RefreshTokenResult refreshToken(String refreshToken,
                                           String deviceId,
                                           RequestSourceInfo sourceInfo) {
        String ip = sourceInfo == null ? null : sourceInfo.getRealIp();
        String userAgent = sourceInfo == null ? null : sourceInfo.getUserAgent();
        TokenSessionService.RefreshSessionResult refresh = tokenSessionService.refresh(refreshToken, deviceId, ip, userAgent);
        UserAccount user = userAccountRepository.findById(refresh.getUserId()).orElseThrow(() -> new BizException("用户不存在"));
        String roleCode = user.getRoleCode() == null ? ("ADMIN".equalsIgnoreCase(user.getUserType()) ? "ADMIN" : "ELDER") : user.getRoleCode();
        UserPrincipal principal = new UserPrincipal(user.getId(), user.getMobile(), user.getRealName(), roleCode, user.getUserType(), "ADMIN".equalsIgnoreCase(user.getUserType()) ? "ADMIN" : "USER", refresh.getLoginMethod());
        return new RefreshTokenResult(jwtTokenProvider.generateToken(principal), refresh.getRefreshToken(), jwtTokenProvider.getAccessExpiresInSeconds(), refresh.getRefreshExpiresIn());
    }

    public void logout(String refreshToken, String accessToken) {
        tokenSessionService.revoke(refreshToken);
        accessTokenBlacklistService.blacklist(accessToken);
    }

    private void validateElderRegistration(String realName, String gender, String birthDate) {
        if (realName == null || realName.isBlank()) {
            throw new BizException("姓名不能为空");
        }
        if (gender == null || gender.isBlank()) {
            throw new BizException("性别不能为空");
        }
        if (birthDate == null || birthDate.isBlank()) {
            throw new BizException("出生日期不能为空");
        }
        parseBirthDate(birthDate);
    }

    private void validateElderRegistration(String realName, String gender, String formerUnit, String rankLevel) {
        if (realName == null || realName.isBlank()) {
            throw new BizException("姓名不能为空");
        }
        if (gender == null || gender.isBlank()) {
            throw new BizException("性别不能为空");
        }
        if (formerUnit == null || formerUnit.isBlank()) {
            throw new BizException("原单位不能为空");
        }
        if (rankLevel == null || rankLevel.isBlank()) {
            throw new BizException("职级不能为空");
        }
    }

    private LocalDate parseBirthDate(String birthDate) {
        try {
            return LocalDate.parse(birthDate);
        } catch (RuntimeException ex) {
            throw new BizException("出生日期格式不正确，请使用 yyyy-MM-dd");
        }
    }

    private void validateIdCardConflict(String idCardNo, Long currentUserId) {
        if (idCardNo == null || idCardNo.isBlank()) {
            return;
        }
        userAccountRepository.findByIdCardNo(idCardNo.trim())
                .filter(item -> currentUserId == null || !item.getId().equals(currentUserId))
                .ifPresent(item -> {
                    throw new BizException("身份证号已被其他账号使用，请联系管理员处理");
                });
    }

    private void ensureWechatSubjectAvailable(String openid, String unionid, Long currentUserId) {
        ensureWechatSubjectAvailableSingle(openid, currentUserId);
        ensureWechatSubjectAvailableSingle(unionid, currentUserId);
    }

    private void ensureWechatSubjectAvailableSingle(String subject, Long currentUserId) {
        if (subject == null || subject.isBlank()) {
            return;
        }
        userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", subject, "ACTIVE")
                .filter(item -> currentUserId == null || !item.getUserId().equals(currentUserId))
                .ifPresent(item -> {
                    throw new BizException("该微信身份已绑定其他账号");
                });
    }

    public List<UserAuthBinding> activeBindings(Long userId) {
        return userAuthBindingRepository.findByUserIdAndBindingStatus(userId, "ACTIVE");
    }

    public void bindPassword(Long userId, String username, String password) {
        if (userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("PASSWORD", username, "ACTIVE").isPresent()) {
            throw new BizException("用户名已被占用");
        }
        if (password == null || password.length() < 8) {
            throw new BizException("密码长度不能低于8位");
        }
        createBinding(userId, "PASSWORD", username, passwordEncoder.encode(password), 0);
    }

    public void unbind(Long userId, String authType) {
        List<UserAuthBinding> active = userAuthBindingRepository.findByUserIdAndBindingStatus(userId, "ACTIVE");
        if (active.size() <= 1) {
            throw new BizException("至少保留一种可用登录方式");
        }
        UserAuthBinding target = active.stream()
                .filter(item -> authType.equalsIgnoreCase(item.getAuthType()))
                .findFirst()
                .orElseThrow(() -> new BizException("未找到待解绑方式"));
        target.setBindingStatus("INACTIVE");
        userAuthBindingRepository.save(target);
    }

    private UserAuthBinding createBinding(Long userId, String authType, String subject, String hash, int primary) {
        UserAuthBinding binding = new UserAuthBinding();
        binding.setUserId(userId);
        binding.setAuthType(authType);
        binding.setAuthSubject(subject);
        binding.setCredentialHash(hash);
        binding.setIsPrimary(primary);
        binding.setBindingStatus("ACTIVE");
        return userAuthBindingRepository.save(binding);
    }

    private UserAuthBinding ensureBinding(Long userId, String authType, String subject, String hash, int primary) {
        return userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus(authType, subject, "ACTIVE")
                .orElseGet(() -> createBinding(userId, authType, subject, hash, primary));
    }

    private void ensureLoginMethodAllowed(AuthPolicy policy, String method) {
        boolean allowed = switch (method) {
            case "PASSWORD" -> policy.getAllowPasswordLogin() == 1;
            case "WECHAT" -> policy.getAllowWechatLogin() == 1;
            case "SMS" -> policy.getAllowSmsLogin() == 1;
            default -> false;
        };
        if (!allowed) {
            throw new BizException("当前账号策略不允许使用该登录方式");
        }
    }

    private void ensureAccountEnabled(UserAccount user) {
        if (!"ENABLED".equals(user.getAccountStatus())) {
            throw new BizException("账号不可用，请联系管理员");
        }
    }

    private AuthPolicy resolvePolicy(String userType, String roleCode) {
        AuthPolicy policy = null;
        if (roleCode != null && !roleCode.isBlank()) {
            policy = authPolicyRepository.findByScopeTypeAndScopeValue("ROLE", roleCode).orElse(null);
        }
        if (policy == null && userType != null && !userType.isBlank()) {
            policy = authPolicyRepository.findByScopeTypeAndScopeValue("USER_TYPE", userType).orElse(null);
        }
        if (policy == null) {
            policy = authPolicyRepository.findByScopeTypeAndScopeValue("USER_TYPE", "DEFAULT").orElseGet(this::defaultPolicy);
        }
        return policy;
    }

    private AuthPolicy defaultPolicy() {
        AuthPolicy policy = new AuthPolicy();
        policy.setScopeType("USER_TYPE");
        policy.setScopeValue("DEFAULT");
        policy.setAllowPasswordLogin(1);
        policy.setAllowWechatLogin(1);
        policy.setAllowSmsLogin(1);
        policy.setMaxFailCount(5);
        policy.setLockMinutes(15);
        policy.setCaptchaAfterFailCount(3);
        policy.setSmsSendLimitPerHour(5);
        return authPolicyRepository.save(policy);
    }

    private AuthSecurityState getOrCreateSecurityState(Long userId) {
        return authSecurityStateRepository.findByUserId(userId).orElseGet(() -> {
            AuthSecurityState state = new AuthSecurityState();
            state.setUserId(userId);
            return authSecurityStateRepository.save(state);
        });
    }

    private void registerLoginFailure(AuthSecurityState state, AuthPolicy policy, String ip) {
        int failCount = state.getFailCount() == null ? 0 : state.getFailCount();
        failCount += 1;
        state.setFailCount(failCount);
        state.setLastFailIp(ip);
        state.setLastFailAt(LocalDateTime.now());
        if (failCount >= policy.getCaptchaAfterFailCount()) {
            state.setCaptchaRequired(1);
        }
        if (failCount >= policy.getMaxFailCount()) {
            state.setLockUntil(LocalDateTime.now().plusMinutes(policy.getLockMinutes()));
            state.setRiskLevel("HIGH");
        }
        authSecurityStateRepository.save(state);
    }

    private void resetSecurityState(AuthSecurityState state) {
        state.setFailCount(0);
        state.setCaptchaRequired(0);
        state.setLockUntil(null);
        state.setRiskLevel("LOW");
        authSecurityStateRepository.save(state);
    }

    private LoginResult loginSuccess(UserAccount user,
                                     String username,
                                     String loginMethod,
                                     String ip,
                                     String userAgent,
                                     String deviceId,
                                     String traceId) {
        user.setLastLoginAt(LocalDateTime.now());
        userAccountRepository.save(user);

        String scope = "ADMIN".equalsIgnoreCase(user.getUserType()) ? "ADMIN" : "USER";
        String roleCode = user.getRoleCode() == null ? ("ADMIN".equalsIgnoreCase(user.getUserType()) ? "ADMIN" : "ELDER") : user.getRoleCode();
        UserPrincipal principal = new UserPrincipal(user.getId(), username, user.getRealName(), roleCode, user.getUserType(), scope, loginMethod);
        String token = jwtTokenProvider.generateToken(principal);
        TokenSessionService.SessionTokenPair sessionTokenPair = tokenSessionService.issue(user.getId(), loginMethod, deviceId, ip, userAgent);

        String loginChannel = "ADMIN".equalsIgnoreCase(user.getUserType()) ? "ADMIN_WEB" : "ELDER_PORTAL";
        loginAuditService.save(user.getId(), username, user.getUserType(), loginMethod, loginChannel, true, null, null, ip, userAgent, deviceId, 0, traceId);
        return new LoginResult(token, sessionTokenPair.getRefreshToken(), jwtTokenProvider.getAccessExpiresInSeconds(), sessionTokenPair.getRefreshExpiresIn(), principal, user.getVerifyStatus(), user.getAccountStatus(), false, "LOGIN_SUCCESS");
    }

    private void auditFailed(Long userId,
                               String username,
                               String userType,
                              String method,
                              String ip,
                              String userAgent,
                              String deviceId,
                              String traceId,
                              String code,
                              String reason) {
        String loginChannel = "ADMIN".equalsIgnoreCase(userType) ? "ADMIN_WEB" : "ELDER_PORTAL";
        loginAuditService.save(userId, username, userType, method, loginChannel, false, code, reason, ip, userAgent, deviceId, 70, traceId);
    }

    private void verifySmsCode(String mobile, String smsCode, String scene) {
        if (smsCode != null && smsCode.startsWith("REGISTER_OK:")) {
            return;
        }
        SmsCodeLog sms = smsCodeLogRepository.findTopByMobileAndSceneAndUsedFlagOrderByIdDesc(mobile, scene, 0)
                .orElseThrow(() -> new BizException("验证码不存在或已失效"));
        if (sms.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new BizException("验证码已过期");
        }
        if (!passwordEncoder.matches(smsCode, sms.getCodeHash())) {
            throw new BizException("验证码错误");
        }
        sms.setUsedFlag(1);
        sms.setVerifyAt(LocalDateTime.now());
        smsCodeLogRepository.save(sms);
    }

    private String resolveOpenId(String code, String openid) {
        if (openid != null && !openid.isBlank()) {
            return openid;
        }
        if (code == null || code.isBlank()) {
            return null;
        }
        if (!authChannelProperties.getWechat().isMockEnabled()) {
            throw new BizException("当前环境未开启微信模拟登录，请接入真实微信授权");
        }
        return authChannelProperties.getWechat().getMockOpenidPrefix() + code;
    }

    private UserAuthBinding findWechatBinding(String openid, String unionid) {
        UserAuthBinding binding = null;
        if (openid != null && !openid.isBlank()) {
            binding = userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", openid, "ACTIVE").orElse(null);
        }
        if (binding == null && unionid != null && !unionid.isBlank()) {
            binding = userAuthBindingRepository.findByAuthTypeAndAuthSubjectAndBindingStatus("WECHAT", unionid, "ACTIVE").orElse(null);
        }
        return binding;
    }

    private boolean tryLock(String key, long seconds) {
        Boolean success = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", Duration.ofSeconds(seconds));
        return Boolean.TRUE.equals(success);
    }

    private String storeRegisterPayload(RegisterPayload payload) {
        String token = java.util.UUID.randomUUID().toString();
        saveRegisterPayload(token, payload, authChannelProperties.getSession().getRegisterTokenExpireMinutes());
        return token;
    }

    private void saveRegisterPayload(String token, RegisterPayload payload, long minutes) {
        try {
            stringRedisTemplate.opsForValue().set(registerKey(token), objectMapper.writeValueAsString(payload), Duration.ofMinutes(minutes));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("注册临时态序列化失败", e);
        }
    }

    private RegisterPayload loadRegisterPayload(String token) {
        String raw = stringRedisTemplate.opsForValue().get(registerKey(token));
        if (raw == null || raw.isBlank()) {
            throw new BizException("注册信息已过期，请重新发起微信登录");
        }
        try {
            return objectMapper.readValue(raw, RegisterPayload.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("注册临时态解析失败", e);
        }
    }

    private String registerKey(String token) {
        return "elder:register:" + token;
    }

    private String issueInternalVerifiedCode(String mobile) {
        return "REGISTER_OK:" + mobile;
    }

    @Data
    @Schema(name = "AuthPrecheckResult", description = "登录前检查结果")
    public static class PrecheckResult {
        @Schema(description = "当前是否需要图形验证码")
        private final boolean needCaptcha;
        @Schema(description = "当前是否需要二次验证")
        private final boolean needMfa;
        @Schema(description = "当前账号是否已锁定")
        private final boolean locked;
        @Schema(description = "锁定结束时间；未锁定时为空")
        private final LocalDateTime lockUntil;
    }

    @Data
    @Schema(name = "AuthLoginResult", description = "统一密码登录成功结果")
    public static class LoginResult {
        @Schema(description = "访问令牌 JWT")
        private final String token;
        @Schema(description = "刷新令牌")
        private final String refreshToken;
        @Schema(description = "access token 有效期，单位秒")
        private final long accessExpiresIn;
        @Schema(description = "refresh token 有效期，单位秒")
        private final long refreshExpiresIn;
        @Schema(description = "当前登录用户信息")
        private final UserPrincipal user;
        @Schema(description = "实名审核状态")
        private final String verifyStatus;
        @Schema(description = "账号状态")
        private final String accountStatus;
        @Schema(description = "是否需要进入注册流程")
        private final boolean needRegister;
        @Schema(description = "后续动作标识")
        private final String nextAction;

        public static LoginResult needRegister(String nextAction) {
            return new LoginResult(null, null, 0, 0, null, null, null, true, nextAction);
        }
    }

    @Data
    public static class SmsSendResult {
        private final boolean sent;
        private final int expireSeconds;
        private final String debugCode;
    }

    @Data
    public static class WechatLoginResult {
        private boolean needRegister;
        private boolean needBindMobile;
        private boolean needCompleteProfile;
        private String nextAction;
        private String openid;
        private String unionid;
        private LoginResult login;

        public static WechatLoginResult needRegister(String openid, String unionid) {
            WechatLoginResult result = new WechatLoginResult();
            result.setNeedRegister(true);
            result.setNeedBindMobile(true);
            result.setNeedCompleteProfile(true);
            result.setNextAction("ELDER_REGISTER");
            result.setOpenid(openid);
            result.setUnionid(unionid);
            return result;
        }

        public static WechatLoginResult loggedIn(LoginResult loginResult) {
            WechatLoginResult result = new WechatLoginResult();
            result.setNeedRegister(false);
            result.setLogin(loginResult);
            return result;
        }
    }

    @Data
    public static class ElderWechatLoginResult {
        private String flowState;
        private boolean needCompleteProfile;
        private String registerToken;
        private String mobile;
        private LoginResult login;

        public static ElderWechatLoginResult loginSuccess(LoginResult loginResult) {
            ElderWechatLoginResult result = new ElderWechatLoginResult();
            result.setFlowState("LOGIN_SUCCESS");
            result.setNeedCompleteProfile(false);
            result.setLogin(loginResult);
            return result;
        }

        public static ElderWechatLoginResult completeProfile(String registerToken, String mobile) {
            ElderWechatLoginResult result = new ElderWechatLoginResult();
            result.setFlowState("COMPLETE_PROFILE");
            result.setNeedCompleteProfile(true);
            result.setRegisterToken(registerToken);
            result.setMobile(mobile);
            return result;
        }
    }

    @Data
    @Schema(name = "AuthRefreshTokenResult", description = "刷新 token 成功结果")
    public static class RefreshTokenResult {
        @Schema(description = "新的 access token")
        private final String accessToken;
        @Schema(description = "新的 refresh token")
        private final String refreshToken;
        @Schema(description = "access token 有效期，单位秒")
        private final long accessExpiresIn;
        @Schema(description = "refresh token 有效期，单位秒")
        private final long refreshExpiresIn;
    }

    @Data
    public static class RegisterPayload {
        private String openid;
        private String unionid;
        private String mobile;
        private String deviceId;
        private String traceId;
        private boolean used;
    }

}
