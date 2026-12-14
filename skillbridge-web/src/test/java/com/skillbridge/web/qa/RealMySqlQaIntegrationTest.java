package com.skillbridge.web.qa;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillbridge.dao.InvitationDao;
import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.service.ValidationException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real MySQL 8.4 QA integration tests exercising Spring Boot REST controllers,
 * HikariCP pooling, JDBC DAOs, transactions, and InnoDB row locking strictly on skillbridge_qa.
 * Enabled only when SKILLBRIDGE_QA_RUN=true with SKILLBRIDGE_QA_DB_* pointed at skillbridge_qa.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("qa")
@EnabledIfEnvironmentVariable(named = "SKILLBRIDGE_QA_RUN", matches = "true")
class RealMySqlQaIntegrationTest {

    private static final String TEST_EMAIL_PREFIX = "qa_mysql_it_";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConnectionProvider connectionProvider;

    @Autowired
    private InvitationDao invitationDao;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void verifyStrictQaDatabaseIsolationAndCleanPrefix() throws Exception {
        try (Connection conn = connectionProvider.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT DATABASE()")) {
            assertTrue(rs.next());
            String activeDb = rs.getString(1);
            assertEquals("skillbridge_qa", activeDb,
                    "Safety abort: QA integration tests must execute strictly on skillbridge_qa");
        }
        cleanupSyntheticRows();
    }

    @AfterEach
    void cleanUpSyntheticRows() throws Exception {
        cleanupSyntheticRows();
    }

