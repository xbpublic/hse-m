package com.olderadmin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.code.ErrorCodes;
import com.olderadmin.exception.BizException;
import com.olderadmin.model.ActivityBookingRequest;
import com.olderadmin.repository.ActivityBookingRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class ActivityBookingRequestService {

    private final ActivityBookingRequestRepository activityBookingRequestRepository;
    private final ObjectMapper objectMapper;

    public <R> R execute(Long userId,
                         String requestType,
                         String clientRequestId,
                         Long occurrenceId,
                         Object requestBody,
                         Class<R> responseType,
                         Supplier<R> executor) {
        ActivityBookingRequest record = begin(userId, requestType, clientRequestId, occurrenceId, requestBody);
        if ("SUCCESS".equals(record.getRequestStatus())) {
            return deserializeResponse(record, responseType);
        }
        if ("FAILED".equals(record.getRequestStatus())) {
            throw rebuildFailure(record);
        }
        try {
            R response = executor.get();
            markSuccess(record.getId(), response);
            return response;
        } catch (BizException ex) {
            markFailure(record.getId(), ex.getCode(), ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            markFailure(record.getId(), ErrorCodes.SYSTEM_ERROR, "预约请求处理失败");
            throw ex;
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected ActivityBookingRequest begin(Long userId,
                                           String requestType,
                                           String clientRequestId,
                                           Long occurrenceId,
                                           Object requestBody) {
        String normalizedRequestId = trimToNull(clientRequestId);
        if (normalizedRequestId == null) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    ErrorCodes.ACTIVITY_BOOKING_REQUEST_ID_REQUIRED, "clientRequestId不能为空");
        }
        String normalizedRequestType = requestType == null ? "" : requestType.trim().toUpperCase();
        String requestHash = calculateRequestHash(requestBody);
        ActivityBookingRequest existing = activityBookingRequestRepository
                .findByUserIdAndRequestTypeAndClientRequestId(userId, normalizedRequestType, normalizedRequestId)
                .orElse(null);
        if (existing != null) {
            validateExisting(existing, requestHash);
            return existing;
        }

        ActivityBookingRequest record = new ActivityBookingRequest();
        record.setUserId(userId);
        record.setRequestType(normalizedRequestType);
        record.setClientRequestId(normalizedRequestId);
        record.setOccurrenceId(occurrenceId);
        record.setRequestHash(requestHash);
        record.setRequestStatus("PROCESSING");
        try {
            return activityBookingRequestRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException ex) {
            ActivityBookingRequest duplicated = activityBookingRequestRepository
                    .findByUserIdAndRequestTypeAndClientRequestId(userId, normalizedRequestType, normalizedRequestId)
                    .orElse(null);
            if (duplicated != null) {
                validateExisting(duplicated, requestHash);
                return duplicated;
            }
            throw ex;
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void markSuccess(Long requestId, Object responseBody) {
        ActivityBookingRequest record = activityBookingRequestRepository.findById(requestId)
                .orElseThrow(() -> new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "预约幂等记录不存在"));
        record.setRequestStatus("SUCCESS");
        record.setResponseBody(serializeResponse(responseBody));
        record.setFailureCode(null);
        record.setFailureMessage(null);
        record.setProcessedAt(LocalDateTime.now());
        activityBookingRequestRepository.save(record);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void markFailure(Long requestId, String code, String message) {
        ActivityBookingRequest record = activityBookingRequestRepository.findById(requestId)
                .orElseThrow(() -> new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "预约幂等记录不存在"));
        record.setRequestStatus("FAILED");
        record.setFailureCode(code);
        record.setFailureMessage(message);
        record.setProcessedAt(LocalDateTime.now());
        activityBookingRequestRepository.save(record);
    }

    private void validateExisting(ActivityBookingRequest existing, String requestHash) {
        if (!Objects.equals(existing.getRequestHash(), requestHash)) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.RESOURCE_CONFLICT, "clientRequestId已被其他请求占用，请更换后重试");
        }
        if ("PROCESSING".equals(existing.getRequestStatus())) {
            throw new BizException(HttpStatus.CONFLICT,
                    ErrorCodes.ACTIVITY_BOOKING_REQUEST_PROCESSING, "请求正在处理中，请稍后重试");
        }
    }

    private BizException rebuildFailure(ActivityBookingRequest record) {
        return new BizException(HttpStatus.BAD_REQUEST,
                Optional.ofNullable(trimToNull(record.getFailureCode())).orElse(ErrorCodes.BAD_REQUEST),
                Optional.ofNullable(trimToNull(record.getFailureMessage())).orElse("预约请求处理失败"));
    }

    private <R> R deserializeResponse(ActivityBookingRequest record, Class<R> responseType) {
        String responseBody = trimToNull(record.getResponseBody());
        if (responseBody == null) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.RESOURCE_CONFLICT, "幂等记录缺少响应快照，请更换请求号后重试");
        }
        try {
            return objectMapper.readValue(responseBody, responseType);
        } catch (JsonProcessingException ex) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "预约幂等响应解析失败");
        }
    }

    private String serializeResponse(Object responseBody) {
        try {
            return objectMapper.writeValueAsString(responseBody);
        } catch (JsonProcessingException ex) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "预约幂等响应保存失败");
        }
    }

    private String calculateRequestHash(Object requestBody) {
        try {
            String raw = objectMapper.writeValueAsString(requestBody);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (JsonProcessingException ex) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SYSTEM_ERROR, "预约幂等摘要生成失败");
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
}
