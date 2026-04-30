package com.olderadmin.common;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RequestSourceInfo {
    private final String realIp;
    private final String forwardedFor;
    private final String scheme;
    private final String host;
    private final String port;
    private final String userAgent;
}
