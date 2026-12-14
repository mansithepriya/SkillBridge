# SkillBridge Staging Provisioning, Database & Security Checklist

**Phase:** 7.4.1 (Pre-Provisioning Checklist — Do Not Execute Until Explicitly Approved)  
**Protected Existing Databases (NEVER target for staging):**
- Local primary database: `skillbridge`
- Local QA database: `skillbridge_qa`

---

## 1. Cost, Resource & Billing Checklist

Pricing, trial allowances, and plan limits change frequently and **must be verified manually in provider billing dashboards** prior to creating paid services. Never assume a service remains permanently free.

| Provider & Service | Purpose | Expected Resource Type | May Incur Charges? | Known Limits / Unknowns (Verify Manually) | Payment Method Required? | Auto-Scale Cost Risk? | Spend Limits / Billing Alerts | Teardown / Deletion Steps |
|---|---|---|---|---|---|---|---|---|
| **Cloudflare Pages** (`skillbridge-frontend`) | Static Vite SPA hosting + `/api/*` Pages Function reverse proxy + SSL | Pages project + Workers Functions runtime | Possibly if paid add-ons enabled or free Function quotas exceeded | Verify current Free tier monthly build limits, Functions daily request quota, and commercial terms in Cloudflare dashboard before launch | Not typically for Free tier unless upgrading to Workers Paid *(verify at signup)* | Low for static assets; dynamic `/api/*` Function requests scale with traffic *(watch Workers quota / Workers Paid billing)* | Configure Cloudflare billing notifications and usage alerts in Account -> Billing | Cloudflare Dashboard -> Workers & Pages -> `skillbridge-staging` -> Settings -> **Delete project** |
| **Railway Backend Service** (`skillbridge-web`) | Java 21 Spring Boot REST API container built from root `Dockerfile` | Single containerized Linux service (CPU + RAM + network egress) | **Yes** (metered CPU/RAM/egress above any trial/plan credit) | Exact Hobby/Pro included usage credit, container RAM limit, and egress rate **require manual verification** in Railway Pricing/Usage dashboard before provisioning | Typically **Yes** beyond temporary trial credits *(verify in Railway billing)* | Replicas or vertical resource limits increase usage; keep **replicas = 1** with explicit memory cap in Railway service settings | Set Railway **Usage Limits / Hard Spend Cap & Email Alerts** in Workspace Billing settings before enabling traffic | Railway Project -> Backend Service -> Settings -> **Delete Service** (or delete entire staging project) |
| **Railway MySQL Service** (`skillbridge_staging`) | Dedicated MySQL 8.x relational database | Single-node MySQL container + persistent storage volume (`/var/lib/mysql`) | **Yes** (CPU/RAM/persistent volume GB-month + TCP proxy egress) | Exact storage GB/month rate, sleep behavior on free/trial vs always-on Hobby, and backup retention **require manual verification** | Same Railway workspace plan as backend | Storage auto-grow or public TCP proxy traffic increases usage; keep public TCP disabled | Included under Railway Workspace usage limit / hard cap | Disable public proxy, run final off-site `mysqldump`, then Railway Project -> MySQL Service -> **Remove Volume & Delete Service** |
| **GitHub Actions CI** (`.github/workflows/ci.yml`) | Automated test/build verification (no auto-deploy) | Standard `ubuntu-latest` CI runners | Possible only if private repo exceeds free monthly runner minutes | Public vs private repository free-minute quota depends on GitHub account tier *(verify manually)* | Not for public repos / within quota | Low (`workflow_dispatch` + `push`/`pull_request` on `main`/`staging` only) | GitHub Billing -> Spending Limit (`$0` limit for private Actions minutes) | Disable or delete `.github/workflows/ci.yml` |
| **Custom Staging Domain / DNS** *(Optional)* | Clean hostname instead of `*.pages.dev` | External registrar + Cloudflare DNS | Possibly registrar annual fee | Domain registration/renewal price depends on registrar/TLD | Yes if purchasing a new domain | None once registered | Registrar auto-renew settings | Remove custom domain binding in Cloudflare Pages |

