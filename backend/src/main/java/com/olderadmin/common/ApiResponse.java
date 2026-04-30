package com.olderadmin.common;

import com.olderadmin.common.code.ErrorCodes;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {
    private boolean success;
    private String code;
    private String message;
    private T data;
    private String requestId;
    private String timestamp;

    public static <T> ApiResponse<T> ok(T data) {
        return ok("操作成功", data);
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .code(ErrorCodes.SUCCESS)
                .message(message)
                .data(data)
                .requestId(RequestTraceContext.currentRequestId())
                .timestamp(RequestTraceContext.currentTimestamp())
                .build();
    }

    public static <T> ApiResponse<T> fail(String message) {
        return fail(ErrorCodes.BAD_REQUEST, message);
    }

    public static <T> ApiResponse<T> fail(String code, String message) {
        return fail(code, message, null);
    }

    public static <T> ApiResponse<T> fail(String code, String message, T data) {
        return ApiResponse.<T>builder()
                .success(false)
                .code(code)
                .message(message)
                .data(data)
                .requestId(RequestTraceContext.currentRequestId())
                .timestamp(RequestTraceContext.currentTimestamp())
                .build();
    }
}
