package com.olderadmin.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.auth")
public class AuthChannelProperties {

    private final Sms sms = new Sms();
    private final Wechat wechat = new Wechat();
    private final Session session = new Session();

    @Getter
    @Setter
    public static class Sms {
        private boolean exposeDebugCode = true;
    }

    @Getter
    @Setter
    public static class Wechat {
        private boolean mockEnabled = true;
        private String mockOpenidPrefix = "mock_";
        private String mockUnionidPrefix = "mock_union_";
        private String mockMobilePrefix = "139";
        private String appid;
        private String secret;
        private String code2SessionUrl = "https://api.weixin.qq.com/sns/jscode2session";
        private String accessTokenUrl = "https://api.weixin.qq.com/cgi-bin/token";
        private String phoneNumberUrl = "https://api.weixin.qq.com/wxa/business/getuserphonenumber";
    }

    @Getter
    @Setter
    public static class Session {
        private long registerTokenExpireMinutes = 15;
        private long refreshTokenExpireDays = 30;
    }
}
