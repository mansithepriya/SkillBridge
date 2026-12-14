package com.skillbridge.web.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Fails startup immediately if the {@code prod} profile is launched without
 * HTTPS session cookie enforcement, TLS-enforcing MySQL JDBC URL,
 * proxy origin secret enforcement, explicit HTTPS CORS allowlist origins,
 * or required external database configuration.
 */
@Component
@Profile("prod")
public class ProductionConfigurationValidator {

    private static final int MIN_PROXY_SECRET_LENGTH = 32;

    private final DatabaseProperties databaseProperties;
    private final ProxyTrustProperties proxyTrustProperties;
    private final Environment environment;
    private final boolean sessionCookieSecure;
    private final boolean sessionCookieHttpOnly;
    private final String sessionCookieSameSite;
    private final String corsAllowedOriginsRaw;

    public ProductionConfigurationValidator(
            DatabaseProperties databaseProperties,
            ProxyTrustProperties proxyTrustProperties,
            Environment environment,
            @Value("${server.servlet.session.cookie.secure:false}") boolean sessionCookieSecure,
            @Value("${server.servlet.session.cookie.http-only:true}") boolean sessionCookieHttpOnly,
            @Value("${server.servlet.session.cookie.same-site:lax}") String sessionCookieSameSite,
            @Value("${skillbridge.cors.allowed-origins:}") String corsAllowedOriginsRaw) {
        this.databaseProperties = databaseProperties;
        this.proxyTrustProperties = proxyTrustProperties;
        this.environment = environment;
        this.sessionCookieSecure = sessionCookieSecure;
        this.sessionCookieHttpOnly = sessionCookieHttpOnly;
        this.sessionCookieSameSite = sessionCookieSameSite;
        this.corsAllowedOriginsRaw = corsAllowedOriginsRaw;
    }

    @PostConstruct
    public void validate() {
        if (!sessionCookieSecure) {
            throw new IllegalStateException(
                    "Production profile requires SESSION_COOKIE_SECURE=true (HTTPS session cookies).");
        }
        if (!sessionCookieHttpOnly) {
            throw new IllegalStateException(
                    "Production profile requires HttpOnly session cookies.");
        }
        if (sessionCookieSameSite == null || sessionCookieSameSite.isBlank()) {
            throw new IllegalStateException(
                    "Production profile requires an explicit session cookie SameSite policy (Lax, Strict, or None).");
        }
        if (!proxyTrustProperties.isRequireProxySecret()
                || proxyTrustProperties.getSharedSecret().trim().length() < MIN_PROXY_SECRET_LENGTH) {
            throw new IllegalStateException(
                    "Production profile requires SKILLBRIDGE_PROXY_SECRET (>= 32 characters) with proxy secret enforcement enabled.");
        }
        if (!databaseProperties.isEnabled()) {
            throw new IllegalStateException(
                    "Production profile requires skillbridge.db.enabled=true.");
        }

        String url = firstText(
                databaseProperties.getUrl(),
                environment.getProperty("SKILLBRIDGE_DB_URL"),
                environment.getProperty("SPRING_DATASOURCE_URL"));
        String username = firstText(
                databaseProperties.getUsername(),
                environment.getProperty("SKILLBRIDGE_DB_USER"),
                environment.getProperty("SPRING_DATASOURCE_USERNAME"));
        String password = firstPassword(
                databaseProperties.getPassword(),
                environment.getProperty("SKILLBRIDGE_DB_PASSWORD"),
                environment.getProperty("SPRING_DATASOURCE_PASSWORD"));

        if (!StringUtils.hasText(url) || !StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new IllegalStateException(
                    "Production profile requires SKILLBRIDGE_DB_URL, SKILLBRIDGE_DB_USER, and SKILLBRIDGE_DB_PASSWORD.");
        }
        if (!DatabaseConfiguration.hasEnforcedTlsParameter(url)) {
            throw new IllegalStateException(
                    "Production SKILLBRIDGE_DB_URL must enforce TLS (sslMode=REQUIRED, VERIFY_CA, VERIFY_IDENTITY, or requireSSL=true).");
        }

        List<String> origins = Arrays.stream((corsAllowedOriginsRaw == null ? "" : corsAllowedOriginsRaw).split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        if (origins.isEmpty()) {
            throw new IllegalStateException(
                    "Production profile requires explicit HTTPS origins in CORS_ALLOWED_ORIGINS (no localhost fallback).");
        }
        for (String origin : origins) {
            if (origin.contains("*")) {
                throw new IllegalStateException(
                        "Wildcard CORS origins are forbidden in production: " + origin);
            }
            if (!origin.toLowerCase(Locale.ROOT).startsWith("https://")) {
                throw new IllegalStateException(
                        "Production CORS_ALLOWED_ORIGINS must use https://: " + origin);
            }
        }
    }

    private static String firstText(String... candidates) {
        for (String candidate : candidates) {
            if (StringUtils.hasText(candidate)) {
                return candidate.trim();
            }
        }
        return "";
    }

    private static String firstPassword(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isEmpty()) {
                return candidate;
            }
        }
        return "";
    }
}
