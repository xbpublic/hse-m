package com.olderadmin.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.olderadmin.common.ApiResponse;
import com.olderadmin.common.RequestTraceContext;
import com.olderadmin.common.code.ErrorCodes;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException, ServletException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(RequestTraceContext.REQUEST_ID_HEADER, RequestTraceContext.currentRequestId());
        objectMapper.writeValue(response.getWriter(),
                ApiResponse.fail(ErrorCodes.FORBIDDEN, "无权限访问"));
    }
}
