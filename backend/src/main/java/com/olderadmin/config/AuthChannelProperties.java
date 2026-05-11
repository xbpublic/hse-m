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
        private String subscribeMessageSendUrl = "https://api.weixin.qq.com/cgi-bin/message/subscribe/send";
        private final Subscribe subscribe = new Subscribe();
    }

    @Getter
    @Setter
    public static class Subscribe {
        private boolean enabled = true;
        private String templateId = "TWfqDOecV2s1jU_fkzNZnqZmRBxy88R7asRXIeTPdDI";
        private String todayCron = "0 30 8 * * ?";
        private String tomorrowCron = "0 0 18 * * ?";
        private String zoneId = "Asia/Shanghai";
        private String page = "pages/auth/index";
        private String miniprogramState = "formal";
        private String lang = "zh_CN";
        private String activityField = "thing1";
        private String dateField = "time2";
        private String timeField = "time4";
        private String venueField = "thing3";
        private String remarkField = "thing5";
    }

    @Getter
    @Setter
    public static class Session {
        private long registerTokenExpireMinutes = 15;
        private long refreshTokenExpireDays = 30;
    }
}