---

## 2. Database Initialization Safeguards (Not Executed in Phase 7.4.1)

> **CRITICAL PROTECTION:** Local databases **`skillbridge`** and **`skillbridge_qa`** are strictly protected. Never point staging tools, Railway URLs, or migration commands at `skillbridge` or `skillbridge_qa`. Never modify local MySQL Windows service (`MySQL84`).

Execute these steps **only after** a dedicated Railway MySQL staging instance is provisioned and authorized:

1. **Verify target is newly created & empty:**
   - Confirm hostname is the new Railway staging host (`*.proxy.rlwy.net` temporarily for admin init, NEVER `localhost` / `127.0.0.1`).
   - Run `SHOW DATABASES;` and verify `skillbridge_staging` does not yet exist (or contains `0` tables).
2. **Create isolated staging database:**
   ```sql
   CREATE DATABASE IF NOT EXISTS skillbridge_staging
       CHARACTER SET utf8mb4
       COLLATE utf8mb4_unicode_ci;
   ```
3. **Verify TLS enforcement on admin & app connections:**
   - Verify server SSL status (`SHOW VARIABLES LIKE 'have_ssl';` -> `YES`, `SHOW STATUS LIKE 'Ssl_cipher';` -> non-empty when connecting with `sslMode=REQUIRED`).
4. **Inspect staging schema and seed scripts before applying:**
   - Original [database/schema.sql](../database/schema.sql) and [database/seed.sql](../database/seed.sql) remain untouched for local desktop compatibility. Use the dedicated staging copies [database/staging/schema_staging.sql](../database/staging/schema_staging.sql) and [database/staging/seed_staging.sql](../database/staging/seed_staging.sql), which explicitly target `skillbridge_staging`.
5. **Apply schema & seed initialization:**
   - Execute `database/staging/schema_staging.sql` into `skillbridge_staging`.
   - Execute `database/staging/seed_staging.sql` (`12` catalog skills) into `skillbridge_staging`.
6. **Review and validate V2 migration preconditions before executing:**
   - Inspect [database/migrations/V2__enforce_unique_pending_invitation.sql](../database/migrations/V2__enforce_unique_pending_invitation.sql).
   - Run read-only pre-check in `skillbridge_staging` to confirm zero duplicate pending `(project_id, recipient_id)` pairs (`HAVING COUNT(*) > 1` returns 0 rows).
   - Take a baseline pre-migration `mysqldump --single-transaction` snapshot.
7. **Apply V2 migration cleanly to `skillbridge_staging` (only):**
   - Execute `V2__enforce_unique_pending_invitation.sql` on `skillbridge_staging` (do NOT run against local `skillbridge` or `skillbridge_qa`).
