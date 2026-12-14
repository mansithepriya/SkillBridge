package com.skillbridge.web.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties governing trusted reverse-proxy verification and
 * authenticated client-IP forwarding (e.g. Cloudflare Pages Function -> Railway backend).
 */
@ConfigurationProperties(prefix = "skillbridge.security.proxy")
public class ProxyTrustProperties {

    private boolean requireProxySecret = false;
    private String sharedSecret = "";
    private String secretHeaderName = "X-SkillBridge-Proxy-Secret";
    private String clientIpHeaderName = "X-SkillBridge-Client-Ip";

    public boolean isRequireProxySecret() {
        return requireProxySecret;
    }

    public void setRequireProxySecret(boolean requireProxySecret) {
        this.requireProxySecret = requireProxySecret;
    }

    public String getSharedSecret() {
        return sharedSecret;
    }

    public void setSharedSecret(String sharedSecret) {
        this.sharedSecret = sharedSecret == null ? "" : sharedSecret;
    }

    public String getSecretHeaderName() {
        return secretHeaderName;
    }

    public void setSecretHeaderName(String secretHeaderName) {
        this.secretHeaderName = (secretHeaderName == null || secretHeaderName.isBlank())
                ? "X-SkillBridge-Proxy-Secret" : secretHeaderName.trim();
    }

    public String getClientIpHeaderName() {
        return clientIpHeaderName;
    }

    public void setClientIpHeaderName(String clientIpHeaderName) {
        this.clientIpHeaderName = (clientIpHeaderName == null || clientIpHeaderName.isBlank())
                ? "X-SkillBridge-Client-Ip" : clientIpHeaderName.trim();
    }
}
