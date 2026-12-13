# SkillBridge — Academic Project Report Material

## 1. Problem Statement & Objectives
University students frequently form capstone and course project teams informally, resulting in unbalanced skill distributions (e.g., multiple students with overlapping backend skills and nobody covering UI/UX or database design). **SkillBridge** solves this by modeling student proficiencies and weighted project requirements in a relational MySQL database and applying deterministic matching, explanation generation, greedy set-cover team optimization, and prioritized skill gap analysis.

## 2. Layered Software Architecture
SkillBridge strictly separates responsibilities across six packages:

1. **Model (`com.skillbridge.model`)**: Domain entities (`Student`, `Skill`, `StudentSkill`, `Project`, `ProjectSkillRequirement`, `ProjectMember`, `TeamInvitation`) and immutable Java `record` DTOs (`SkillMatchDetail`, `MatchResult`, `TeamPickStep`, `TeamRecommendation`, `SkillGapItem`, `SkillGapReport`).
2. **Database (`com.skillbridge.database`)**: `DatabaseConfig`, `DatabaseConnectionManager`, and `SchemaInitializer` for externalized credential loading, JDBC connection management, and schema/seed execution.
3. **DAO (`com.skillbridge.dao`)**: Interfaces (`StudentDao`, `SkillDao`, `ProjectDao`, `InvitationDao`) paired with parameterized `Jdbc*Dao` implementations using `PreparedStatement` and atomic transactions for project creation and invitation acceptance.
4. **Algorithm (`com.skillbridge.algorithm`)**: Pure, database-independent computation engines:
   - `ScoringStrategy` (`@FunctionalInterface`)
   - `WeightedSkillMatcher`
   - `GreedyTeamRecommender`
   - `SkillGapAnalyzer`
5. **Service (`com.skillbridge.service`)**: `AuthService`, `StudentService`, `ProjectService`, `MatchingService`, `InvitationService`, `PasswordHasher` (salted PBKDF2-HMAC-SHA256), `AppEventBus`, and `AppContext`.
6. **Controller (`com.skillbridge.controller`)**: JavaFX controllers (`AuthController`, `MainShellController`, `DashboardController`, `ProfileController`, `ProjectsController`, `MatchingController`, `InvitationsController`, `SkillGapController`).

## 3. Programming Paradigms Demonstrated
- **Object-Oriented Programming (OOP)**: Interface contracts (`Identifiable`, DAO interfaces, `ScoringStrategy`), encapsulation with validation, custom exception hierarchy (`SkillBridgeException`, `ValidationException`, `AuthenticationException`), and dependency injection via `AppContext`.
- **Functional Programming**: `@FunctionalInterface ScoringStrategy` with lambda strategies (`linearCapped()`, `strictThreshold()`), `Predicate<Student>` eligibility filters, multi-key `Comparator` pipelines, and Java 21 `Stream` transformations (`filter`, `map`, `sorted`, `Collectors.toMap`).
- **Event-Driven Programming**: JavaFX `ActionEvent` handlers, `ObservableList` table bindings, property change listeners on search/filter controls, and the `AppEventBus` publish/subscribe mechanism (`SESSION_CHANGED`, `PROFILE_UPDATED`, `PROJECTS_UPDATED`, `INVITATIONS_UPDATED`).

## 4. Core Algorithms

### 4.1 Weighted Skill Matching (`WeightedSkillMatcher`)
For a student $S$ and project $P$ with requirements $\{(k_i, r_i, w_i, m_i)\}$ (skill $k_i$, minimum proficiency $r_i \in [1,5]$, weight $w_i > 0$, mandatory flag $m_i$):
- Per-skill satisfaction ratio: $s_i = \min(1.0, \text{actualLevel}(S, k_i) / r_i)$ (or $0$ if absent).
- Weighted match percentage:
  $$\text{Score}(S, P) = 100 \times \frac{\sum_i w_i \cdot s_i}{\sum_i w_i}$$
- Candidate ranking sorts primarily by **all mandatory requirements met**, then **weighted score**, **proficiency surplus**, and **weekly availability hours**, producing per-skill `SkillMatchDetail` explanations.

### 4.2 Greedy Team Formation (`GreedyTeamRecommender`)
Modeled after weighted maximum coverage:
1. Initialize the team proficiency vector $T[k_i]$ using the maximum proficiency among current `ProjectMember`s.
2. While open team slots remain and coverage $< 100\%$:
   - For each non-member candidate $c$, compute simulated team vector $T'[k_i] = \max(T[k_i], \text{actualLevel}(c, k_i))$ and marginal coverage gain $\Delta = \text{Coverage}(T') - \text{Coverage}(T)$.
   - Select the candidate maximizing $\Delta$ (tie-breaking on individual match score).
   - Commit the pick as a `TeamPickStep` recording marginal gain, cumulative coverage, and newly covered skills.

### 4.3 Skill Gap Analysis (`SkillGapAnalyzer`)
Supports both **Student Readiness Gap** and **Project Team Coverage Gap** modes, computing each shortfall's potential score impact:
$$\text{PotentialGain}_i = 100 \times \frac{w_i (1 - s_i)}{\sum_j w_j}$$
Gaps are prioritized (`CRITICAL` for mandatory skills, `HIGH`/`MEDIUM`/`LOW` by impact) with actionable upskilling or recruitment recommendations.

## 5. Relational Database Schema (`database/schema.sql`)
Seven normalized tables in MySQL 8.x (`utf8mb4`):
- `students`, `skills`, `student_skills` (composite PK `(student_id, skill_id)`)
- `projects`, `project_skill_requirements` (composite PK `(project_id, skill_id)`)
- `project_members` (composite PK `(project_id, student_id)`)
- `team_invitations` (workflow state `PENDING` / `ACCEPTED` / `REJECTED` / `CANCELLED` with match snapshot)
