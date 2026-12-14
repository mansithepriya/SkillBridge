# SkillBridge – Editable Mermaid Diagrams

All diagrams below reflect the verified repository implementation (`d53972d99993395b55de2a940718738c7b78c681`) and live Railway staging deployment (`skillbridge-staging`). Copy any fenced `mermaid` block into Markdown previewers, Mermaid Live Editor, or documentation tools to render or edit.

---

## 1. System Architecture Diagram (Deployed Railway Staging)

```mermaid
flowchart LR
    subgraph Client["Client Browser (HTTPS)"]
        ReactSPA["React 18 + Vite 6 SPA\nRelative /api/* requests\nCookies: SKILLBRIDGE_SESSION + XSRF-TOKEN"]
    end

    subgraph RailwayEnv["Railway Staging Project: skillbridge-staging (Region: iad)"]
        subgraph FE["Service: skillbridge-frontend (Node.js 22 Alpine, non-root node)"]
            Static["Static Server (dist/)\n+ SPA Fallback (index.html)\n+ GET /healthz (HTTP 200)"]
            Proxy["Same-Origin Reverse Proxy\nserver.mjs (/api/*)\n- Strips spoofed X-Forwarded-* headers\n- Injects X-SkillBridge-Proxy-Secret\n- Sets X-SkillBridge-Client-Ip\n- Removes upstream Domain= in Set-Cookie"]
        end

        subgraph BE["Service: skillbridge-web (Java 21 + Spring Boot 3.4.13, non-root spring)"]
            Filters["Security Filter Chain\nTrustedProxyFilter -> CsrfFilter -> AuthRateLimitFilter\nCORS_ALLOWED_ORIGINS = frontend origin"]
            WebAPI["REST Controllers (9 controllers + DTOs)\nSpring Security 6 Session + PBKDF2"]
            Core["Shared Core Module (skillbridge-core)\nServices, Algorithms, DAOs, HikariCP"]
        end

        subgraph DB["Service: MySQL (mysql:9 / MySQL 9.7.4, Private Network)"]
            Schema["Database: skillbridge_staging\n7 Tables + V2 Unique Pending Constraint\nUser: skillbridge_app (DML + REQUIRE SSL)\nPublic TCP Proxies: 0"]
        end
    end

    subgraph Desktop["Shared Desktop Client (Local Module)"]
        FX["skillbridge-desktop\nJavaFX 21 UI reusing skillbridge-core"]
    end

    ReactSPA -- "HTTPS Static & SPA routes" --> Static
    ReactSPA -- "HTTPS fetch('/api/*', credentials: include)" --> Proxy
    Proxy -- "HTTPS + X-SkillBridge-Proxy-Secret + Origin" --> Filters
    Filters --> WebAPI --> Core
    Core -- "JDBC Private Network (sslMode=REQUIRED)" --> Schema
    FX -. "Reuses local core JAR" .-> Core
```

---

## 2. Use-Case Diagram

```mermaid
flowchart LR
    Student(["Authenticated Student"])
    Owner(["Project Owner Student"])
    Visitor(["Unauthenticated Visitor"])

    subgraph SkillBridgeSystem["SkillBridge Web Platform"]
        UC1(["UC-01: Register Account"])
        UC2(["UC-02: Login & Session Management"])
        UC3(["UC-03: Update Profile & Availability"])
        UC4(["UC-04: Manage Personal Skills & Proficiency"])
        UC5(["UC-05: Browse & Filter Projects"])
        UC6(["UC-06: Create, Edit & Delete Project"])
        UC7(["UC-07: Configure Weighted Skill Requirements"])
        UC8(["UC-08: View Ranked Matching Candidates"])
        UC9(["UC-09: Generate Greedy Team Recommendation"])
        UC10(["UC-10: Analyze Team & Student Skill Gaps"])
        UC11(["UC-11: Send Single / Batch Invitations"])
        UC12(["UC-12: Accept, Reject, or Cancel Invitations"])
        UC13(["UC-13: View Team Rosters & Dashboard"])
    end

    Visitor --> UC1
    Visitor --> UC2

    Student --> UC2
    Student --> UC3
    Student --> UC4
    Student --> UC5
    Student --> UC6
    Student --> UC12
    Student --> UC13

    Owner --> UC6
    Owner --> UC7
    Owner --> UC8
    Owner --> UC9
    Owner --> UC10
    Owner --> UC11
    Owner --> UC12
    Owner --> UC13
```

