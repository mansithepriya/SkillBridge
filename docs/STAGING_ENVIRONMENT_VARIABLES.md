# SkillBridge Staging Environment Variable Reference

**Phase:** 7.4.1 (Documentation-Only Reference — No Real Secrets Included)  
**Cross-Checked Against Code:** [application.yml](../skillbridge-web/src/main/resources/application.yml), [application-prod.yml](../skillbridge-web/src/main/resources/application-prod.yml), [DatabaseConfiguration.java](../skillbridge-web/src/main/java/com/skillbridge/web/config/DatabaseConfiguration.java), [ProductionConfigurationValidator.java](../skillbridge-web/src/main/java/com/skillbridge/web/config/ProductionConfigurationValidator.java), [WebSecurityConfig.java](../skillbridge-web/src/main/java/com/skillbridge/web/config/WebSecurityConfig.java), [Dockerfile](../Dockerfile), [functions/api/[[path]].js](../skillbridge-frontend/functions/api/[[path]].js), [apiClient.js](../skillbridge-frontend/src/api/apiClient.js)

> **Security Rule:** Never store real secrets in Git, `.env` files, client `VITE_*` variables, logs, or documentation. Never expose `SKILLBRIDGE_PROXY_SECRET`, `PROXY_SHARED_SECRET`, `BACKEND_ORIGIN`, or database credentials to the browser.

---

## 1. Railway Backend Service (`skillbridge-web`)

| Variable Name | Owning Service | Secret? | Visibility | Required / Optional | How to Generate or Obtain (Placeholder) |
|---|---|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Railway Backend (`Dockerfile` default: `prod`) | No | Server-side | **Required** | Fixed string `prod` (set in `Dockerfile`; confirm in Railway env). |
| `PORT` | Railway Platform (runtime-injected) | No | Server-side | **Required** (Platform-managed) | Automatically injected by Railway; passed to Tomcat via `-Dserver.port=${PORT:-8080}`. |
| `SERVER_PORT` | Railway Backend (`application.yml` fallback) | No | Server-side | Optional | Leave unset; `Dockerfile` overrides via `-Dserver.port=${PORT:-8080}`. |
| `JAVA_OPTS` | Railway Backend (`Dockerfile` default) | No | Server-side | Optional | Default: `-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=25.0 -Djava.security.egd=file:/dev/./urandom`. |
| `SKILLBRIDGE_DB_URL` | Railway Backend | **Sensitive** (internal topology) | Server-side only | **Required** | Construct from Railway MySQL private DNS (`${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}`): `jdbc:mysql://mysql.railway.internal:3306/skillbridge_staging?sslMode=REQUIRED&serverTimezone=UTC&useUnicode=true&characterEncoding=UTF-8`. Must use `sslMode=REQUIRED`, `VERIFY_CA`, `VERIFY_IDENTITY`, or `requireSSL=true` (`PREFERRED`/`DISABLED` fail startup). Fallback `SPRING_DATASOURCE_URL` supported. |
| `SKILLBRIDGE_DB_USER` | Railway Backend | No (treat as sensitive) | Server-side only | **Required** | Restricted staging DB account name: `skillbridge_app` (never `root`). Fallback `SPRING_DATASOURCE_USERNAME` supported. |
| `SKILLBRIDGE_DB_PASSWORD` | Railway Backend | **Yes (Secret)** | Server-side only | **Required** | Cryptographically random >= 24-char password generated when creating `skillbridge_app` in Railway MySQL (`openssl rand -base64 24`). Fallback `SPRING_DATASOURCE_PASSWORD` supported. Empty value refuses startup. |
| `SKILLBRIDGE_PROXY_SECRET` | Railway Backend | **Yes (Secret)** | Server-side only | **Required** | Cryptographically random >= 32-char token (`openssl rand -hex 32`). **Must exactly match** Cloudflare Pages `PROXY_SHARED_SECRET`. Startup fails if < 32 chars. |
| `CORS_ALLOWED_ORIGINS` | Railway Backend | No | Server-side | **Required** | Exact comma-separated `https://` origin(s) of Cloudflare Pages staging site (e.g., `https://<staging-project>.pages.dev` or `https://staging.example.com`). No wildcards (`*`), no `http://`, no `localhost` fallback. |
| `SESSION_COOKIE_SECURE` | Railway Backend | No | Server-side | **Required** (`prod` default `true`) | Must remain `true`; `ProductionConfigurationValidator` aborts startup if `false`. |
| `SESSION_COOKIE_SAMESITE` | Railway Backend | No | Server-side | Optional (`prod` default `lax`) | Use `lax` for same-origin Cloudflare Pages `/api/*` proxy. |
| `FORWARD_HEADERS_STRATEGY` | Railway Backend | No | Server-side | Optional (`prod` default `native`) | Keep `native` (Tomcat `RemoteIpValve` checks internal RFC1918/CGNAT hops right-to-left). |
| `DB_POOL_MAX_SIZE` | Railway Backend | No | Server-side | Optional (`prod` default `15`) | Integer <= MySQL server `max_connections` headroom (e.g., `10`–`15`). |
| `DB_POOL_MIN_IDLE` | Railway Backend | No | Server-side | Optional (`prod` default `2`) | Integer idle pool connections (`2`). |
| `AUTH_RATE_LIMIT_ENABLED` | Railway Backend | No | Server-side | Optional (`default: true`) | Keep `true` in staging. |
| `AUTH_LOGIN_RATE_LIMIT_MAX` | Railway Backend | No | Server-side | Optional (`default: 15`) | Max failed/attempted `POST /api/auth/login` calls per IP per window. |
| `AUTH_LOGIN_RATE_LIMIT_WINDOW_SECONDS` | Railway Backend | No | Server-side | Optional (`default: 60`) | Window duration in seconds for login rate limiting. |
| `AUTH_REGISTER_RATE_LIMIT_MAX` | Railway Backend | No | Server-side | Optional (`default: 10`) | Max `POST /api/auth/register` calls per IP per window. |
| `AUTH_REGISTER_RATE_LIMIT_WINDOW_SECONDS` | Railway Backend | No | Server-side | Optional (`default: 60`) | Window duration in seconds for registration rate limiting. |

