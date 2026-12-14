# SkillBridge Isolated Staging Architecture

**Phase:** 7.4.1 (Pre-Provisioning Specification — Nothing Deployed)  
**Target Stack:** React + Vite on Cloudflare Pages (`dist/` + Pages Functions) -> Java 21 + Spring Boot (`prod` profile, Docker) on Railway -> Dedicated Managed MySQL 8.x on Railway

> **Isolation Rule:** The staging environment uses a brand-new, dedicated cloud database (`skillbridge_staging`). Local `skillbridge`, QA `skillbridge_qa`, and the JavaFX desktop client (`skillbridge-desktop`) remain completely untouched.

---

## 1. Architecture Diagram

```mermaid
flowchart LR
    subgraph Browser["Student Browser (Public HTTPS Origin Only)"]
        SPA["React 18 + Vite SPA<br/>Relative /api/* requests only<br/>Cookies: SKILLBRIDGE_SESSION + XSRF-TOKEN"]
    end

    subgraph CF["Cloudflare Pages (Staging Project)"]
        Static["Static Assets + SPA Fallback<br/>(dist/index.html, HTTP 200)"]
        Fn["Pages Function Proxy<br/>functions/api/[[path]].js<br/>(_routes.json: /api/* only)<br/>• Strips spoofable X-Forwarded-* / client IP headers<br/>• Adds X-SkillBridge-Proxy-Secret<br/>• Adds X-SkillBridge-Client-Ip (CF-Connecting-IP)<br/>• Strips upstream Domain= from Set-Cookie"]
    end

    subgraph Railway["Railway Staging Project (Private Internal Mesh)"]
        Edge["Railway HTTPS Edge Proxy<br/>Terminates TLS -> Tomcat RemoteIpValve (native)"]
        App["Spring Boot Backend (skillbridge-web)<br/>Docker (Java 21 JRE Alpine, non-root spring)<br/>SPRING_PROFILES_ACTIVE=prod, PORT<br/>• TrustedProxyFilter (403 without secret; /api/health open)<br/>• CsrfFilter + AuthRateLimitFilter + SecurityChain<br/>• HikariCP (SkillBridgeProdHikariPool)"]
        DB[("Railway MySQL 8.x (Dedicated Staging)<br/>Database: skillbridge_staging<br/>User: skillbridge_app (DML only)<br/>Volume: /var/lib/mysql<br/>TLS: sslMode=REQUIRED<br/>Public TCP: Disabled after init")]
    end

    SPA -- "HTTPS Static / SPA routes" --> Static
    SPA -- "HTTPS fetch('/api/*', credentials: 'include', X-XSRF-TOKEN)" --> Fn
    Fn -- "HTTPS + X-SkillBridge-Proxy-Secret + Origin" --> Edge
    Edge -- "HTTP internal + X-Forwarded-Proto: https" --> App
    App -- "JDBC over Private Network (sslMode=REQUIRED)" --> DB
```

---

## 2. Layer Responsibilities & Isolation Guarantees

### Frontend — Cloudflare Pages (Staging)
- **Project Separation:** Provisioned as an isolated Cloudflare Pages project/branch environment (`staging`), completely separate from local Vite (`localhost:5173`).
- **Build & Routing Configuration:**
  - Root directory: `skillbridge-frontend`
  - Build command: `npm run build`
  - Output directory: `dist`
  - [public/_routes.json](../skillbridge-frontend/public/_routes.json) routes only `/api/*` to [functions/api/[[path]].js](../skillbridge-frontend/functions/api/[[path]].js); React Router paths (`/dashboard`, `/projects/:id`, `/invitations`, `/teams`, `/profile`) fall back to `dist/index.html`.
- **Zero Hardcoded Localhost URLs:** [apiClient.js](../skillbridge-frontend/src/api/apiClient.js) defaults `resolveApiBaseUrl()` to `""` whenever `import.meta.env.PROD` is true (tree-shaking `http://localhost:8080` out of `dist/`, verified by `.github/workflows/ci.yml`).
- **Same-Origin Cookie Compatibility:** Because the browser communicates exclusively with `https://<staging-pages-origin>`, both `SKILLBRIDGE_SESSION` (`HttpOnly; Secure; SameSite=Lax; Path=/`) and `XSRF-TOKEN` (`Secure; SameSite=Lax; Path=/`, readable via `document.cookie`) remain first-party host-only cookies.

