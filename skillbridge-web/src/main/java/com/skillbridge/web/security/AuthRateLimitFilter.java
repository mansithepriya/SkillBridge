package com.skillbridge.web.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillbridge.web.dto.ApiErrorResponse;
import com.skillbridge.web.security.AuthRateLimitService.AuthEndpoint;
import com.skillbridge.web.security.AuthRateLimitService.RateLimitDecision;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Enforces IP-scoped rate limits on {@code POST /api/auth/login} and
 * {@code POST /api/auth/register}, returning generic JSON HTTP 429 responses
 * without disclosing account existence.
 */
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private final AuthRateLimitService rateLimitService;
    private final ObjectMapper objectMapper;

    public AuthRateLimitFilter(AuthRateLimitService rateLimitService, ObjectMapper objectMapper) {
        this.rateLimitService = rateLimitService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!rateLimitService.isEnabled() || !HttpMethod.POST.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        AuthEndpoint endpoint = resolveAuthEndpoint(request);
        if (endpoint == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = TrustedProxyFilter.resolveClientIp(request);
        RateLimitDecision decision = rateLimitService.tryConsume(endpoint, clientIp);
        response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

        if (!decision.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(decision.retryAfterSeconds()));
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiErrorResponse error = new ApiErrorResponse(
                    HttpStatus.TOO_MANY_REQUESTS.value(),
                    "Too Many Requests",
                    "Too many authentication requests. Please wait before trying again.");
            objectMapper.writeValue(response.getWriter(), error);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static AuthEndpoint resolveAuthEndpoint(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        if (path == null) {
            return null;
        }
        if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if ("/api/auth/login".equals(path)) {
            return AuthEndpoint.LOGIN;
        }
        if ("/api/auth/register".equals(path)) {
            return AuthEndpoint.REGISTER;
        }
        return null;
    }
}
