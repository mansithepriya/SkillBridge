# SkillBridge Staging Deployment Runbook

**Target Architecture:**
- **Frontend:** Cloudflare Pages (`skillbridge-frontend/`, build output `dist/`)
- **Same-Origin API Proxy:** Cloudflare Pages Function (`skillbridge-frontend/functions/api/[[path]].js`)
- **Backend API:** Railway Service built from root [Dockerfile](../Dockerfile) (Java 21 + Spring Boot `prod` profile)
- **Database:** Railway Managed MySQL 8.x (private networking + `/var/lib/mysql` persistent volume)

> **Important:** The JavaFX desktop application (`skillbridge-desktop`) and existing local databases (`skillbridge`, `skillbridge_qa`) remain untouched. Do **not** deploy secrets to Git or run staging scripts against local databases.
>
> **See also:** [STAGING_ARCHITECTURE.md](./STAGING_ARCHITECTURE.md), [STAGING_ENVIRONMENT_VARIABLES.md](./STAGING_ENVIRONMENT_VARIABLES.md), and [STAGING_PROVISIONING_CHECKLIST.md](./STAGING_PROVISIONING_CHECKLIST.md).

---

## 1. Cloudflare Pages Setup (Frontend + `/api/*` Proxy)

1. Connect the Git repository to **Cloudflare Pages**.
2. Set build configuration:
   - **Root directory:** `skillbridge-frontend`
   - **Build command:** `npm run build`
   - **Build output directory:** `dist`
3. Configure **Environment variables** (encrypted/server-side for Pages Functions — **never** prefixed with `VITE_`):
   - `BACKEND_ORIGIN` = `https://<your-railway-backend-service>.up.railway.app`
   - `PROXY_SHARED_SECRET` = `<same-32+-char-random-secret-set-on-Railway>`
   - `VITE_API_BASE_URL` = `` (leave empty or unset so production builds emit relative `/api/...` calls)
4. Routing behavior included in repository:
   - [public/_routes.json](../skillbridge-frontend/public/_routes.json) routes `/api/*` exclusively to [functions/api/[[path]].js](../skillbridge-frontend/functions/api/[[path]].js).
   - Non-`/api/*` paths serve static files or fall back to `/index.html` (`200 OK`) for React Router (`BrowserRouter`).
   - `functions/api/[[path]].js` strips client-spoofed `X-Forwarded-*`, `X-Real-IP`, `X-SkillBridge-Proxy-Secret`, and `X-SkillBridge-Client-Ip` headers, injects `X-SkillBridge-Proxy-Secret` and edge-verified `CF-Connecting-IP` (`X-SkillBridge-Client-Ip`), forwards bodies with `duplex: 'half'`, preserves status codes (safely handling `204`/`304` null bodies) and multi-value `Set-Cookie` headers (`getSetCookie()`), and removes any backend `Domain=` attribute so cookies remain host-only on the Pages origin.

---

## 2. Railway Backend & MySQL Setup

### A. MySQL Service
1. Inside a single Railway project, provision a **MySQL 8.x** service.
2. Confirm persistent volume is attached at **`/var/lib/mysql`**.
3. Keep public networking **disabled by default**; connect the backend service over Railway's private network (`mysql.railway.internal:3306` / `${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}`).
4. Enable TCP proxy (`MYSQL_PUBLIC_URL`) **temporarily** only when running one-time staging initialization or off-site dumps, then disable public TCP access afterward.

### B. Backend Service (`skillbridge-web`)
1. Create a Railway service pointing to this repository root (uses [Dockerfile](../Dockerfile) and [railway.toml](../railway.toml)).
2. Configure **Health Check**:
   - Path: `/api/health`
   - Timeout / initial delay: `60s`
3. Set Railway Service **Environment Variables** (placeholders only — never reuse local credentials):

