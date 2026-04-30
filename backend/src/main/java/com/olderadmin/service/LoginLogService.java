package com.olderadmin.service;

import com.olderadmin.model.LoginLog;
import com.olderadmin.repository.LoginLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LoginLogService {

    private final LoginLogRepository loginLogRepository;

    public void save(String username, String realName, String loginStatus, String ip, String userAgent, String failureReason) {
        LoginLog loginLog = new LoginLog();
        loginLog.setUsername(username);
        loginLog.setRealName(realName);
        loginLog.setLoginStatus(loginStatus);
        loginLog.setIp(ip);
        loginLog.setUserAgent(userAgent);
        loginLog.setFailureReason(failureReason);
        loginLogRepository.save(loginLog);
    }
}
