package com.olderadmin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.RequestTraceContext;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ApiIdempotencyRecord;
import com.olderadmin.model.BaseEntity;
import com.olderadmin.repository.ApiIdempotencyRecordRepository;
import com.olderadmin.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class ApiIdempotencyService {

    private final ApiIdempotencyRecordRepository apiIdempotencyRecordRepository;
    private final ObjectMapper objectMapper;

    public <T extends BaseEntity> T executeCreate(HttpServletRequest httpServletRequest,
                                                  String endpointKey,
                                                  Object requestBody,
                                                  String resourceType,
                                                  Function<Long, Optional<T>> resourceLoader,
                                                  Supplier<T> creator) {
        String requestKey = resolveRequestKey(httpServletRequest, null);
        if (requestKey == null) {
            return creator.get();
        }

        Long operatorId = SecurityUtils.currentUser().getUserId();
        String requestHash = calculateRequestHash(requestBody);

        ApiIdempotencyRecord existing = apiIdempotencyRecordRepository
                .findByOperatorIdAndEndpointKeyAndRequestKey(operatorId, endpointKey, requestKey)
                .orElse(null);
        if (existing != null) {
            return resolveExisting(existing, requestHash, resourceLoader);
        }

        ApiIdempotencyRecord record = new ApiIdempotencyRecord();
        record.setOperatorId(operatorId);
        record.setEndpointKey(endpointKey);
        record.setRequestKey(requestKey);
        record.setRequestHash(requestHash);
        record.setResourceType(resourceType);
        record.setStatus("PROCESSING");

        try {
            apiIdempotencyRecordRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException ex) {
            ApiIdempotencyRecord duplicated = apiIdempotencyRecordRepository
                    .findByOperatorIdAndEndpointKeyAndRequestKey(operatorId, endpointKey, requestKey)
                    .orElse(null);
            if (duplicated != null) {
                return resolveExisting(duplicated, requestHash, resourceLoader);
            }
            throw ex;
        }

        T saved = creator.get();
        record.setResourceId(saved.getId());
        record.setStatus("SUCCESS");
        apiIdempotencyRecordRepository.save(record);
        return saved;
    }

    public <R> R execute(HttpServletRequest httpServletRequest,
                         String endpointKey,
                         String fallbackRequestKey,
                         Object requestBody,
                         Class<R> responseType,
                         Supplier<R> executor) {
        String requestKey = resolveRequestKey(httpServletRequest, fallbackRequestKey);
        if (requestKey == null) {
            return executor.get();
        }

        Long operatorId = SecurityUtils.currentUser().getUserId();
        String requestHash = calculateRequestHash(requestBody);
        ApiIdempotencyRecord existing = apiIdempotencyRecordRepository
                .findByOperatorIdAndEndpointKeyAndRequestKey(operatorId, endpointKey, requestKey)
                .orElse(null);
        if (existing != null) {
            return resolveExistingResponse(existing, requestHash, responseType);
        }

        ApiIdempotencyRecord record = new ApiIdempotencyRecord();
        record.setOperatorId(operatorId);
        record.setEndpointKey(endpointKey);
        record.setRequestKey(requestKey);
        record.setRequestHash(requestHash);
        record.setResourceType("GENERIC");
        record.setStatus("PROCESSING");

        try {
            apiIdempotencyRecordRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException ex) {
            ApiIdempotencyRecord duplicated = apiIdempotencyRecordRepository
                    .findByOperatorIdAndEndpointKeyAndRequestKey(operatorId, endpointKey, requestKey)
                    .orElse(null);
            if (duplicated != null) {
                return resolveExistingResponse(duplicated, requestHash, responseType);
            }
            throw ex;
        }

        R response = executor.get();
        record.setResponseBody(serializeResponse(response));
        record.setStatus("SUCCESS");
        apiIdempotencyRecordRepository.save(record);
        return response;
    }

    private <T extends BaseEntity> T resolveExisting(ApiIdempotencyRecord existing,
                                                     String requestHash,
                                                     Function<Long, Optional<T>> resourceLoader) {
        if (!Objects.equals(existing.getRequestHash(), requestHash)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "X-Request-Id 已被其他请求占用，请更换后重试");
        }
        if ("SUCCESS".equals(existing.getStatus()) && existing.getResourceId() != null) {
            return resourceLoader.apply(existing.getResourceId())
                    .orElseThrow(() -> new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "幂等记录已存在，但目标资源不存在，请更换 X-Request-Id 后重试"));
        }
        throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "请求正在处理中，请稍后重试");
    }

    private <R> R resolveExistingResponse(ApiIdempotencyRecord existing,
                                          String requestHash,
                                          Class<R> responseType) {
        if (!Objects.equals(existing.getRequestHash(), requestHash)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "X-Request-Id 已被其他请求占用，请更换后重试");
        }
        if ("SUCCESS".equals(existing.getStatus()) && trimToNull(existing.getResponseBody()) != null) {
            return deserializeResponse(existing.getResponseBody(), responseType);
        }
        if ("SUCCESS".equals(existing.getStatus())) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "幂等记录已存在，但缺少响应快照，请更换请求号后重试");
        }
        throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "请求正在处理中，请稍后重试");
    }

    private <R> String serializeResponse(R responseBody) {
        try {
            return objectMapper.writeValueAsString(responseBody);
        } catch (JsonProcessingException ex) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "幂等响应快照保存失败");
        }
    }

    private <R> R deserializeResponse(String responseBody, Class<R> responseType) {
        try {
            return objectMapper.readValue(responseBody, responseType);
        } catch (JsonProcessingException ex) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "幂等响应快照解析失败");
        }
    }

    private String calculateRequestHash(Object requestBody) {
        try {
            String raw = objectMapper.writeValueAsString(requestBody);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (JsonProcessingException ex) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "请求幂等摘要生成失败");
        } catch (NoSuchAlgorithmException ex) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "系统摘要算法不可用");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String resolveRequestKey(HttpServletRequest httpServletRequest, String fallbackRequestKey) {
        String headerValue = trimToNull(httpServletRequest == null ? null : httpServletRequest.getHeader(RequestTraceContext.REQUEST_ID_HEADER));
        return headerValue != null ? headerValue : trimToNull(fallbackRequestKey);
    }
}