---

## 3. Data Flow Diagram (Level 0 & Level 1)

### 3.1 Context DFD (Level 0)

```mermaid
flowchart LR
    S(["Student / Project Owner"])
    P(["SkillBridge Platform\n(Node Proxy + Spring Boot API + Matching Engine)"])
    M[("MySQL 9 Database\n(skillbridge_staging)")]

    S -- "Registration, Credentials, Profile, Skills,\nProject Specs, Invitation Decisions" --> P
    P -- "Dashboard Metrics, Ranked Matches,\nTeam Picks, Gap Actions, Invitations" --> S
    P -- "Prepared SQL Queries & Transactions\n(over Private TLS Connection)" --> M
    M -- "Student, Skill, Project, Requirement,\nMember, Invitation Records" --> P
```

### 3.2 Level-1 DFD

```mermaid
flowchart TD
    User(["Student / Owner"])
    Proxy["1.0 Edge Proxy & Rate Limiter\n(server.mjs + TrustedProxyFilter\n+ AuthRateLimitFilter)"]
    Auth["2.0 Authentication & Profile\n(AuthService + StudentService)"]
    Proj["3.0 Project & Requirement Mgr\n(ProjectService)"]
    Match["4.0 Matching, Team & Gap Engine\n(WeightedSkillMatcher + GreedyTeamRecommender\n+ SkillGapAnalyzer)"]
    Invite["5.0 Invitation & Team Coordinator\n(InvitationService + JdbcInvitationDao)"]
    Dash["6.0 Dashboard Aggregator\n(DashboardService)"]

    D1[("D1: students & student_skills")]
    D2[("D2: skills catalog")]
    D3[("D3: projects & project_skill_requirements")]
    D4[("D4: project_members & team_invitations")]

    User -- "HTTPS /api/* + Cookies + X-XSRF-TOKEN" --> Proxy
    Proxy --> Auth
    Proxy --> Proj
    Proxy --> Match
    Proxy --> Invite
    Proxy --> Dash

    Auth <--> D1
    Auth <--> D2
    Proj <--> D3
    Proj <--> D2
    Match <-- "Reads students & skills" --> D1
    Match <-- "Reads projects & requirements" --> D3
    Match <-- "Reads current members" --> D4
    Invite <--> D4
    Invite <-- "Checks project capacity" --> D3
    Dash <-- "Reads student profile" --> D1
    Dash <-- "Reads open projects" --> D3
    Dash <-- "Reads pending invitations" --> D4

    Dash -- "DashboardResponse DTO" --> User
    Match -- "CandidateMatch / TeamRecommendation / SkillGap DTOs" --> User
    Invite -- "InvitationBox / ProjectTeam DTOs" --> User
```

---

## 4. Core UML Class Diagram

