# SkillBridge – Academic Presentation Outline (12 Slides)

**Course:** Software Development Fundamentals (B.Tech CSE, 3rd Semester)  
**Title:** SkillBridge – An Intelligent Student Skill Matching and Project Team Formation Platform  
**Live Staging URL:** `https://skillbridge-frontend-staging.up.railway.app`  
**Repository:** `https://github.com/mansithepriya/SkillBridge` (`main`, commit `d53972d`)

---

## Slide 1: Title Slide
- **Title:** SkillBridge – An Intelligent Student Skill Matching and Project Team Formation Platform
- **Subtitle:** B.Tech CSE 3rd Semester Project – Software Development Fundamentals
- **Presenter Details:** `[Student Name]`, `[USN]`, `[Section]`, `[Department]`, `[Academic Year]`
- **Repository & Live Demo URL:** GitHub (`mansithepriya/SkillBridge`), Railway Staging (`skillbridge-frontend-staging.up.railway.app`)

## Slide 2: Problem Identification & Problem Statement
- **Real-world academic challenge:** Students form capstone/course teams via informal chat groups, leading to stacked duplicate skills and missing critical competencies (e.g., all backend developers, no UI/DB capability).
- **Limitations of manual grouping:** No proficiency quantification, no project requirement weighting, no automated gap detection, and uncoordinated invitation tracking.
- **Problem statement:** Design and deploy a multi-tier, multi-paradigm platform that models student skill portfolios and weighted project needs to rank candidates, recommend complementary teams, diagnose skill gaps, and synchronize invitations safely.

## Slide 3: Objectives & Project Scope
- **Primary objectives:**
  - Secure student accounts & skill proficiency tracking (1–5 scale).
  - Weighted project skill requirement modeling (weight `0.5–10.0`, mandatory flags).
  - Deterministic weighted candidate ranking with transparent explanations.
  - Greedy team formation & prioritized skill-gap analysis.
  - Concurrency-safe invitation workflow & cloud-hosted web accessibility.
- **Scope:** Implemented shared Java 21 core (`skillbridge-core`), JavaFX desktop app (`skillbridge-desktop`), Spring Boot REST backend (`skillbridge-web`), React + Vite web client (`skillbridge-frontend`), and Railway staging deployment.

## Slide 4: System Architecture (Layered + Railway Cloud)
- **Modular separation:** `model` -> `database` (`ConnectionProvider`) -> `dao` -> `algorithm` -> `service` -> `controller` (desktop & web).
- **Deployed Railway Staging Flow:**  
  `Browser (HTTPS)` -> `skillbridge-frontend` (Node.js 22 `server.mjs` + Vite `dist/` + same-origin `/api/*` proxy) -> `skillbridge-web` (Java 21 Spring Boot `prod` profile) -> `MySQL 9` (`skillbridge_staging`, private network + `sslMode=REQUIRED`).
- *(Visual: System Architecture Diagram from `SkillBridge_Diagrams.md`)*

## Slide 5: Database Design (`skillbridge_staging`)
- **7 Normalized Tables (`utf8mb4`):** `students`, `skills` (`12` seeded catalog rows), `student_skills`, `projects`, `project_skill_requirements`, `project_members`, `team_invitations`.
- **Integrity & Concurrency Guardrails:**
  - Composite PKs on join tables (`student_skills`, `project_skill_requirements`, `project_members`).
  - `ON DELETE CASCADE` referential cleanup and `CHECK` constraints (`academic_year`, `proficiency_level`, `max_team_size`).
  - Migration V2 virtual generated columns (`pending_project_id`, `pending_recipient_id`) enforcing uniqueness on active `PENDING` invitations (`uq_pending_invitation`).

## Slide 6: Core Algorithms – Weighted Matching & Explanations
- **Weighted Skill Matching (`WeightedSkillMatcher`):**
  - Scoring strategy lambda (`linearCapped`): `ratio = min(1.0, actualLevel / minProficiency)`.
  - Total fit score: `100 * sum(weight * ratio) / sum(weight)` rounded to 1 decimal place.
  - Multi-stage tie-breaking comparator: `allMandatoryMet` -> weighted score % -> proficiency surplus -> weekly availability hours -> name.
- **Skill-Gap Analysis (`SkillGapAnalyzer`):** Computes readiness % and potential score gain per missing/under-leveled skill, prioritizing `CRITICAL` (mandatory), `HIGH`, `MEDIUM`, and `LOW`.

