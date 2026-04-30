package com.olderadmin.service;

import com.olderadmin.exception.BizException;
import com.olderadmin.model.UserAccount;
import com.olderadmin.model.UserAuthBinding;
import com.olderadmin.repository.UserAccountRepository;
import com.olderadmin.repository.UserAuthBindingRepository;
import com.olderadmin.security.SecurityUtils;
import com.olderadmin.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserAccountAccessService {

    private final UserAccountRepository userAccountRepository;
    private final UserAuthBindingRepository userAuthBindingRepository;

    public UserAccount currentAccount() {
        UserPrincipal principal = SecurityUtils.currentUser();
        if (!"ELDER".equalsIgnoreCase(principal.getUserType())) {
            throw new BizException("仅老干部用户可访问该功能");
        }
        if (principal.getUserId() != null) {
            UserAccount byId = userAccountRepository.findById(principal.getUserId()).orElse(null);
            if (byId != null) {
                return byId;
            }
        }
        UserAuthBinding passwordBinding = userAuthBindingRepository.findByAuthTypeAndAuthSubject("PASSWORD", principal.getUsername())
                .orElse(null);
        if (passwordBinding != null) {
            return userAccountRepository.findById(passwordBinding.getUserId()).orElseThrow(() -> new BizException("账号不存在"));
        }
        throw new BizException("未找到用户账号");
    }

    public void ensureActive(UserAccount account) {
        if (!"ENABLED".equals(account.getAccountStatus())) {
            throw new BizException("账号不可用，请联系管理员");
        }
    }

    public void ensureVerifiedForBusiness(UserAccount account) {
        ensureActive(account);
        if (!"APPROVED".equals(account.getVerifyStatus())) {
            throw new BizException("实名审核未通过，暂不能提交业务申请");
        }
    }
}