### Backend — Railway Docker Service (`skillbridge-web`)
- **Container Runtime:** Built from root [Dockerfile](../Dockerfile) (excluding `skillbridge-desktop/src/`, `skillbridge-frontend/`, `config/`, and `.env*` via [.dockerignore](../.dockerignore)):
  - Java 21 LTS (`eclipse-temurin:21-jre-alpine`), executed as non-root `spring:spring`.
  - Container-aware JVM limits (`-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=25.0`).
  - Dynamic platform port binding (`-Dserver.port=${PORT:-8080}`).
  - Enforced `SPRING_PROFILES_ACTIVE=prod`.
- **Health & Lifecycle:** Configured in [railway.toml](../railway.toml) (`healthcheckPath = "/api/health"`, `healthcheckTimeout = 60`, `restartPolicyType = "on_failure"`).
- **Direct-Bypass Protection & Trusted Proxies:**
  - Direct callers to Railway's backend URL cannot forge identity or rate-limit IPs: [application-prod.yml](../skillbridge-web/src/main/resources/application-prod.yml) enforces `server.forward-headers-strategy: native` (Tomcat `RemoteIpValve` right-to-left CGNAT/RFC1918 checks) and `skillbridge.security.proxy.require-proxy-secret: true`.
  - [TrustedProxyFilter.java](../skillbridge-web/src/main/java/com/skillbridge/web/security/TrustedProxyFilter.java) validates `X-SkillBridge-Proxy-Secret` in constant time (`MessageDigest.isEqual`) on all endpoints except Railway's platform `GET /api/health` check, returning `403 Forbidden` if missing or invalid.
  - [AuthRateLimitFilter.java](../skillbridge-web/src/main/java/com/skillbridge/web/security/AuthRateLimitFilter.java) reads client IP exclusively from `TrustedProxyFilter.resolveClientIp(request)`.
- **Startup Guardrails:** [ProductionConfigurationValidator.java](../skillbridge-web/src/main/java/com/skillbridge/web/config/ProductionConfigurationValidator.java) aborts startup if `SESSION_COOKIE_SECURE != true`, HTTP-only is false, `SKILLBRIDGE_PROXY_SECRET < 32` chars, database credentials/URL are missing, TLS mode is weak (`PREFERRED`/`DISABLED`/omitted), or `CORS_ALLOWED_ORIGINS` is empty, wildcard (`*`), or non-HTTPS.

### Database — Dedicated Railway MySQL 8.x (`skillbridge_staging`)
- **Strict Isolation:** Fresh MySQL 8.x instance provisioned solely for staging; local `skillbridge` and QA `skillbridge_qa` databases are never referenced or connected.
- **Least-Privilege Account:** Dedicated `skillbridge_app` user with `SELECT, INSERT, UPDATE, DELETE` limited to `skillbridge_staging.*` (administrative `root` credentials used only for one-time initialization and backups).
- **Private Networking & TLS:** Accessed over Railway's private internal DNS (`mysql.railway.internal:3306`) with `sslMode=REQUIRED` enforced in [DatabaseConfiguration.java](../skillbridge-web/src/main/java/com/skillbridge/web/config/DatabaseConfiguration.java). Public TCP proxy access remains disabled except during initial schema setup or manual logical dumps.
- **Initialization Order:** Provision empty `skillbridge_staging` -> apply schema & seed cleanly -> review & apply [V2__enforce_unique_pending_invitation.sql](../database/migrations/V2__enforce_unique_pending_invitation.sql) -> verify constraints/indexes -> create `skillbridge_app`.

---

## 3. Related Documents
- [docs/STAGING_ENVIRONMENT_VARIABLES.md](./STAGING_ENVIRONMENT_VARIABLES.md)
- [docs/STAGING_PROVISIONING_CHECKLIST.md](./STAGING_PROVISIONING_CHECKLIST.md)
- [docs/STAGING_DEPLOYMENT.md](./STAGING_DEPLOYMENT.md)