| Variable | Staging Placeholder Value | Notes |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` | Enforces `ProductionConfigurationValidator` checks |
| `SKILLBRIDGE_DB_URL` | `jdbc:mysql://mysql.railway.internal:3306/skillbridge_staging?sslMode=REQUIRED&serverTimezone=UTC&useUnicode=true&characterEncoding=UTF-8` | Private mesh URL enforcing TLS (`PREFERRED`/`DISABLED` rejected in `prod`; use `VERIFY_CA`/`VERIFY_IDENTITY` if a CA cert truststore is mounted) |
| `SKILLBRIDGE_DB_USER` | `skillbridge_app` | Restricted app user (not `root`) |
| `SKILLBRIDGE_DB_PASSWORD` | `<strong-generated-password>` | Never `""` (`prod` refuses empty passwords) |
| `SKILLBRIDGE_PROXY_SECRET` | `<32+-char-random-secret>` | Must match Cloudflare Pages `PROXY_SHARED_SECRET`; blocks direct bypass calls to Railway |
| `SESSION_COOKIE_SECURE` | `true` | Mandatory in `prod` (`Secure` on `SKILLBRIDGE_SESSION` & `XSRF-TOKEN`) |
| `SESSION_COOKIE_SAMESITE` | `lax` | Aligns with same-origin Cloudflare Pages `/api` proxy |
| `FORWARD_HEADERS_STRATEGY` | `native` | Tomcat `RemoteIpValve` restricts `X-Forwarded-*` trust to RFC1918/CGNAT internal proxy hops only |
| `CORS_ALLOWED_ORIGINS` | `https://<your-pages-domain>.pages.dev` | Comma-separated explicit `https://` origins (note: no `*` wildcards allowed—list exact staging branch/preview domains if preview deploys share this backend, or use a dedicated alias URL) |
| `DB_POOL_MAX_SIZE` | `15` | Tune to MySQL `max_connections` |
| `DB_POOL_MIN_IDLE` | `2` | Warm HikariCP pool |
| `AUTH_LOGIN_RATE_LIMIT_MAX` | `15` | Per-IP login attempts per window |
| `AUTH_LOGIN_RATE_LIMIT_WINDOW_SECONDS` | `60` | Login window duration |
| `AUTH_REGISTER_RATE_LIMIT_MAX` | `10` | Per-IP registrations per window |
| `AUTH_REGISTER_RATE_LIMIT_WINDOW_SECONDS` | `60` | Registration window duration |

### C. Resource Monitoring & Backup / Recovery
- **Resource Monitoring:** Monitor Railway CPU, JVM heap/RSS (`-XX:MaxRAMPercentage=75.0` inside container limits), HikariCP active connections, and `/api/health` uptime alerts in Railway Metrics.
- **Backup & Recovery:**
  1. Do not rely solely on platform volume snapshots. Schedule periodic `mysqldump` backups over the private network (or temporary TCP proxy):
     ```bash
     mysqldump -h <host> -P <port> -u root -p --single-transaction --routines --triggers skillbridge_staging > skillbridge_staging_$(date +%F).sql
     ```
  2. Store encrypted dumps outside Railway (e.g., private S3 / Cloudflare R2 bucket).
  3. Test restore periodically into a scratch schema before promoting staging changes to production.

---

## 3. Staging Database Initialization Procedure

Perform these steps on the **fresh empty Railway MySQL staging instance** (never run against local `skillbridge` or `skillbridge_qa`):

1. **Create a new, empty staging database:**
   ```sql
   CREATE DATABASE IF NOT EXISTS skillbridge_staging
       CHARACTER SET utf8mb4
       COLLATE utf8mb4_unicode_ci;
   ```
2. **Apply staging schema (`database/staging/schema_staging.sql`) targeting `skillbridge_staging`:**
   *(Uses a dedicated staging copy so local desktop `database/schema.sql` remains untouched.)*
   ```bash
   mysql -h <host> -P <port> -u root -p --ssl-mode=REQUIRED skillbridge_staging < database/staging/schema_staging.sql
   ```
3. **Apply staging seed data (`database/staging/seed_staging.sql`) into `skillbridge_staging`:**
   ```bash
   mysql -h <host> -P <port> -u root -p --ssl-mode=REQUIRED skillbridge_staging < database/staging/seed_staging.sql
   ```
4. **Review and test V2 migration (`V2__enforce_unique_pending_invitation.sql`) on `skillbridge_staging`:**
   - First verify `0` duplicate `PENDING` pairs:
     ```sql
     USE skillbridge_staging;
     SELECT project_id, recipient_id, COUNT(*) AS pending_count
     FROM team_invitations
     WHERE status = 'PENDING'
     GROUP BY project_id, recipient_id
     HAVING COUNT(*) > 1;
     ```
   - Apply [database/migrations/V2__enforce_unique_pending_invitation.sql](../database/migrations/V2__enforce_unique_pending_invitation.sql) to `skillbridge_staging`.
   - Test with a scratch transaction (rolled back) or test records that inserting two `PENDING` rows for the same `(project_id, recipient_id)` fails with error `1062` (`uq_pending_invitation`), while multiple `CANCELLED` / `REJECTED` rows still succeed.
5. **Verify constraints and indexes:**
   ```sql
   SHOW TABLES FROM skillbridge_staging;
   SHOW CREATE TABLE skillbridge_staging.team_invitations\G
   SHOW INDEX FROM skillbridge_staging.team_invitations;
   ```
   Confirm `uq_pending_invitation`, `idx_invitations_recipient_status`, `idx_invitations_project_status`, foreign keys, and `chk_*` constraints exist.
6. **Create a restricted application database user:**
   ```sql
   CREATE USER IF NOT EXISTS 'skillbridge_app'@'%' IDENTIFIED BY '<strong-generated-password>';
   GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge_staging.* TO 'skillbridge_app'@'%';
   FLUSH PRIVILEGES;
   ```
   Verify `skillbridge-web` boots cleanly with `skillbridge_app` against `/api/health` and disable Railway MySQL public TCP access.
