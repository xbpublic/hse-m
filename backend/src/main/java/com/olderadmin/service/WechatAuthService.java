package com.olderadmin.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.config.AuthChannelProperties;
import com.olderadmin.exception.BizException;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class WechatAuthService {

    private static final String ACCESS_TOKEN_CACHE_KEY = "wechat:access-token";

    private final AuthChannelProperties authChannelProperties;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    private final RestTemplate restTemplate = new RestTemplate();

    public WechatIdentity resolveIdentity(String loginCode) {
        if (!StringUtils.hasText(loginCode)) {
            throw new BizException("微信登录 code 不能为空");
        }
        if (authChannelProperties.getWechat().isMockEnabled()) {
            WechatIdentity identity = new WechatIdentity();
            identity.setOpenid(authChannelProperties.getWechat().getMockOpenidPrefix() + loginCode);
            identity.setUnionid(authChannelProperties.getWechat().getMockUnionidPrefix() + loginCode);
            return identity;
        }
        validateWechatAppConfig();
        String url = UriComponentsBuilder.fromHttpUrl(authChannelProperties.getWechat().getCode2SessionUrl())
                .queryParam("appid", authChannelProperties.getWechat().getAppid())
                .queryParam("secret", authChannelProperties.getWechat().getSecret())
                .queryParam("js_code", loginCode)
                .queryParam("grant_type", "authorization_code")
                .toUriString();
        try {
            String raw = restTemplate.getForObject(url, String.class);
            log.info("wechat code2Session url={}, raw={}", url, raw);
            Code2SessionResponse response = parseResponse(raw, Code2SessionResponse.class);
            if (response == null) {
                throw new BizException("微信登录失败，请稍后重试");
            }
            if (response.getErrcode() != null && response.getErrcode() != 0) {
                throw new BizException("微信登录失败：" + defaultMessage(response.getErrmsg(), response.getErrcode()));
            }
            if (!StringUtils.hasText(response.getOpenid())) {
                throw new BizException("微信登录失败：未获取到 openid");
            }
            WechatIdentity identity = new WechatIdentity();
            identity.setOpenid(response.getOpenid());
            identity.setUnionid(response.getUnionid());
            identity.setSessionKey(response.getSessionKey());
            return identity;
        } catch (RestClientException ex) {
            log.error("wechat code2Session request failed, url={}, error={}", url, ex.getMessage(), ex);
            throw new BizException("调用微信登录接口失败：" + defaultMessage(ex.getMessage(), null));
        }
    }

    public String resolveMobile(String phoneCode) {
        if (!StringUtils.hasText(phoneCode)) {
            throw new BizException("微信手机号授权凭证不能为空");
        }
        if (authChannelProperties.getWechat().isMockEnabled()) {
            String digits = String.valueOf(Math.abs(phoneCode.hashCode()));
            digits = (digits + "00000000").substring(0, 8);
            return authChannelProperties.getWechat().getMockMobilePrefix() + digits;
        }
        validateWechatAppConfig();
        String accessToken = getAccessToken();
        String url = authChannelProperties.getWechat().getPhoneNumberUrl() + "?access_token=" + accessToken;
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, String>> request = new HttpEntity<>(Map.of("code", phoneCode), headers);
        try {
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, request, String.class);
            log.info("wechat getPhoneNumber url={}, phoneCode={}, status={}, raw={}", url, phoneCode, response.getStatusCode(), response.getBody());
            GetPhoneNumberResponse body = parseResponse(response.getBody(), GetPhoneNumberResponse.class);
            if (body == null) {
                throw new BizException("微信手机号授权失败，请稍后重试");
            }
            if (body.getErrcode() != null && body.getErrcode() != 0) {
                throw new BizException("微信手机号授权失败：" + defaultMessage(body.getErrmsg(), body.getErrcode()));
            }
            if (body.getPhoneInfo() == null || !StringUtils.hasText(body.getPhoneInfo().getPhoneNumber())) {
                throw new BizException("微信手机号授权失败：未获取到手机号");
            }
            return body.getPhoneInfo().getPhoneNumber();
        } catch (HttpStatusCodeException ex) {
            log.error("wechat getPhoneNumber http failed, url={}, phoneCode={}, status={}, body={}", url, phoneCode, ex.getStatusCode(), ex.getResponseBodyAsString(), ex);
            throw new BizException("调用微信手机号接口失败：HTTP " + ex.getRawStatusCode() + " " + defaultMessage(ex.getResponseBodyAsString(), null));
        } catch (RestClientException ex) {
            log.error("wechat getPhoneNumber request failed, url={}, phoneCode={}, error={}", url, phoneCode, ex.getMessage(), ex);
            throw new BizException("调用微信手机号接口失败：" + defaultMessage(ex.getMessage(), null));
        }
    }

    public PhoneExchangeResult exchangePhoneCode(String phoneCode) {
        String mobile = resolveMobile(phoneCode);
        PhoneExchangeResult result = new PhoneExchangeResult();
        result.setMobile(mobile);
        result.setPhoneCode(phoneCode);
        return result;
    }

    public LegacyPhoneDecryptResult decryptLegacyPhone(String loginCode, String encryptedData, String iv) {
        if (!StringUtils.hasText(loginCode) || !StringUtils.hasText(encryptedData) || !StringUtils.hasText(iv)) {
            throw new BizException("旧方式手机号解密所需参数不完整");
        }
        WechatIdentity identity = resolveIdentity(loginCode);
        if (!StringUtils.hasText(identity.getSessionKey())) {
            throw new BizException("微信 session_key 不存在，无法进行旧方式手机号解密");
        }
        try {
            byte[] key = Base64.getDecoder().decode(identity.getSessionKey());
            byte[] ivBytes = Base64.getDecoder().decode(iv);
            byte[] encryptedBytes = Base64.getDecoder().decode(encryptedData);

            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(ivBytes));
            String json = new String(cipher.doFinal(encryptedBytes), StandardCharsets.UTF_8);
            log.info("wechat legacy phone decrypt raw={}", json);
            LegacyPhonePayload payload = parseResponse(json, LegacyPhonePayload.class);
            if (payload == null || !StringUtils.hasText(payload.getPhoneNumber())) {
                throw new BizException("旧方式手机号解密失败：未获取到手机号");
            }
            LegacyPhoneDecryptResult result = new LegacyPhoneDecryptResult();
            result.setPhoneNumber(payload.getPhoneNumber());
            result.setPurePhoneNumber(payload.getPurePhoneNumber());
            result.setCountryCode(payload.getCountryCode());
            result.setOpenid(identity.getOpenid());
            result.setUnionid(identity.getUnionid());
            return result;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("wechat legacy phone decrypt failed, error={}", ex.getMessage(), ex);
            throw new BizException("旧方式手机号解密失败：" + defaultMessage(ex.getMessage(), null));
        }
    }

    private String getAccessToken() {
        String cached = stringRedisTemplate.opsForValue().get(ACCESS_TOKEN_CACHE_KEY);
        if (StringUtils.hasText(cached)) {
            return cached;
        }
        String url = UriComponentsBuilder.fromHttpUrl(authChannelProperties.getWechat().getAccessTokenUrl())
                .queryParam("grant_type", "client_credential")
                .queryParam("appid", authChannelProperties.getWechat().getAppid())
                .queryParam("secret", authChannelProperties.getWechat().getSecret())
                .toUriString();
        try {
            String raw = restTemplate.getForObject(url, String.class);
            log.info("wechat accessToken url={}, raw={}", url, raw);
            StableAccessTokenResponse body = parseResponse(raw, StableAccessTokenResponse.class);
            if (body == null) {
                throw new BizException("获取微信 access_token 失败");
            }
            if (body.getErrcode() != null && body.getErrcode() != 0) {
                throw new BizException("获取微信 access_token 失败：" + defaultMessage(body.getErrmsg(), body.getErrcode()));
            }
            if (!StringUtils.hasText(body.getAccessToken())) {
                throw new BizException("获取微信 access_token 失败：未获取到 access_token");
            }
            long expiresIn = body.getExpiresIn() == null ? 7200 : body.getExpiresIn();
            stringRedisTemplate.opsForValue().set(ACCESS_TOKEN_CACHE_KEY, body.getAccessToken(), Duration.ofSeconds(Math.max(expiresIn - 300, 300)));
            return body.getAccessToken();
        } catch (RestClientException ex) {
            log.error("wechat accessToken request failed, url={}, error={}", url, ex.getMessage(), ex);
            throw new BizException("调用微信 access_token 接口失败：" + defaultMessage(ex.getMessage(), null));
        }
    }

    private void validateWechatAppConfig() {
        if (!StringUtils.hasText(authChannelProperties.getWechat().getAppid()) || !StringUtils.hasText(authChannelProperties.getWechat().getSecret())) {
            throw new BizException("微信小程序 AppID 或 AppSecret 未配置");
        }
    }

    private String defaultMessage(String errmsg, Integer errcode) {
        if (errcode == null && StringUtils.hasText(errmsg)) {
            return errmsg;
        }
        return StringUtils.hasText(errmsg) ? errmsg : "errcode=" + errcode;
    }

    private <T> T parseResponse(String raw, Class<T> clazz) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return objectMapper.readValue(raw, clazz);
        } catch (JsonProcessingException e) {
            throw new BizException("微信接口返回解析失败，请稍后重试");
        }
    }

    @Data
    public static class WechatIdentity {
        private String openid;
        private String unionid;
        private String sessionKey;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Code2SessionResponse {
        private String openid;
        private String unionid;
        @JsonProperty("session_key")
        private String sessionKey;
        private Integer errcode;
        private String errmsg;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class StableAccessTokenResponse {
        @JsonProperty("access_token")
        private String accessToken;
        @JsonProperty("expires_in")
        private Long expiresIn;
        private Integer errcode;
        private String errmsg;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GetPhoneNumberResponse {
        @JsonProperty("phone_info")
        private PhoneInfo phoneInfo;
        private Integer errcode;
        private String errmsg;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PhoneInfo {
        @JsonProperty("phoneNumber")
        private String phoneNumber;
        @JsonProperty("purePhoneNumber")
        private String purePhoneNumber;
        @JsonProperty("countryCode")
        private String countryCode;
    }

    @Data
    public static class PhoneExchangeResult {
        private String phoneCode;
        private String mobile;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class LegacyPhonePayload {
        @JsonProperty("phoneNumber")
        private String phoneNumber;
        @JsonProperty("purePhoneNumber")
        private String purePhoneNumber;
        @JsonProperty("countryCode")
        private String countryCode;
    }

    @Data
    public static class LegacyPhoneDecryptResult {
        private String phoneNumber;
        private String purePhoneNumber;
        private String countryCode;
        private String openid;
        private String unionid;
    }
}
