package com.olderadmin.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class RequestSourceResolver {

    // Centralize proxy/header parsing so audit-related code keeps one consistent source view.
    public RequestSourceInfo resolve(HttpServletRequest request) {
        String forwardedFor = firstNonBlank(
                request.getHeader("X-Forwarded-For"),
                request.getHeader("X-Real-IP")
        );
        String realIp = extractClientIp(forwardedFor);
        if (realIp == null || realIp.isBlank()) {
            realIp = request.getRemoteAddr();
        }
        return RequestSourceInfo.builder()
                .realIp(realIp)
                .forwardedFor(forwardedFor)
                .scheme(firstNonBlank(request.getHeader("X-Forwarded-Proto"), request.getScheme()))
                .host(firstNonBlank(request.getHeader("X-Forwarded-Host"), request.getHeader("Host"), request.getServerName()))
                .port(firstNonBlank(request.getHeader("X-Forwarded-Port"), String.valueOf(request.getServerPort())))
                .userAgent(request.getHeader("User-Agent"))
                .build();
    }

    private String extractClientIp(String forwardedFor) {
        if (forwardedFor == null || forwardedFor.isBlank()) {
            return null;
        }
        String[] parts = forwardedFor.split(",");
        for (String part : parts) {
            String candidate = part == null ? null : part.trim();
            if (candidate != null && !candidate.isBlank() && !"unknown".equalsIgnoreCase(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
