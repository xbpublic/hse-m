package com.olderadmin.exception;

import com.olderadmin.common.code.ErrorCodes;
import org.springframework.http.HttpStatus;

public class BizException extends RuntimeException {
    private final String code;
    private final HttpStatus status;
    private final Object data;

    public BizException(String message) {
        this(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, message, null);
    }

    public BizException(String code, String message) {
        this(HttpStatus.BAD_REQUEST, code, message, null);
    }

    public BizException(HttpStatus status, String code, String message) {
        this(status, code, message, null);
    }

    public BizException(HttpStatus status, String code, String message, Object data) {
        super(message);
        this.status = status;
        this.code = code;
        this.data = data;
    }

    public static BizException unauthorized(String message) {
        return new BizException(HttpStatus.UNAUTHORIZED, ErrorCodes.UNAUTHORIZED, message);
    }

    public static BizException forbidden(String message) {
        return new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, message);
    }

    public static BizException notFound(String message) {
        return new BizException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, message);
    }

    public static BizException conflict(String code, String message) {
        return new BizException(HttpStatus.CONFLICT, code, message);
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public Object getData() {
        return data;
    }
}
