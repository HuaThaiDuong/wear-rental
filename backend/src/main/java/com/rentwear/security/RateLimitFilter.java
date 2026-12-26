package com.rentwear.security;

import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import com.rentwear.common.ApiException;
import com.rentwear.common.ErrorResponse;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/** Giới hạn số lần gọi POST /api/auth/{tên} của mỗi IP (app.security.rate-limits), vượt thì 429 TOO_MANY_REQUESTS. */
class RateLimitFilter extends OncePerRequestFilter {
    private final SecurityProperties props;
    private final RateLimiter limiter;
    private final ClientIp clientIp;
    private final ObjectMapper objectMapper;
    // So đường dẫn bằng matcher của Spring, không so chuỗi URI: /api/auth/%6Cogin cũng vào được API login
    private final Map<String, RequestMatcher> paths = new TreeMap<>();

    RateLimitFilter(SecurityProperties props, RateLimiter limiter, ObjectMapper objectMapper) {
        this.props = props;
        this.limiter = limiter;
        this.clientIp = new ClientIp(props.clientIpHeader());
        this.objectMapper = objectMapper;
        props.rateLimits().keySet().forEach(name ->
                paths.put(name, PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/api/auth/" + name)));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        for (Map.Entry<String, RequestMatcher> path : paths.entrySet()) {
            if (path.getValue().matches(request)) {
                String name = path.getKey();
                long wait = limiter.acquire(name + " " + clientIp.of(request), props.rateLimits().get(name));
                if (wait > 0) {
                    reject(response, wait);
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, long wait) throws IOException {
        ApiException ex = ApiException.tooManyRequests("TOO_MANY_REQUESTS", "Bạn thao tác quá nhanh", wait);
        response.setStatus(ex.getStatus().value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(wait));
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getOutputStream(),
                new ErrorResponse(ex.getCode(), ex.getMessage(), ex.getRetryAfterSeconds()));
    }
}
