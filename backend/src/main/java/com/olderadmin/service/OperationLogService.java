package com.olderadmin.service;

import com.olderadmin.common.RequestSourceInfo;
import com.olderadmin.model.OperationLog;
import com.olderadmin.repository.OperationLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.StringJoiner;

@Service
@RequiredArgsConstructor
public class OperationLogService {

    private final OperationLogRepository operationLogRepository;

    public void save(String operator, String module, String action, String result, String ip, String detail) {
        OperationLog log = new OperationLog();
        log.setOperatorName(operator);
        log.setModule(module);
        log.setAction(action);
        log.setResult(result);
        log.setIp(ip);
        log.setDetail(detail);
        operationLogRepository.save(log);
    }

    public void save(String operator, String module, String action, String result, RequestSourceInfo sourceInfo, String detail) {
        save(operator, module, action, result,
                sourceInfo == null ? null : sourceInfo.getRealIp(),
                detailWithSource(detail, sourceInfo));
    }

    // Keep audit detail in a predictable key=value format so later log queries and audits are easier to aggregate.
    public String buildDetail(String target, String source, String reason, String extra) {
        StringJoiner joiner = new StringJoiner(" | ");
        if (target != null && !target.isBlank()) {
            joiner.add("target=" + target);
        }
        if (source != null && !source.isBlank()) {
            joiner.add("source=" + source);
        }
        if (reason != null && !reason.isBlank()) {
            joiner.add("reason=" + reason);
        }
        if (extra != null && !extra.isBlank()) {
            joiner.add("extra=" + extra);
        }
        return joiner.toString();
    }

    private String detailWithSource(String detail, RequestSourceInfo sourceInfo) {
        if (sourceInfo == null) {
            return detail;
        }
        StringBuilder builder = new StringBuilder(detail == null ? "" : detail);
        if (sourceInfo.getHost() != null && !sourceInfo.getHost().isBlank()) {
            builder.append(" | host=").append(sourceInfo.getHost());
        }
        if (sourceInfo.getScheme() != null && !sourceInfo.getScheme().isBlank()) {
            builder.append(" | scheme=").append(sourceInfo.getScheme());
        }
        if (sourceInfo.getPort() != null && !sourceInfo.getPort().isBlank()) {
            builder.append(" | port=").append(sourceInfo.getPort());
        }
        if (sourceInfo.getForwardedFor() != null && !sourceInfo.getForwardedFor().isBlank()) {
            builder.append(" | forwardedFor=").append(sourceInfo.getForwardedFor());
        }
        return builder.toString();
    }
}