```mermaid
classDiagram
    class Identifiable {
        <<interface>>
        +getId() long
        +setId(long id) void
    }

    class Student {
        -long id
        -String fullName
        -String email
        -String passwordHash
        -String department
        -int academicYear
        -int availabilityHours
        -String preferredRole
        -List~StudentSkill~ skills
        +getProficiencyForSkill(long skillId) int
    }

    class Project {
        -long id
        -long ownerId
        -String title
        -ProjectStatus status
        -int maxTeamSize
        -List~ProjectSkillRequirement~ requirements
        -List~ProjectMember~ members
        +hasMember(long studentId) boolean
        +getOpenSlots() int
    }

    class ScoringStrategy {
        <<interface>>
        +score(int actualLevel, int requiredLevel) double
        +linearCapped()$ ScoringStrategy
        +strictThreshold()$ ScoringStrategy
    }

    class WeightedSkillMatcher {
        -ScoringStrategy scoringStrategy
        +evaluate(Student, Project) MatchResult
        +rankCandidates(Project, List~Student~, Predicate~Student~) List~MatchResult~
        +rankProjectsForStudent(Student, List~Project~) List~MatchResult~
    }

    class GreedyTeamRecommender {
        -WeightedSkillMatcher matcher
        -ScoringStrategy scoringStrategy
        +recommendTeam(Project, List~Student~) TeamRecommendation
    }

    class SkillGapAnalyzer {
        -ScoringStrategy scoringStrategy
        +analyzeStudentGap(Student, Project) SkillGapReport
        +analyzeTeamGap(Project, List~Student~) SkillGapReport
    }

    class ConnectionProvider {
        <<interface>>
        +getConnection() Connection
    }

    class DataSourceConnectionProvider {
        -DataSource dataSource
        +fromConfigWithHikari(DatabaseConfig)$ DataSourceConnectionProvider
        +getConnection() Connection
    }

    class InvitationDao {
        <<interface>>
        +create(TeamInvitation) TeamInvitation
        +acceptInvitation(long invitationId, long recipientId) void
        +rejectInvitation(long invitationId, long recipientId) void
        +cancelInvitation(long invitationId, long senderId) void
    }

    class JdbcInvitationDao {
        -ConnectionProvider connectionProvider
        +create(TeamInvitation) TeamInvitation
        +acceptInvitation(long invitationId, long recipientId) void
    }

    class InvitationService {
        -InvitationDao invitationDao
        +sendInvitation(...) TeamInvitation
        +sendBatchInvitations(...) BatchInvitationResult
        +acceptInvitation(long invitationId, long recipientId) void
    }

    Identifiable <|.. Student
    Identifiable <|.. Project
    ConnectionProvider <|.. DataSourceConnectionProvider
    InvitationDao <|.. JdbcInvitationDao
    JdbcInvitationDao --> ConnectionProvider
    InvitationService --> InvitationDao
    WeightedSkillMatcher --> ScoringStrategy
    GreedyTeamRecommender --> WeightedSkillMatcher
    GreedyTeamRecommender --> ScoringStrategy
    SkillGapAnalyzer --> ScoringStrategy
```

---

## 5. Database Entity-Relationship (ER) Diagram (`skillbridge_staging`)

```mermaid
erDiagram
    STUDENTS ||--o{ STUDENT_SKILLS : "possesses"
    SKILLS ||--o{ STUDENT_SKILLS : "categorizes"
    STUDENTS ||--o{ PROJECTS : "owns (owner_id)"
    PROJECTS ||--o{ PROJECT_SKILL_REQUIREMENTS : "requires"
    SKILLS ||--o{ PROJECT_SKILL_REQUIREMENTS : "targeted by"
    PROJECTS ||--o{ PROJECT_MEMBERS : "includes"
    STUDENTS ||--o{ PROJECT_MEMBERS : "joins"
    PROJECTS ||--o{ TEAM_INVITATIONS : "receives invites for"
    STUDENTS ||--o{ TEAM_INVITATIONS : "sends (sender_id)"
    STUDENTS ||--o{ TEAM_INVITATIONS : "receives (recipient_id)"

    STUDENTS {
        BIGINT id PK
        VARCHAR full_name
        VARCHAR email UK
        VARCHAR password_hash
        VARCHAR department
        INT academic_year
        INT availability_hours
        VARCHAR preferred_role
        TEXT bio
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }

    SKILLS {
        BIGINT id PK
        VARCHAR name UK
        VARCHAR category
        VARCHAR description
    }

    STUDENT_SKILLS {
        BIGINT student_id PK,FK
        BIGINT skill_id PK,FK
        INT proficiency_level
        DECIMAL years_experience
    }

    PROJECTS {
        BIGINT id PK
        BIGINT owner_id FK
        VARCHAR title
        TEXT description
        VARCHAR category
        ENUM status
        INT max_team_size
        INT deadline_weeks
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }

    PROJECT_SKILL_REQUIREMENTS {
        BIGINT project_id PK,FK
        BIGINT skill_id PK,FK
        INT min_proficiency
        DECIMAL weight
        BOOLEAN mandatory
    }

    PROJECT_MEMBERS {
        BIGINT project_id PK,FK
        BIGINT student_id PK,FK
        VARCHAR project_role
        TIMESTAMP joined_at
    }

    TEAM_INVITATIONS {
        BIGINT id PK
        BIGINT project_id FK
        BIGINT sender_id FK
        BIGINT recipient_id FK
        VARCHAR proposed_role
        TEXT message
        DECIMAL match_score_snapshot
        ENUM status
        BIGINT pending_project_id "V2 VIRTUAL GENERATED"
        BIGINT pending_recipient_id "V2 VIRTUAL GENERATED"
        TIMESTAMP created_at
        TIMESTAMP responded_at
    }
```

