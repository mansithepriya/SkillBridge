package com.skillbridge.web.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for lightweight in-memory rate limiting on public
 * authentication endpoints ({@code POST /api/auth/login} and {@code POST /api/auth/register}).
 */
@ConfigurationProperties(prefix = "skillbridge.security.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;
    private int loginMaxRequests = 15;
    private long loginWindowSeconds = 60L;
    private int registerMaxRequests = 10;
    private long registerWindowSeconds = 60L;
    private int maxTrackedKeys = 10_000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getLoginMaxRequests() {
        return loginMaxRequests;
    }

    public void setLoginMaxRequests(int loginMaxRequests) {
        this.loginMaxRequests = Math.max(1, loginMaxRequests);
    }

    public long getLoginWindowSeconds() {
        return loginWindowSeconds;
    }

    public void setLoginWindowSeconds(long loginWindowSeconds) {
        this.loginWindowSeconds = Math.max(1L, loginWindowSeconds);
    }

    public int getRegisterMaxRequests() {
        return registerMaxRequests;
    }

    public void setRegisterMaxRequests(int registerMaxRequests) {
        this.registerMaxRequests = Math.max(1, registerMaxRequests);
    }

    public long getRegisterWindowSeconds() {
        return registerWindowSeconds;
    }

    public void setRegisterWindowSeconds(long registerWindowSeconds) {
        this.registerWindowSeconds = Math.max(1L, registerWindowSeconds);
    }

    public int getMaxTrackedKeys() {
        return maxTrackedKeys;
    }

    public void setMaxTrackedKeys(int maxTrackedKeys) {
        this.maxTrackedKeys = Math.max(100, maxTrackedKeys);
    }
}