## Slide 7: Core Algorithms – Greedy Team Formation
- **Greedy Team Recommender (`GreedyTeamRecommender`):**
  - Models team skill coverage using max proficiency among current `ProjectMember`s for each required skill.
  - Iteratively simulates adding each non-member candidate (`max(teamLevel, candidateLevel)`), computes marginal coverage gain, picks the candidate with highest marginal gain (tie-break: individual score), and emits step-by-step `TeamPickStep` explanations until slots fill or coverage reaches `100%`.
- *(Note explicitly: deterministic weighted set-cover heuristic—no ML/AI black-box model.)*

## Slide 8: Programming Paradigms Demonstrated (Core Evaluation Focus)
- **Object-Oriented Programming (Primary):** `Identifiable`, DAO & `ConnectionProvider` interfaces, `SkillBridgeException` hierarchy, encapsulated domain models, layered service dependency injection.
- **Functional Programming:** `@FunctionalInterface ScoringStrategy`, Java Stream pipelines (`filter`, `map`, `sorted`, `Collectors.toMap`), method references, and multi-stage `Comparator` chains.
- **Procedural Programming:** Sequential validation guards, transactional row locking order in `JdbcInvitationDao.acceptInvitation()`, iterative greedy selection loops, and `PasswordHasher` PBKDF2 steps.
- **Declarative Programming:** Parameterized SQL DML/DDL with constraints & virtual generated indexes; React JSX UI rendering and React Router `Routes` configuration.

## Slide 9: Security, Proxy Isolation & Concurrency Controls
- **Authentication & Passwords:** Salted `PBKDF2WithHmacSHA256` (`65,536` iterations, constant-time `MessageDigest.isEqual`) bridged to Spring Security via `SkillBridgePasswordEncoder`.
- **CSRF & Cookies:** `CookieCsrfTokenRepository` + `SpaCsrfTokenRequestHandler` (`XSRF-TOKEN` + `X-XSRF-TOKEN`), `HttpOnly; Secure; SameSite=Lax` session cookie (`SKILLBRIDGE_SESSION`).
- **Reverse-Proxy Trust:** `server.mjs` strips spoofed headers and attaches `X-SkillBridge-Proxy-Secret`; `TrustedProxyFilter` blocks direct backend `/api/*` requests with `HTTP 403` (`/api/health` exempt) and `AuthRateLimitFilter` throttles login/register abuse (`HTTP 429`).
- **Concurrency Safety:** `JdbcInvitationDao.acceptInvitation()` uses `SELECT ... FOR UPDATE` in canonical lock order (`projects` -> `team_invitations` -> `project_members`) inside `autoCommit = false` transactions.

## Slide 10: Testing Strategy & Observed Results
- **Frontend Unit & Build Verification (Run at latest commit `d53972d`):** `9/9` Vitest test files, **`48/48` tests passed**; `vite build` succeeded (`0` secrets or `localhost:8080` in `dist/assets/*`).
- **Live Railway Staging End-to-End Verification (`task-2439`):** **`8/8` test groups passed** over HTTPS (static/SPA routing, direct-access `403` & CORS `403`, auth/cookies/CSRF, profile/skills, projects/requirements, matching/gaps, invitations/teams, logout/cleanup).
- **Backend JUnit 5 Suite Inventory:** `28` test files (`77` `@Test` methods across `skillbridge-core`, `skillbridge-desktop`, and `skillbridge-web`, not re-run during final deployment audit).
- **Pending Verification:** Interactive visual headless browser session (requires manual capture per `SCREENSHOT_CHECKLIST.md`).

## Slide 11: Live Deployment Status & Remaining Limitations
- **Railway `staging` Services Online:** `skillbridge-frontend`, `skillbridge-web`, `MySQL` (`0` public TCP proxies, `$0.00` billed against `$5.00` trial credit).
- **Remaining Limitations (Explicit):**
  - Deployed environment is `staging` on trial credits rather than hardened custom-domain production.
  - Visual browser rendering screenshots require manual capture.
  - `README.md` / `docs/STAGING_*.md` still retain pre-migration desktop/Cloudflare references outside the app code.
  - Student self-deletion endpoint does not yet exist (`10` synthetic smoke accounts await cleanup).

## Slide 12: Conclusion & Future Enhancements
- **Conclusion:** SkillBridge demonstrates clean multi-paradigm software engineering—combining OOP modularity, functional Streams/lambdas, procedural transaction safety, and declarative SQL/React—deployed cleanly on Railway.
- **Future Enhancements:** Real-time WebSocket notifications, direct peer-to-peer messaging, automated account deactivation/cleanup, CI-triggered container vulnerability scans, and domain-verified production cutover.
