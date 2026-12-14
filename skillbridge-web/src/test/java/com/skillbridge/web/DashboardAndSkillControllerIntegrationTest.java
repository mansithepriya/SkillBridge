package com.skillbridge.web;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.model.TeamInvitation;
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
import static org.mockito.Mockito.clearInvocations;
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
class DashboardAndSkillControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentDao studentDao;

    @MockitoBean
    private SkillDao skillDao;

    @MockitoBean
    private ProjectDao projectDao;

    @MockitoBean
    private InvitationDao invitationDao;

    private Map<Long, Student> students;
    private List<Skill> catalogSkills;
    private List<Project> allProjects;
    private Map<Long, List<TeamInvitation>> incomingByRecipient;

    @BeforeEach
    void setUpFixtures() {
        students = new ConcurrentHashMap<>();
        incomingByRecipient = new ConcurrentHashMap<>();

        Skill javaSkill = new Skill(1L, "Java", "Backend", "Java 21");
        Skill reactSkill = new Skill(2L, "React", "Frontend", "React SPA");
        Skill springSkill = new Skill(3L, "Spring Boot", "Backend", "REST APIs");
        catalogSkills = List.of(reactSkill, springSkill, javaSkill);

        Student alice = new Student(1L, "Alice Sharma", "alice@skillbridge.edu",
                "Computer Science", 3, 15, "Backend Engineer", "Secret bio Alice");
        alice.setPasswordHash(PasswordHasher.hash("AliceSecret#1"));
        alice.setSkills(List.of(
                new StudentSkill(1L, javaSkill, 5, 3.0),
                new StudentSkill(1L, springSkill, 4, 2.0)
        ));

        Student bob = new Student(2L, "Bob Verma", "bob@skillbridge.edu",
                "Software Engineering", 4, 18, "Frontend Engineer", "Secret bio Bob");
        bob.setPasswordHash(PasswordHasher.hash("BobSecret#2"));
        bob.setSkills(List.of(new StudentSkill(2L, reactSkill, 5, 2.5)));

        students.put(1L, alice);
        students.put(2L, bob);

        // Project 10: Alice is a member (counts in activeProjectCount)
        Project aliceJoined = new Project(10L, 1L, "Alice Active Project", "Internal project",
                "Backend", Project.ProjectStatus.OPEN, 4, 8);
        aliceJoined.setOwnerName(alice.getFullName());
        aliceJoined.setMembers(List.of(new ProjectMember(10L, alice, "Project Lead", LocalDateTime.now())));
        aliceJoined.setRequirements(List.of(new ProjectSkillRequirement(10L, reactSkill, 4, 5.0, true)));

        // Project 11: Open project by Bob requiring Java + Spring Boot (100% match for Alice, 0% for Bob active)
        Project bobOpenBackend = new Project(11L, 2L, "Backend API Hub", "Java backend",
                "Backend", Project.ProjectStatus.OPEN, 4, 8);
        bobOpenBackend.setOwnerName(bob.getFullName());
        bobOpenBackend.setMembers(List.of(new ProjectMember(11L, bob, "Project Lead", LocalDateTime.now())));
        bobOpenBackend.setRequirements(List.of(
                new ProjectSkillRequirement(11L, javaSkill, 4, 5.0, true),
                new ProjectSkillRequirement(11L, springSkill, 4, 5.0, false)
        ));

        // Project 12: Open project by Bob requiring React (0% match for Alice)
        Project bobOpenFrontend = new Project(12L, 2L, "React Portal", "Web UI",
                "Frontend", Project.ProjectStatus.OPEN, 3, 6);
        bobOpenFrontend.setOwnerName(bob.getFullName());
        bobOpenFrontend.setMembers(List.of(new ProjectMember(12L, bob, "Project Lead", LocalDateTime.now())));
        bobOpenFrontend.setRequirements(List.of(new ProjectSkillRequirement(12L, reactSkill, 4, 5.0, true)));

        allProjects = List.of(aliceJoined, bobOpenBackend, bobOpenFrontend);

        TeamInvitation alicePending = new TeamInvitation();
        alicePending.setId(501L);
        alicePending.setProjectId(11L);
        alicePending.setProjectTitle("Backend API Hub");
        alicePending.setSenderId(2L);
        alicePending.setSenderName("Bob Verma");
        alicePending.setRecipientId(1L);
        alicePending.setRecipientName("Alice Sharma");
        alicePending.setProposedRole("Backend Lead");
        alicePending.setMessage("Join us!");
        alicePending.setMatchScoreSnapshot(100.0);
        alicePending.setStatus(TeamInvitation.InvitationStatus.PENDING);
        alicePending.setCreatedAt(LocalDateTime.now());

        TeamInvitation aliceAccepted = new TeamInvitation();
        aliceAccepted.setId(502L);
        aliceAccepted.setProjectId(10L);
        aliceAccepted.setRecipientId(1L);
        aliceAccepted.setStatus(TeamInvitation.InvitationStatus.ACCEPTED);

        incomingByRecipient.put(1L, List.of(alicePending, aliceAccepted));
        incomingByRecipient.put(2L, List.of());

        when(studentDao.findByEmail(anyString())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return students.values().stream()
                    .filter(s -> s.getEmail().equalsIgnoreCase(email))
                    .findFirst();
        });
        when(studentDao.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(students.get((Long) inv.getArgument(0))));
        when(skillDao.findAll()).thenAnswer(inv -> catalogSkills);
        when(projectDao.findAllWithDetails()).thenAnswer(inv -> allProjects);
        when(invitationDao.findByRecipient(anyLong())).thenAnswer(inv ->
                incomingByRecipient.getOrDefault((Long) inv.getArgument(0), List.of()));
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
    void dashboardReturnsAuthenticatedStudentSummaryIsolatesUsersAndIgnoresClientId() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);
        MockHttpSession bobSession = loginAs("bob@skillbridge.edu", "BobSecret#2", xsrf);

        // Alice (ignoring ?studentId=2) gets her own 2 skills, 1 active project, 1 pending invite, 100.0% best match
        MvcResult aliceRes = mockMvc.perform(get("/api/dashboard")
                        .param("studentId", "2")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student.id").value(1))
                .andExpect(jsonPath("$.student.fullName").value("Alice Sharma"))
                .andExpect(jsonPath("$.student.email").doesNotExist())
                .andExpect(jsonPath("$.student.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.skillCount").value(2))
                .andExpect(jsonPath("$.activeProjectCount").value(1))
                .andExpect(jsonPath("$.pendingInvitationCount").value(1))
                .andExpect(jsonPath("$.bestProjectFitPercent").value(100.0))
                .andExpect(jsonPath("$.recommendedOpenProjects.length()").value(2))
                .andExpect(jsonPath("$.recommendedOpenProjects[0].projectId").value(11))
                .andExpect(jsonPath("$.recommendedOpenProjects[0].title").value("Backend API Hub"))
                .andExpect(jsonPath("$.recommendedOpenProjects[0].weightedScorePercent").value(100.0))
                .andExpect(jsonPath("$.pendingIncomingInvitations.length()").value(1))
                .andExpect(jsonPath("$.pendingIncomingInvitations[0].id").value(501))
                .andReturn();

        String aliceBody = aliceRes.getResponse().getContentAsString();
        assertFalse(aliceBody.contains("passwordHash"));
        assertFalse(aliceBody.contains("alice@skillbridge.edu"));
        assertFalse(aliceBody.contains("bob@skillbridge.edu"));
        assertFalse(aliceBody.contains("Secret bio"));

        // Bob gets his own isolated dashboard (1 skill, 2 active projects, 0 pending invites, 100% match to Alice's React project)
        mockMvc.perform(get("/api/dashboard")
                        .param("studentId", "1")
                        .session(bobSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student.id").value(2))
                .andExpect(jsonPath("$.skillCount").value(1))
                .andExpect(jsonPath("$.activeProjectCount").value(2))
                .andExpect(jsonPath("$.pendingInvitationCount").value(0))
                .andExpect(jsonPath("$.bestProjectFitPercent").value(100.0))
                .andExpect(jsonPath("$.recommendedOpenProjects.length()").value(1))
                .andExpect(jsonPath("$.recommendedOpenProjects[0].projectId").value(10));
    }

    @Test
    void skillsCatalogListsSortedSkillsFiltersCleanlyAndHandlesEmptyCatalogWithoutLoadingStudents() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);
        clearInvocations(studentDao);

        // Full catalog sorted deterministically by category then name: Backend (Java, Spring Boot), Frontend (React)
        mockMvc.perform(get("/api/skills").session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].name").value("Java"))
                .andExpect(jsonPath("$[0].category").value("Backend"))
                .andExpect(jsonPath("$[1].name").value("Spring Boot"))
                .andExpect(jsonPath("$[2].name").value("React"));

        // Filter by category
        mockMvc.perform(get("/api/skills")
                        .param("category", "backend")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Java"))
                .andExpect(jsonPath("$[1].name").value("Spring Boot"));

        // Filter by search
        mockMvc.perform(get("/api/skills")
                        .param("search", "SPA")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("React"));

        // Empty catalog
        catalogSkills = List.of();
        mockMvc.perform(get("/api/skills").session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Verify /api/skills never loads student records
        verify(studentDao, never()).findAllWithSkills();
        verify(studentDao, never()).findById(anyLong());
    }

    @Test
    void unauthenticatedAndInvalidQueryParametersAreRejectedProperly() throws Exception {
        mockMvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/skills")).andExpect(status().isUnauthorized());

        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        mockMvc.perform(get("/api/skills")
                        .param("search", "x".repeat(101))
                        .session(aliceSession))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/skills")
                        .param("category", "c".repeat(61))
                        .session(aliceSession))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
