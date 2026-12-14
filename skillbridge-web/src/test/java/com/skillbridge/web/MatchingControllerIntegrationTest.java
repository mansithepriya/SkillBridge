package com.skillbridge.web;

import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.model.TeamRecommendation;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.PasswordHasher;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MatchingControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MatchingService matchingService;

    @MockitoBean
    private StudentDao studentDao;

    @MockitoBean
    private ProjectDao projectDao;

    private Map<Long, Student> students;
    private Map<Long, Project> projects;
    private Project aliceProject;
    private List<Student> allStudentsList;

    @BeforeEach
    void setUpMatchingFixtures() {
        students = new ConcurrentHashMap<>();
        projects = new ConcurrentHashMap<>();

        Skill javaSkill = new Skill(1L, "Java", "Backend", "Java 21");
        Skill reactSkill = new Skill(2L, "React", "Frontend", "React 18");
        Skill mysqlSkill = new Skill(3L, "MySQL", "Database", "SQL");

        Student alice = new Student(1L, "Alice Sharma", "alice@skillbridge.edu",
                "Computer Science", 3, 14, "Backend Lead", "Private bio Alice");
        alice.setPasswordHash(PasswordHasher.hash("AliceSecret#1"));
        alice.setSkills(List.of(new StudentSkill(1L, javaSkill, 5, 3.0)));

        Student bob = new Student(2L, "Bob Verma", "bob@skillbridge.edu",
                "Software Engineering", 4, 16, "Frontend Engineer", "Private bio Bob");
        bob.setPasswordHash(PasswordHasher.hash("BobSecret#2"));
        bob.setSkills(List.of(
                new StudentSkill(2L, reactSkill, 4, 2.0),
                new StudentSkill(2L, mysqlSkill, 4, 2.0)
        ));

        Student meera = new Student(3L, "Meera Nair", "meera@skillbridge.edu",
                "Computer Science", 3, 12, "Full-Stack", "Private bio Meera");
        meera.setPasswordHash(PasswordHasher.hash("MeeraSecret#3"));
        meera.setSkills(List.of(
                new StudentSkill(3L, javaSkill, 4, 2.0),
                new StudentSkill(3L, reactSkill, 4, 2.0),
                new StudentSkill(3L, mysqlSkill, 4, 2.0)
        ));

        Student existingMember = new Student(4L, "Kiran Rao", "kiran@skillbridge.edu",
                "Data Science", 2, 10, "Contributor", "Private bio Kiran");
        existingMember.setPasswordHash(PasswordHasher.hash("KiranSecret#4"));
        existingMember.setSkills(List.of(new StudentSkill(4L, javaSkill, 2, 1.0)));

        students.put(1L, alice);
        students.put(2L, bob);
        students.put(3L, meera);
        students.put(4L, existingMember);
        allStudentsList = List.of(alice, bob, meera, existingMember);

        aliceProject = new Project(10L, 1L, "SkillBridge Platform", "Team formation platform",
                "Web", Project.ProjectStatus.OPEN, 4, 8);
        aliceProject.setOwnerName(alice.getFullName());
        aliceProject.setMembers(List.of(
                new ProjectMember(10L, alice, "Project Lead", LocalDateTime.now()),
                new ProjectMember(10L, existingMember, "Contributor", LocalDateTime.now())
        ));
        aliceProject.setRequirements(List.of(
                new ProjectSkillRequirement(10L, javaSkill, 4, 4.0, true),
                new ProjectSkillRequirement(10L, reactSkill, 4, 4.0, true),
                new ProjectSkillRequirement(10L, mysqlSkill, 4, 2.0, false)
        ));

        Project bobProject = new Project(20L, 2L, "Bob Private Project", "ML research",
                "AI", Project.ProjectStatus.OPEN, 3, 6);
        bobProject.setOwnerName(bob.getFullName());
        bobProject.setMembers(List.of(new ProjectMember(20L, bob, "Project Lead", LocalDateTime.now())));
        bobProject.setRequirements(List.of(new ProjectSkillRequirement(20L, reactSkill, 4, 5.0, true)));

        projects.put(10L, aliceProject);
        projects.put(20L, bobProject);

        when(studentDao.findByEmail(anyString())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return students.values().stream()
                    .filter(s -> s.getEmail().equalsIgnoreCase(email))
                    .findFirst();
        });
        when(studentDao.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(students.get((Long) inv.getArgument(0))));
        when(studentDao.findAllWithSkills()).thenAnswer(inv -> allStudentsList);

        when(projectDao.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(projects.get((Long) inv.getArgument(0))));
        when(projectDao.findAllWithDetails()).thenAnswer(inv -> projects.values().stream().toList());
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrf);
        return xsrf;
    }

    private MockHttpSession loginAs(String email, String password, Cookie xsrf) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    @Test
    void ownerCanRetrieveCandidateRankingsMatchingCoreAlgorithmWithoutLeakingPrivateFields() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        MvcResult result = mockMvc.perform(get("/api/projects/10/matching/candidates")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                // Meera meets all mandatory & scores 100.0%, ranked #1
                .andExpect(jsonPath("$[0].candidate.studentId").value(3))
                .andExpect(jsonPath("$[0].candidate.fullName").value("Meera Nair"))
                .andExpect(jsonPath("$[0].candidate.alreadyMember").value(false))
                .andExpect(jsonPath("$[0].weightedScorePercent").value(100.0))
                .andExpect(jsonPath("$[0].mandatoryMet").value(2))
                .andExpect(jsonPath("$[0].mandatoryTotal").value(2))
                .andExpect(jsonPath("$[0].allMandatoryMet").value(true))
                .andExpect(jsonPath("$[0].details.length()").value(3))
                // Bob misses Java (mandatory), weighted = (0 + 4 + 2)/10 = 60.0%
                .andExpect(jsonPath("$[1].candidate.studentId").value(2))
                .andExpect(jsonPath("$[1].weightedScorePercent").value(60.0))
                .andExpect(jsonPath("$[1].allMandatoryMet").value(false))
                // Existing member Kiran has Java Lv 2/4 = 0.5*4 / 10 = 20.0%
                .andExpect(jsonPath("$[2].candidate.studentId").value(4))
                .andExpect(jsonPath("$[2].candidate.alreadyMember").value(true))
                .andExpect(jsonPath("$[2].weightedScorePercent").value(20.0))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertFalse(body.contains("passwordHash"));
        assertFalse(body.contains("meera@skillbridge.edu"));
        assertFalse(body.contains("bob@skillbridge.edu"));
        assertFalse(body.contains("Private bio"));

        // includeMembers=false delegates to rankCandidatesForProject excluding Kiran (alreadyMember)
        mockMvc.perform(get("/api/projects/10/matching/candidates")
                        .param("includeMembers", "false")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void ownerCanRetrieveGreedyTeamRecommendationsAndSkillCoverageGaps() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        TeamRecommendation expectedRec = matchingService.recommendOptimalTeam(aliceProject, allStudentsList);

        MvcResult recResult = mockMvc.perform(get("/api/projects/10/matching/recommendations")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(10))
                .andExpect(jsonPath("$.projectTitle").value("SkillBridge Platform"))
                .andExpect(jsonPath("$.openSlots").value(expectedRec.project().getOpenSlots()))
                .andExpect(jsonPath("$.initialTeamCoveragePercent").value(expectedRec.initialTeamCoveragePercent()))
                .andExpect(jsonPath("$.finalTeamCoveragePercent").value(expectedRec.finalTeamCoveragePercent()))
                .andExpect(jsonPath("$.recommendedTeam.length()").value(expectedRec.steps().size()))
                .andExpect(jsonPath("$.recommendedTeam[0].stepNumber").value(1))
                .andExpect(jsonPath("$.recommendedTeam[0].selectedCandidate.studentId").value(3))
                .andExpect(jsonPath("$.recommendedTeam[0].selectedCandidate.fullName").value("Meera Nair"))
                .andExpect(jsonPath("$.remainingUncoveredSkills.length()").value(0))
                .andReturn();

        String recBody = recResult.getResponse().getContentAsString();
        assertFalse(recBody.contains("passwordHash"));
        assertFalse(recBody.contains("meera@skillbridge.edu"));

        // Team gaps before adding Meera: Alice + Kiran cover Java (weight 4/10 = 40%), missing React & MySQL
        MvcResult gapResult = mockMvc.perform(get("/api/projects/10/matching/gaps")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(10))
                .andExpect(jsonPath("$.currentCoveragePercent").value(40.0))
                .andExpect(jsonPath("$.totalRequirements").value(3))
                .andExpect(jsonPath("$.fullyMetCount").value(1))
                .andExpect(jsonPath("$.uncoveredRequirements.length()").value(2))
                .andExpect(jsonPath("$.uncoveredRequirements[0].skillName").value("React"))
                .andExpect(jsonPath("$.uncoveredRequirements[0].priorityLabel").value("CRITICAL"))
                .andExpect(jsonPath("$.uncoveredRequirements[0].potentialScoreGainPercent").value(40.0))
                .andExpect(jsonPath("$.uncoveredRequirements[1].skillName").value("MySQL"))
                .andExpect(jsonPath("$.uncoveredRequirements[1].potentialScoreGainPercent").value(20.0))
                .andReturn();

        assertFalse(gapResult.getResponse().getContentAsString().contains("passwordHash"));
    }

    @Test
    void nonOwnerAccessIsRejectedWith403AndClientIdentityParamsAreIgnored() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        // Alice (id=1) tries to view matching for Bob's project (id=20), even passing forged owner params
        mockMvc.perform(get("/api/projects/20/matching/candidates")
                        .param("ownerId", "2")
                        .param("studentId", "2")
                        .param("actingStudentId", "2")
                        .session(aliceSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        mockMvc.perform(get("/api/projects/20/matching/recommendations")
                        .param("ownerId", "2")
                        .session(aliceSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/projects/20/matching/gaps")
                        .param("ownerId", "2")
                        .session(aliceSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Verify candidate pool was never loaded for unauthorized requests
        verify(studentDao, never()).findAllWithSkills();
    }

    @Test
    void unauthenticatedInvalidAndMissingProjectRequestsReturnExpectedErrors() throws Exception {
        mockMvc.perform(get("/api/projects/10/matching/candidates")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/projects/10/matching/recommendations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/projects/10/matching/gaps")).andExpect(status().isUnauthorized());

        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        // Invalid IDs -> 400
        mockMvc.perform(get("/api/projects/0/matching/candidates").session(aliceSession))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/projects/not-a-number/matching/recommendations").session(aliceSession))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/projects/-5/matching/gaps").session(aliceSession))
                .andExpect(status().isBadRequest());

        // Nonexistent project -> 404
        mockMvc.perform(get("/api/projects/999/matching/candidates").session(aliceSession))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        mockMvc.perform(get("/api/projects/999/matching/recommendations").session(aliceSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/projects/999/matching/gaps").session(aliceSession))
                .andExpect(status().isNotFound());
    }
}
