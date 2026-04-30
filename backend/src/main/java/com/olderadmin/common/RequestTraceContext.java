package com.olderadmin.common;

import org.slf4j.MDC;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public final class RequestTraceContext {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String REQUEST_ID_MDC_KEY = "requestId";
    public static final String PAGE_SIZE_PARAMETER = "pageSize";
    public static final String SIZE_PARAMETER = "size";

    private static final ZoneId SHANGHAI_ZONE = ZoneId.of("Asia/Shanghai");

    private RequestTraceContext() {
    }

    public static String resolveRequestId(String requestId) {
        if (hasText(requestId)) {
            return requestId.trim();
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    public static void bindRequestId(String requestId) {
        MDC.put(REQUEST_ID_MDC_KEY, requestId);
    }

    public static String currentRequestId() {
        String requestId = MDC.get(REQUEST_ID_MDC_KEY);
        if (hasText(requestId)) {
            return requestId;
        }
        String generated = resolveRequestId(null);
        bindRequestId(generated);
        return generated;
    }

    public static String currentTimestamp() {
        return OffsetDateTime.now(SHANGHAI_ZONE)
                .truncatedTo(ChronoUnit.SECONDS)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    public static void clear() {
        MDC.remove(REQUEST_ID_MDC_KEY);
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