8. **Create dedicated least-privilege application user:**
   ```sql
   CREATE USER IF NOT EXISTS 'skillbridge_app'@'%' IDENTIFIED BY '<generated-24+-char-password>';
   GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge_staging.* TO 'skillbridge_app'@'%';
   FLUSH PRIVILEGES;
   ```
   - Confirm `'skillbridge_app'@'%'` has **no** `DROP`, `ALTER`, `CREATE`, `GRANT OPTION`, or cross-database privileges (note `'%'` is restricted to Railway's private wireguard network once public TCP proxy is disabled).
9. **Verify schema, constraints, indexes, and seed counts:**
   - `USE skillbridge_staging; SHOW TABLES;` -> 7 tables (`students`, `skills`, `student_skills`, `projects`, `project_skill_requirements`, `project_members`, `team_invitations`).
   - `SHOW CREATE TABLE team_invitations;` -> verify `pending_project_id`, `pending_recipient_id`, `uq_pending_invitation`, foreign keys, and `CHECK` constraints (`chk_*`).
   - `SELECT COUNT(*) FROM skills;` -> `12`.
   - Disable Railway MySQL public TCP proxy after verification.
10. **Run staging smoke / integration verification:**
    - Configure `SKILLBRIDGE_DB_URL` (`sslMode=REQUIRED` over `mysql.railway.internal:3306`) and start `skillbridge-web`.
    - Run controlled smoke verification (health check -> register synthetic smoke user -> login -> profile/project/invitation cycle -> delete synthetic smoke user or reset staging prior to tester access).

---

## 3. Staging Security Verification Checklist

Verify every control below passes before granting access to any test user:

- [ ] **HTTPS Enforcement:** Cloudflare Pages serves frontend strictly over `https://` (`Always Use HTTPS` enabled); `BACKEND_ORIGIN` uses `https://` and non-HTTPS requests are rejected.
- [ ] **Secret Isolation:** `SKILLBRIDGE_DB_PASSWORD`, `SKILLBRIDGE_PROXY_SECRET`, `PROXY_SHARED_SECRET`, and `MYSQL_ROOT_PASSWORD` exist only in server/edge secret stores—zero secrets in Git, `.env` files, `dist/` JS bundle, or logs.
- [ ] **Cloudflare -> Railway Proxy Authentication:** Direct `curl` to `https://<railway-backend>.up.railway.app/api/projects` or `/api/auth/login` (without `X-SkillBridge-Proxy-Secret`, or with spoofed `X-SkillBridge-Client-Ip`) returns **HTTP `403 Forbidden`**.
- [ ] **Exact `/api/health` Exception:** `GET https://<railway-backend>.up.railway.app/api/health` returns HTTP `200 {"status":"UP","service":"skillbridge-web"}` without exposing secrets or stack traces; `POST /api/health` or `GET /api/projects` does not bypass proxy protection.
- [ ] **Session Cookie Security:** `SKILLBRIDGE_SESSION` includes `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`, and **no** upstream `Domain=` attribute (remains host-only on Pages origin). Session ID rotates on login and clears (`Max-Age=0`) on logout.
- [ ] **CSRF Protection:** `XSRF-TOKEN` cookie includes `Secure`, `SameSite=Lax`, `Path=/`; `POST`/`PUT`/`DELETE` via proxy without `X-XSRF-TOKEN` header returns HTTP `403`.
- [ ] **CORS Restrictions:** `CORS_ALLOWED_ORIGINS` lists only the exact `https://` Cloudflare Pages staging URL(s) (no `*`, no `http://`, no `localhost`). Requests from `https://untrusted.example.com` fail preflight (`403`) with no `Access-Control-Allow-Origin`.
- [ ] **Trusted Proxy & Rate Limiting:** `server.forward-headers-strategy=native` configured on Tomcat; repeated failed logins from one browser IP through Cloudflare trigger HTTP `429` for that IP without blocking a second distinct client IP.
- [ ] **MySQL TLS Enforcement:** `SKILLBRIDGE_DB_URL` contains `sslMode=REQUIRED` (or `VERIFY_CA`/`VERIFY_IDENTITY`) and connects over `mysql.railway.internal:3306`.
- [ ] **Database Least Privilege:** Backend connects as `skillbridge_app` (`SELECT/INSERT/UPDATE/DELETE` on `skillbridge_staging.*` only); MySQL public TCP proxy is **disabled**.
- [ ] **Non-Root Docker Runtime:** Container runs as `spring:spring` (not `root`), built with Java 21 JRE Alpine and container memory bounds.
- [ ] **Log & Error Hygiene:** Error responses (`400`, `401`, `403`, `404`, `429`, `500`) return clean `ApiErrorResponse` JSON without SQL text, Java stack traces, or credential leakage.
- [ ] **Controlled Access Gate:** Staging URL is shared with **no public testers** until all checklist items above pass and final review sign-off is given (consider Cloudflare Access / Zero Trust gate in front of staging Pages URL during initial smoke tests).
