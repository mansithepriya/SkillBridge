package com.skillbridge.web.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillbridge.web.config.ProxyTrustProperties;
import com.skillbridge.web.dto.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * Verifies requests arrive through the authorized Cloudflare Pages reverse proxy when
 * {@code skillbridge.security.proxy.require-proxy-secret=true} (while permitting
 * platform {@code GET /api/health} probes), and securely resolves the client IP attribute
 * without trusting spoofable forwarding headers from untrusted callers.
 */
public class TrustedProxyFilter extends OncePerRequestFilter {

    public static final String VERIFIED_CLIENT_IP_ATTR = TrustedProxyFilter.class.getName() + ".CLIENT_IP";

    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$");
    private static final Pattern IPV6_LITERAL_PATTERN = Pattern.compile("^[0-9a-fA-F:]{2,45}$");

    private final ProxyTrustProperties properties;
    private final ObjectMapper objectMapper;

    public TrustedProxyFilter(ProxyTrustProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        boolean healthProbe = HttpMethod.GET.matches(request.getMethod())
                && "/api/health".equals(normalizePath(request));

        boolean secretConfigured = properties.getSharedSecret() != null && !properties.getSharedSecret().isBlank();
        boolean secretVerified = secretConfigured && matchesSecret(
                request.getHeader(properties.getSecretHeaderName()),
                properties.getSharedSecret());

        if (properties.isRequireProxySecret() && !healthProbe && !secretVerified) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), new ApiErrorResponse(
                    HttpStatus.FORBIDDEN.value(),
                    "Forbidden",
                    "Direct backend access is not permitted."));
            return;
        }

        String resolvedIp = request.getRemoteAddr();
        if (secretVerified) {
            String forwardedClientIp = request.getHeader(properties.getClientIpHeaderName());
            if (isValidIpLiteral(forwardedClientIp)) {
                resolvedIp = forwardedClientIp.trim();
            }
        }
        request.setAttribute(VERIFIED_CLIENT_IP_ATTR, resolvedIp);

        filterChain.doFilter(request, response);
    }

    public static String resolveClientIp(HttpServletRequest request) {
        Object attr = request.getAttribute(VERIFIED_CLIENT_IP_ATTR);
        if (attr instanceof String ip && !ip.isBlank()) {
            return ip;
        }
        return request.getRemoteAddr();
    }

    private static boolean matchesSecret(String candidate, String expected) {
        if (candidate == null || candidate.isEmpty() || expected == null || expected.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                candidate.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isValidIpLiteral(String candidate) {
        if (candidate == null) {
            return false;
        }
        String trimmed = candidate.trim();
        if (trimmed.isEmpty() || trimmed.length() > 45) {
            return false;
        }
        if (IPV4_PATTERN.matcher(trimmed).matches()) {
            return true;
        }
        return trimmed.contains(":") && IPV6_LITERAL_PATTERN.matcher(trimmed).matches();
    }

    private static String normalizePath(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        if (path != null && path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }
}