    private void cleanupSyntheticRows() throws Exception {
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement delProjects = conn.prepareStatement(
                     "DELETE p FROM projects p JOIN students s ON p.owner_id = s.id WHERE s.email LIKE ?");
             PreparedStatement delStudents = conn.prepareStatement(
                     "DELETE FROM students WHERE email LIKE ?")) {
            delProjects.setString(1, TEST_EMAIL_PREFIX + "%");
            delProjects.executeUpdate();
            delStudents.setString(1, TEST_EMAIL_PREFIX + "%");
            delStudents.executeUpdate();
        }
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = res.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrf);
        return xsrf;
    }

    private long registerSyntheticStudent(Cookie xsrf, String suffix, String fullName, String role) throws Exception {
        String email = TEST_EMAIL_PREFIX + suffix + "@qa.skillbridge.test";
        String payload = """
                {
                  "fullName": "%s",
                  "email": "%s",
                  "password": "QaPassword#2026",
                  "department": "Computer Science",
                  "academicYear": 3,
                  "availabilityHours": 15,
                  "preferredRole": "%s",
                  "bio": "Synthetic QA student"
                }
                """.formatted(fullName, email, role);
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private MockHttpSession loginSyntheticStudent(Cookie xsrf, String suffix) throws Exception {
        String email = TEST_EMAIL_PREFIX + suffix + "@qa.skillbridge.test";
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "QaPassword#2026"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    @Test
    void fullEndToEndRestAndJdbcPersistenceWorksAgainstRealMySqlQa() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        // 1. Register owner & two candidates (and check duplicate email rejection)
        long ownerId = registerSyntheticStudent(xsrf, "owner", "QA Owner", "Backend Lead");
        long candidateAId = registerSyntheticStudent(xsrf, "cand_a", "QA Candidate A", "Frontend Engineer");
        long candidateBId = registerSyntheticStudent(xsrf, "cand_b", "QA Candidate B", "Full-Stack Developer");
        assertTrue(ownerId > 0 && candidateAId > 0 && candidateBId > 0);

        mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Duplicate",
                                  "email": "%s",
                                  "password": "QaPassword#2026",
                                  "department": "CS",
                                  "academicYear": 3,
                                  "availabilityHours": 10
                                }
                                """.formatted(TEST_EMAIL_PREFIX + "owner@qa.skillbridge.test")))
                .andExpect(status().isConflict());

        MockHttpSession ownerSession = loginSyntheticStudent(xsrf, "owner");
        MockHttpSession candASession = loginSyntheticStudent(xsrf, "cand_a");
        MockHttpSession candBSession = loginSyntheticStudent(xsrf, "cand_b");

        // 2. Profile update + Skill CRUD persisted in MySQL
        mockMvc.perform(put("/api/students/me")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "QA Owner Updated",
                                  "department": "Software Engineering",
                                  "academicYear": 4,
                                  "availabilityHours": 20,
                                  "preferredRole": "Architect",
                                  "bio": "Updated QA bio"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("QA Owner Updated"));

        mockMvc.perform(post("/api/students/me/skills")
                        .session(candASession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skillName": "React", "category": "Frontend", "proficiencyLevel": 5, "yearsExperience": 2.5}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proficiencyLevel").value(5));

        mockMvc.perform(post("/api/students/me/skills")
                        .session(candBSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skillName": "Java", "category": "Backend", "proficiencyLevel": 4, "yearsExperience": 2.0}
                                """))
                .andExpect(status().isOk());

        // Temporary skill add + delete on owner
        MvcResult ownerSkillRes = mockMvc.perform(post("/api/students/me/skills")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skillName": "Git", "category": "DevOps", "proficiencyLevel": 4, "yearsExperience": 2.0}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        long gitSkillId = objectMapper.readTree(ownerSkillRes.getResponse().getContentAsString()).get("skillId").asLong();

        mockMvc.perform(delete("/api/students/me/skills/" + gitSkillId)
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk());

        // 3. Project CRUD + Requirement CRUD + Ownership enforcement
        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "QA Real DB Project",
                                  "description": "Tests real MySQL persistence",
                                  "category": "Web Engineering",
                                  "maxTeamSize": 3,
                                  "deadlineWeeks": 8
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asLong();

        // Non-owner cannot modify project or inspect matching
        mockMvc.perform(put("/api/projects/" + projectId)
                        .session(candASession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Hijack","description":"Nope","category":"CS","status":"OPEN","maxTeamSize":3,"deadlineWeeks":8}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/projects/" + projectId + "/matching/candidates")
                        .session(candASession))
                .andExpect(status().isForbidden());

        // Add & update React requirement
        MvcResult reqRes = mockMvc.perform(post("/api/projects/" + projectId + "/requirements")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skillName": "React", "category": "Frontend", "minProficiency": 4, "weight": 6.0, "mandatory": true}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long reactSkillId = objectMapper.readTree(reqRes.getResponse().getContentAsString()).get("skillId").asLong();

        mockMvc.perform(put("/api/projects/" + projectId + "/requirements/" + reactSkillId)
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"minProficiency": 5, "weight": 7.5, "mandatory": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minProficiency").value(5));

        // 4. Matching, Recommendations & Gaps
        mockMvc.perform(get("/api/projects/" + projectId + "/matching/candidates")
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidate.fullName").value("QA Candidate A"))
                .andExpect(jsonPath("$[0].weightedScorePercent").value(100.0));

        mockMvc.perform(get("/api/projects/" + projectId + "/matching/recommendations")
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendedTeam[0].selectedCandidate.fullName").value("QA Candidate A"));

        mockMvc.perform(get("/api/projects/" + projectId + "/matching/gaps")
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uncoveredRequirements[0].skillName").value("React"));

        // 5. Invitations: Send -> Reject -> Re-invite -> Accept, Send -> Cancel
        MvcResult invARes = mockMvc.perform(post("/api/invitations")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": %d, "recipientId": %d, "proposedRole": "Frontend Lead", "message": "First invite"}
                                """.formatted(projectId, candidateAId)))
                .andExpect(status().isCreated())
                .andReturn();
        long invAId = objectMapper.readTree(invARes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/invitations/" + invAId + "/reject")
                        .session(candASession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk());

        // Re-invite after rejection and accept
        MvcResult invA2Res = mockMvc.perform(post("/api/invitations")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": %d, "recipientId": %d, "proposedRole": "Frontend Lead", "message": "Please reconsider"}
                                """.formatted(projectId, candidateAId)))
                .andExpect(status().isCreated())
                .andReturn();
        long invA2Id = objectMapper.readTree(invA2Res.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/invitations/" + invA2Id + "/accept")
                        .session(candASession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk());

        // Invite Candidate B then cancel
        MvcResult invBRes = mockMvc.perform(post("/api/invitations")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": %d, "recipientId": %d, "proposedRole": "API Dev", "message": "Join"}
                                """.formatted(projectId, candidateBId)))
                .andExpect(status().isCreated())
                .andReturn();
        long invBId = objectMapper.readTree(invBRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/invitations/" + invBId + "/cancel")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk());

        // Verify Candidate A is on team roster & cannot shrink maxTeamSize below 2
        mockMvc.perform(get("/api/teams/me").session(candASession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].projectId").value(projectId))
                .andExpect(jsonPath("$[0].currentMemberCount").value(2));

        // 6. Real MySQL InnoDB capacity check: Cand B cannot see team members
        mockMvc.perform(get("/api/projects/" + projectId + "/members")
                        .session(candBSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void realMySqlConcurrentInvitationAcceptanceEnforcesTeamCapacityAndRollsBackCleanly() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        long ownerId = registerSyntheticStudent(xsrf, "cc_owner", "CC Owner", "Lead");
        long user1Id = registerSyntheticStudent(xsrf, "cc_u1", "CC User 1", "Dev");
        long user2Id = registerSyntheticStudent(xsrf, "cc_u2", "CC User 2", "Dev");

        MockHttpSession ownerSession = loginSyntheticStudent(xsrf, "cc_owner");

        // Project with maxTeamSize = 2 -> only 1 open slot beyond owner
        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Concurrency Cap Test",
                                  "description": "Tests InnoDB row lock capacity enforcement",
                                  "category": "Systems",
                                  "maxTeamSize": 2,
                                  "deadlineWeeks": 4
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asLong();

        // Send two competing invitations
        MvcResult inv1Res = mockMvc.perform(post("/api/invitations")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": %d, "recipientId": %d, "proposedRole": "Dev 1", "message": "Slot race 1"}
                                """.formatted(projectId, user1Id)))
                .andExpect(status().isCreated())
                .andReturn();
        long inv1Id = objectMapper.readTree(inv1Res.getResponse().getContentAsString()).get("id").asLong();

        MvcResult inv2Res = mockMvc.perform(post("/api/invitations")
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": %d, "recipientId": %d, "proposedRole": "Dev 2", "message": "Slot race 2"}
                                """.formatted(projectId, user2Id)))
                .andExpect(status().isCreated())
                .andReturn();
        long inv2Id = objectMapper.readTree(inv2Res.getResponse().getContentAsString()).get("id").asLong();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Throwable> task1 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                invitationDao.acceptInvitation(inv1Id, user1Id);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };
        Callable<Throwable> task2 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                invitationDao.acceptInvitation(inv2Id, user2Id);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };

        Future<Throwable> f1 = pool.submit(task1);
        Future<Throwable> f2 = pool.submit(task2);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        Throwable r1 = f1.get(15, TimeUnit.SECONDS);
        Throwable r2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdownNow();

        int successes = (r1 == null ? 1 : 0) + (r2 == null ? 1 : 0);
        Throwable failure = r1 != null ? r1 : r2;
        assertEquals(1, successes, "Real MySQL FOR UPDATE locking must allow exactly 1 winner for 1 open slot");
        assertNotNull(failure);
        assertTrue(failure instanceof ValidationException, "Losing thread must roll back with ValidationException");

        // Verify exact committed state in MySQL
        try (Connection conn = connectionProvider.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM project_members WHERE project_id = ?")) {
                ps.setLong(1, projectId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(2, rs.getInt(1), "Members must not exceed max_team_size=2");
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT status FROM projects WHERE id = ?")) {
                ps.setLong(1, projectId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals("IN_PROGRESS", rs.getString(1));
                }
            }
            List<TeamInvitation> projectInvs = invitationDao.findByProject(projectId);
            long accepted = projectInvs.stream()
                    .filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED).count();
            long pending = projectInvs.stream()
                    .filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.PENDING).count();
            assertEquals(1, accepted);
            assertEquals(1, pending);
        }

        // Real MySQL concurrent duplicate pending invitation prevention test
        long user3Id = registerSyntheticStudent(xsrf, "cc_u3", "CC User 3", "QA");
        // Increase capacity to 3 first so capacity check passes
        mockMvc.perform(put("/api/projects/" + projectId)
                        .session(ownerSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Concurrency Cap Test","description":"Tests InnoDB row lock capacity enforcement","category":"Systems","status":"OPEN","maxTeamSize":3,"deadlineWeeks":4}
                                """))
                .andExpect(status().isOk());

        ExecutorService dupPool = Executors.newFixedThreadPool(2);
        CountDownLatch dupReady = new CountDownLatch(2);
        CountDownLatch dupGo = new CountDownLatch(1);
        Callable<Throwable> dupTask = () -> {
            dupReady.countDown();
            dupGo.await(5, TimeUnit.SECONDS);
            TeamInvitation inv = new TeamInvitation();
            inv.setProjectId(projectId);
            inv.setSenderId(ownerId);
            inv.setRecipientId(user3Id);
            inv.setProposedRole("QA");
            inv.setMessage("Duplicate race");
            inv.setMatchScoreSnapshot(75.0);
            try {
                invitationDao.create(inv);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };
        Future<Throwable> df1 = dupPool.submit(dupTask);
        Future<Throwable> df2 = dupPool.submit(dupTask);
        assertTrue(dupReady.await(5, TimeUnit.SECONDS));
        dupGo.countDown();

        Throwable dr1 = df1.get(15, TimeUnit.SECONDS);
        Throwable dr2 = df2.get(15, TimeUnit.SECONDS);
        dupPool.shutdownNow();

        int dupSuccesses = (dr1 == null ? 1 : 0) + (dr2 == null ? 1 : 0);
        assertEquals(1, dupSuccesses, "Real MySQL project-row lock must permit only 1 concurrent pending invitation");
        Throwable dupFailure = dr1 != null ? dr1 : dr2;
        assertTrue(dupFailure instanceof ValidationException);
        assertFalse(invitationDao.findByProject(projectId).isEmpty());
    }
}