> **QA-Only Variables (Do NOT configure in Railway Staging/Prod):** `SKILLBRIDGE_QA_DB_URL`, `SKILLBRIDGE_QA_DB_USER`, `SKILLBRIDGE_QA_DB_PASSWORD`, and `SKILLBRIDGE_QA_RUN` belong strictly to the local `qa` profile (`application-qa.yml`) and test suite.

---

## 2. Railway MySQL Service (Dedicated Staging Instance)

| Variable Name | Owning Service | Secret? | Visibility | Required / Optional | How to Generate or Obtain |
|---|---|---|---|---|---|
| `MYSQLHOST` / `MYSQL_PRIVATE_DOMAIN` | Railway MySQL (auto-generated) | Internal metadata | Server-side only | Platform-managed | Auto-assigned private hostname (e.g., `mysql.railway.internal`). |
| `MYSQLPORT` | Railway MySQL (auto-generated) | No | Server-side only | Platform-managed | Default `3306`. |
| `MYSQL_ROOT_PASSWORD` | Railway MySQL (auto-generated) | **Yes (Secret)** | Server-side only | Platform-managed | Generated by Railway MySQL service. Use strictly for one-time DB init, restricted user creation, and off-site `mysqldump` backups—never put in backend app `SKILLBRIDGE_DB_PASSWORD`. |
| `MYSQLDATABASE` | Railway MySQL (template default `railway`) | No | Server-side | Optional | Create explicit `skillbridge_staging` schema during initialization rather than reusing defaults if desired. |
| `MYSQL_PUBLIC_URL` | Railway MySQL (optional TCP proxy) | **Yes (Secret)** | Server-side / admin CLI only | Optional / Temporary | Disabled by default. Enable temporarily only for schema initialization/backup dumps, then disable immediately. |

---

## 3. Cloudflare Pages Functions (`/api/*` Edge Proxy)

Configured under Cloudflare Pages **Settings -> Environment variables** for the **Preview / Staging** and **Production** targets as plain/encrypted runtime secrets (**never** prefix with `VITE_`).

| Variable Name | Owning Service | Secret? | Visibility | Required / Optional | How to Generate or Obtain (Placeholder) |
|---|---|---|---|---|---|
| `BACKEND_ORIGIN` | Cloudflare Pages Functions (`[[path]].js`) | Sensitive (topology) | **Edge server-side only** (never bundled into JS) | **Required** | Public `https://` origin of the Railway backend service (e.g., `https://<railway-backend-service>.up.railway.app`, no trailing slash or `/api`). Non-HTTPS values return `502`. |
| `PROXY_SHARED_SECRET` | Cloudflare Pages Functions (`[[path]].js`) | **Yes (Secret)** | **Edge server-side only** (never bundled into JS) | **Required** | Must **byte-for-byte match** Railway backend `SKILLBRIDGE_PROXY_SECRET` (`>= 32` random chars). Missing value causes `[[path]].js` to reject proxy calls with `502`. |

---

## 4. Cloudflare Pages Frontend Build (`skillbridge-frontend`)

Variables visible during `vite build`. Anything prefixed with `VITE_` is embedded publicly into browser JS bundles—never place secrets here.

| Variable Name | Owning Service | Secret? | Visibility | Required / Optional | How to Generate or Obtain |
|---|---|---|---|---|---|
| `VITE_API_BASE_URL` | Cloudflare Pages Build (`vite build`) | No | **Browser-visible** (compile-time bundle) | Optional (recommended empty `""`) | Leave unset or set explicitly to empty string `""` so `apiClient.js` sends same-origin relative `/api/*` requests and Vite omits `http://localhost:8080` from `dist/`. |

---

## 5. Matching Secret Generation Procedure (Run Only When Provisioning)

When ready to provision staging credentials (outside Git and logs):
1. Generate two independent high-entropy values locally in memory / password manager:
   - Staging proxy secret (`>= 32` characters, e.g., 64 hex chars from CSPRNG).
   - Staging DB application password (`>= 24` random alphanumeric/symbol characters without shell-ambiguous quotes if needed).
2. Store the proxy secret identically in **Railway Backend** (`SKILLBRIDGE_PROXY_SECRET`) and **Cloudflare Pages Encrypted Env** (`PROXY_SHARED_SECRET`).
3. Store the DB password in MySQL (`CREATE USER 'skillbridge_app'@'%' IDENTIFIED BY ...`) and **Railway Backend** (`SKILLBRIDGE_DB_PASSWORD`).
4. Never paste either value into committed files, terminal transcripts, or CI logs.
