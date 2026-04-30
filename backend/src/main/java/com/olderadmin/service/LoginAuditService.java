package com.olderadmin.service;

import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.model.LoginAuditLog;
import com.olderadmin.repository.LoginAuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LoginAuditService {

    private final LoginAuditLogRepository loginAuditLogRepository;

    public void save(Long userId,
                     String username,
                     String userType,
                     String loginMethod,
                     String loginChannel,
                     boolean success,
                     String failureCode,
                     String failureReason,
                     String ip,
                     String userAgent,
                     String deviceId,
                     Integer riskScore,
                     String traceId) {
        LoginAuditLog log = new LoginAuditLog();
        log.setUserId(userId);
        log.setUsername(username);
        log.setUserType(userType);
        log.setLoginMethod(loginMethod);
        log.setLoginChannel(loginChannel);
        log.setSuccessFlag(success ? 1 : 0);
        log.setFailureCode(failureCode);
        log.setFailureReason(failureReason);
        log.setIp(ip);
        log.setUserAgent(userAgent);
        log.setDeviceId(deviceId);
        log.setRiskScore(riskScore);
        log.setTraceId(traceId);
        loginAuditLogRepository.save(log);
    }

    public void save(Long userId,
                     String username,
                     String userType,
                     String loginMethod,
                     String loginChannel,
                     boolean success,
                     String failureCode,
                     String failureReason,
                     RequestSourceInfo sourceInfo,
                     String deviceId,
                     Integer riskScore,
                     String traceId) {
        save(userId, username, userType, loginMethod, loginChannel, success, failureCode, failureReason,
                sourceInfo == null ? null : sourceInfo.getRealIp(),
                sourceInfo == null ? null : sourceInfo.getUserAgent(),
                deviceId, riskScore, traceId);
    }
}
