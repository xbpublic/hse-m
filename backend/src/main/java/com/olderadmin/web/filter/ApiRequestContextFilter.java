package com.olderadmin.web.filter;

import com.olderadmin.common.RequestTraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Vector;

@Component
public class ApiRequestContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = RequestTraceContext.resolveRequestId(request.getHeader(RequestTraceContext.REQUEST_ID_HEADER));
        RequestTraceContext.bindRequestId(requestId);
        response.setHeader(RequestTraceContext.REQUEST_ID_HEADER, requestId);
        try {
            filterChain.doFilter(new PageSizeCompatibleRequestWrapper(request), response);
        } finally {
            RequestTraceContext.clear();
        }
    }

    private static final class PageSizeCompatibleRequestWrapper extends HttpServletRequestWrapper {
        private final Map<String, String[]> parameterMap;

        private PageSizeCompatibleRequestWrapper(HttpServletRequest request) {
            super(request);
            this.parameterMap = buildParameterMap(request);
        }

        @Override
        public String getParameter(String name) {
            String[] values = parameterMap.get(name);
            if (values == null || values.length == 0) {
                return null;
            }
            return values[0];
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            return Collections.unmodifiableMap(parameterMap);
        }

        @Override
        public Enumeration<String> getParameterNames() {
            return new Vector<>(parameterMap.keySet()).elements();
        }

        @Override
        public String[] getParameterValues(String name) {
            return parameterMap.get(name);
        }

        private static Map<String, String[]> buildParameterMap(HttpServletRequest request) {
            Map<String, String[]> parameters = new LinkedHashMap<>(request.getParameterMap());
            String[] sizeValues = parameters.get(RequestTraceContext.SIZE_PARAMETER);
            String[] pageSizeValues = parameters.get(RequestTraceContext.PAGE_SIZE_PARAMETER);
            if ((sizeValues == null || sizeValues.length == 0) && pageSizeValues != null && pageSizeValues.length > 0) {
                parameters.put(RequestTraceContext.SIZE_PARAMETER, pageSizeValues);
            }
            if ((pageSizeValues == null || pageSizeValues.length == 0) && sizeValues != null && sizeValues.length > 0) {
                parameters.put(RequestTraceContext.PAGE_SIZE_PARAMETER, sizeValues);
            }
            return parameters;
        }
    }
}
