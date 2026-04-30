package com.olderadmin.security;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class UserPrincipal {
    private Long userId;
    private String username;
    private String realName;
    private String roleCode;
    private String userType;
    private String scope;
    private String loginMethod;

    public UserPrincipal(Long userId, String username, String realName, String roleCode) {
        this.userId = userId;
        this.username = username;
        this.realName = realName;
        this.roleCode = roleCode;
    }

    public UserPrincipal(Long userId, String username, String realName, String roleCode, String userType, String scope, String loginMethod) {
        this.userId = userId;
        this.username = username;
        this.realName = realName;
        this.roleCode = roleCode;
        this.userType = userType;
        this.scope = scope;
        this.loginMethod = loginMethod;
    }
}