---

## 6. Main Application Workflow Flowchart

```mermaid
flowchart TD
    Start(["User Opens SkillBridge URL"]) --> CheckSession["Frontend calls GET /api/auth/me\nvia Node Proxy /api/*"]
    CheckSession --> AuthOK{"Authenticated\nSession?"}
    AuthOK -- "No (401)" --> LoginOrReg["Show /login or /register"]
    LoginOrReg --> AuthSubmit["POST /api/auth/register or /api/auth/login\n(CSRF Token + Rate Limiter + PBKDF2)"]
    AuthSubmit --> AuthOK
    AuthOK -- "Yes (200)" --> Dashboard["Load /dashboard\n(Skills, Active Projects, Pending Invites, Best Match)"]

    Dashboard --> Branch{"Student Action"}
    Branch -->|"Profile & Skills"| Profile["PUT /api/students/me\nPOST / DELETE /api/students/me/skills"]
    Branch -->|"Project Hub"| ProjectHub["GET / POST / PUT / DELETE /api/projects\nManage Weighted Requirements"]
    Branch -->|"Project Owner Matching"| Matching["Weighted Candidate Ranking\nGreedy Team Recommendation\nTeam Skill-Gap Analysis"]
    Branch -->|"Invitations & Teams"| Invites["Send Single/Batch Invitations\nAccept / Reject / Cancel\nView /teams Roster"]

    Matching --> SendInvite["POST /api/invitations or /api/invitations/batch"]
    SendInvite --> Transact["JdbcInvitationDao Transactional Lock\n(projects -> team_invitations -> project_members)"]
    Invites --> Transact
```

---

## 7. Matching & Greedy Team Recommendation Flowchart

```mermaid
flowchart TD
    MStart(["Start Matching / Team Recommendation"]) --> HasReqs{"Project has\nrequirements?"}
    HasReqs -- "No" --> EmptyMatch["Return 100.0% default open fit\n/ empty pick steps"]
    HasReqs -- "Yes" --> CandidateScore["WeightedSkillMatcher.evaluate(student, project):\nFor each requirement (r, w, m):\nactual = student.getProficiencyForSkill(skillId)\nratio = min(1.0, actual / r)\ncontribution = w * ratio\nscore% = round1((sum(w * ratio) / sum(w)) * 100)"]

    CandidateScore --> Rank["Sort Candidates:\n1. allMandatoryMet (true first)\n2. weightedScorePercent (desc)\n3. proficiency surplus points (desc)\n4. availabilityHours (desc)\n5. fullName (asc)"]

    Rank --> GreedyInit["GreedyTeamRecommender:\nInitialize teamSkillLevels[skillId] =\nmax proficiency of current ProjectMembers"]
    GreedyInit --> LoopCheck{"Open slots > 0 AND\ncandidatePool not empty AND\ncoverage < 100%?"}
    LoopCheck -- "No" --> BuildUncovered["Collect remaining requirements where\nteamSkillLevels[skillId] < minProficiency"]
    BuildUncovered --> MEnd(["Return TeamRecommendation\n(initial%, final%, pickSteps, gaps)"])

    LoopCheck -- "Yes" --> SimLoop["For each remaining candidate:\nSimulate T'[k] = max(T[k], candidate[k])\ngain = Coverage(T') - Coverage(T)\nPick candidate with max gain\n(tie-break: higher individual fit %)"]
    SimLoop --> GainPositive{"Best gain\n> 0.001?"}
    GainPositive -- "No" --> BuildUncovered
    GainPositive -- "Yes" --> CommitStep["Commit TeamPickStep\nUpdate teamSkillLevels = T'\nRemove picked candidate from pool"]
    CommitStep --> LoopCheck
```
