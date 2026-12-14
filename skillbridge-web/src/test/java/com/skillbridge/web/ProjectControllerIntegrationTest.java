package com.skillbridge.web;

import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.service.PasswordHasher;
import com.skillbridge.service.ResourceNotFoundException;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProjectControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentDao studentDao;

    @MockitoBean
    private SkillDao skillDao;

    @MockitoBean
    private ProjectDao projectDao;

    private Map<Long, Student> students;
    private Map<Long, Skill> skills;
    private Map<Long, Project> projects;
    private AtomicLong projectSeq;
    private AtomicLong skillSeq;

    @BeforeEach
    void setUpRepositories() {
        students = new ConcurrentHashMap<>();
        skills = new ConcurrentHashMap<>();
        projects = new ConcurrentHashMap<>();
        projectSeq = new AtomicLong(100L);
        skillSeq = new AtomicLong(20L);

        Skill javaSkill = new Skill(1L, "Java", "Backend", "Java 21");
        Skill sqlSkill = new Skill(2L, "MySQL", "Database", "Relational DB");
        skills.put(1L, javaSkill);
        skills.put(2L, sqlSkill);

        Student alice = new Student(1L, "Alice Sharma", "alice@skillbridge.edu",
                "Computer Science", 3, 15, "Backend Engineer", "Java dev");
        alice.setPasswordHash(PasswordHasher.hash("AliceSecret#1"));

        Student bob = new Student(2L, "Bob Verma", "bob@skillbridge.edu",
                "Data Science", 4, 18, "ML Engineer", "AI dev");
        bob.setPasswordHash(PasswordHasher.hash("BobSecret#2"));

        students.put(1L, alice);
        students.put(2L, bob);

        Project aliceProject = new Project(10L, 1L, "SkillBridge Core", "Collaborative team platform",
                "EdTech", Project.ProjectStatus.OPEN, 4, 8);
        aliceProject.setOwnerName(alice.getFullName());
        aliceProject.setCreatedAt(LocalDateTime.now().minusDays(2));
        aliceProject.setMembers(new ArrayList<>(List.of(
                new ProjectMember(10L, alice, "Project Lead", LocalDateTime.now().minusDays(2)))));
        aliceProject.setRequirements(new ArrayList<>(List.of(
                new ProjectSkillRequirement(10L, javaSkill, 4, 5.0, true))));

        Project bobProject = new Project(20L, 2L, "AI Study Planner", "Smart scheduling app",
                "AI / ML", Project.ProjectStatus.IN_PROGRESS, 3, 6);
        bobProject.setOwnerName(bob.getFullName());
        bobProject.setCreatedAt(LocalDateTime.now().minusDays(1));
        bobProject.setMembers(new ArrayList<>(List.of(
                new ProjectMember(20L, bob, "Project Lead", LocalDateTime.now().minusDays(1)))));
        bobProject.setRequirements(new ArrayList<>(List.of(
                new ProjectSkillRequirement(20L, sqlSkill, 3, 3.0, false))));

        projects.put(10L, aliceProject);
        projects.put(20L, bobProject);

        when(studentDao.findByEmail(anyString())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return students.values().stream()
                    .filter(s -> s.getEmail().equalsIgnoreCase(email))
                    .findFirst();
        });
        when(studentDao.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(students.get((Long) inv.getArgument(0))));

        when(skillDao.findAll()).thenAnswer(inv -> List.copyOf(skills.values()));
        when(skillDao.findByName(anyString())).thenAnswer(inv -> {
            String name = inv.getArgument(0).toString().trim();
            return skills.values().stream().filter(s -> s.getName().equalsIgnoreCase(name)).findFirst();
        });
        when(skillDao.createOrGet(anyString(), anyString(), anyString())).thenAnswer(inv -> {
            String name = inv.getArgument(0).toString().trim();
            String category = inv.getArgument(1);
            String desc = inv.getArgument(2);
            return skills.values().stream()
                    .filter(s -> s.getName().equalsIgnoreCase(name))
                    .findFirst()
                    .orElseGet(() -> {
                        long id = skillSeq.incrementAndGet();
                        Skill created = new Skill(id, name,
                                category == null || category.isBlank() ? "General" : category.trim(),
                                desc == null ? "" : desc.trim());
                        skills.put(id, created);
                        return created;
                    });
        });

        when(projectDao.findAllWithDetails()).thenAnswer(inv -> projects.values().stream().toList());
        when(projectDao.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(projects.get((Long) inv.getArgument(0))));

        when(projectDao.create(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            long id = projectSeq.incrementAndGet();
            p.setId(id);
            Student owner = students.get(p.getOwnerId());
            if (owner != null) {
                p.setOwnerName(owner.getFullName());
                p.setMembers(new ArrayList<>(List.of(new ProjectMember(id, owner, "Project Lead", LocalDateTime.now()))));
            }
            p.setCreatedAt(LocalDateTime.now());
            projects.put(id, p);
            return p;
        });

        doAnswer(inv -> {
            Project updated = inv.getArgument(0);
            Project existing = projects.get(updated.getId());
            if (existing == null) {
                throw new ResourceNotFoundException("Project not found.");
            }
            existing.setTitle(updated.getTitle());
            existing.setDescription(updated.getDescription());
            existing.setCategory(updated.getCategory());
            existing.setStatus(updated.getStatus());
            existing.setMaxTeamSize(updated.getMaxTeamSize());
            existing.setDeadlineWeeks(updated.getDeadlineWeeks());
            return null;
        }).when(projectDao).update(any(Project.class));

        doAnswer(inv -> {
            long id = inv.getArgument(0);
            if (projects.remove(id) == null) {
                throw new ResourceNotFoundException("Project not found.");
            }
            return null;
        }).when(projectDao).deleteById(anyLong());

        doAnswer(inv -> {
            ProjectSkillRequirement req = inv.getArgument(0);
            Project p = projects.get(req.getProjectId());
            if (p != null) {
                p.getRequirements().removeIf(r -> r.getSkill().getId() == req.getSkill().getId());
                p.getRequirements().add(req);
            }
            return null;
        }).when(projectDao).upsertRequirement(any(ProjectSkillRequirement.class));

        doAnswer(inv -> {
            long projId = inv.getArgument(0);
            long skillId = inv.getArgument(1);
            Project p = projects.get(projId);
            if (p == null) {
                throw new ResourceNotFoundException("Project not found.");
            }
            boolean removed = p.getRequirements().removeIf(r -> r.getSkill().getId() == skillId);
            if (!removed) {
                throw new ResourceNotFoundException("Requirement not found.");
            }
            return null;
        }).when(projectDao).removeRequirement(anyLong(), anyLong());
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
    void listAndGetProjectsReturnSafeDtosWithoutPasswordHashesOrEmails() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        MvcResult listResult = mockMvc.perform(get("/api/projects").session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();

        String listBody = listResult.getResponse().getContentAsString();
        assertFalse(listBody.contains("passwordHash"));
        assertFalse(listBody.contains("alice@skillbridge.edu"));
        assertFalse(listBody.contains("bob@skillbridge.edu"));

        mockMvc.perform(get("/api/projects")
                        .param("mine", "true")
                        .param("status", "OPEN")
                        .param("search", "Java")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].ownedByCurrentUser").value(true));

        mockMvc.perform(get("/api/projects/20").session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(20))
                .andExpect(jsonPath("$.title").value("AI Study Planner"))
                .andExpect(jsonPath("$.ownedByCurrentUser").value(false))
                .andExpect(jsonPath("$.members[0].fullName").value("Bob Verma"))
                .andExpect(jsonPath("$.members[0].email").doesNotExist())
                .andExpect(jsonPath("$.members[0].passwordHash").doesNotExist());

        mockMvc.perform(get("/api/projects/999").session(aliceSession))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void createUpdateAndDeleteProjectEnforceOwnershipAndRejectProtectedFields() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        // Protected field ownerId in JSON payload must be rejected with 400
        mockMvc.perform(post("/api/projects")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "ownerId": 2,
                                  "title": "Hijacked Project",
                                  "description": "Should fail",
                                  "category": "CS",
                                  "maxTeamSize": 4,
                                  "deadlineWeeks": 6
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Create own project (forged ?ownerId=2 query param ignored; principal ID 1 is used)
        MvcResult createResult = mockMvc.perform(post("/api/projects")
                        .param("ownerId", "2")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Campus Mentor Hub",
                                  "description": "Matches peer mentors across departments.",
                                  "category": "Web Engineering",
                                  "maxTeamSize": 5,
                                  "deadlineWeeks": 10
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(101))
                .andExpect(jsonPath("$.ownerId").value(1))
                .andExpect(jsonPath("$.ownedByCurrentUser").value(true))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        assertFalse(createResult.getResponse().getContentAsString().contains("passwordHash"));

        // Update own project
        mockMvc.perform(put("/api/projects/101")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Campus Mentor Hub v2",
                                  "description": "Updated project scope",
                                  "category": "Full-Stack",
                                  "status": "IN_PROGRESS",
                                  "maxTeamSize": 6,
                                  "deadlineWeeks": 12
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Campus Mentor Hub v2"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.maxTeamSize").value(6));

        // Non-owner Alice cannot update or delete Bob's project (id=20)
        mockMvc.perform(put("/api/projects/20")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Hijacked Bob",
                                  "description": "Nope",
                                  "category": "AI",
                                  "status": "CLOSED",
                                  "maxTeamSize": 3,
                                  "deadlineWeeks": 6
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        assertEquals("AI Study Planner", projects.get(20L).getTitle());

        mockMvc.perform(delete("/api/projects/20")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        assertNotNull(projects.get(20L));

        // Owner Alice deletes her newly created project
        mockMvc.perform(delete("/api/projects/101")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Project deleted successfully."));

        mockMvc.perform(get("/api/projects/101").session(aliceSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void projectRequirementsCrudEnforcesOwnershipValidationAndNotFound() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        // Retrieve requirements on any project
        mockMvc.perform(get("/api/projects/10/requirements").session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].skillName").value("Java"));

        // Owner Alice adds a new requirement
        mockMvc.perform(post("/api/projects/10/requirements")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skillName": "Spring Boot",
                                  "category": "Backend",
                                  "minProficiency": 4,
                                  "weight": 4.5,
                                  "mandatory": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.skillName").value("Spring Boot"))
                .andExpect(jsonPath("$.minProficiency").value(4))
                .andExpect(jsonPath("$.weight").value(4.5))
                .andExpect(jsonPath("$.mandatory").value(true));

        // Owner Alice updates existing Java requirement (skillId=1)
        mockMvc.perform(put("/api/projects/10/requirements/1")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "minProficiency": 5,
                                  "weight": 8.0,
                                  "mandatory": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skillId").value(1))
                .andExpect(jsonPath("$.minProficiency").value(5))
                .andExpect(jsonPath("$.weight").value(8.0))
                .andExpect(jsonPath("$.mandatory").value(false));

        // Updating a requirement not on the project returns 404
        mockMvc.perform(put("/api/projects/10/requirements/999")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"minProficiency": 3, "weight": 2.0, "mandatory": true}
                                """))
                .andExpect(status().isNotFound());

        // Non-owner Alice cannot add, update, or remove requirements on Bob's project (id=20)
        mockMvc.perform(post("/api/projects/20/requirements")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skillName": "Java", "minProficiency": 3, "weight": 2.0, "mandatory": true}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/projects/20/requirements/2")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"minProficiency": 5, "weight": 9.0, "mandatory": true}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/projects/20/requirements/2")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isForbidden());

        // Owner Alice removes requirement skillId=1, and repeating returns 404
        mockMvc.perform(delete("/api/projects/10/requirements/1")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Project requirement removed successfully."));

        mockMvc.perform(delete("/api/projects/10/requirements/1")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNotFound());
    }

    @Test
    void enforcesAuthCsrfInvalidIdsAndFieldValidation() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        // Unauthenticated requests return 401
        mockMvc.perform(get("/api/projects")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/projects/10")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/projects/10/requirements")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/projects")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"T\",\"description\":\"D\",\"maxTeamSize\":4,\"deadlineWeeks\":4}"))
                .andExpect(status().isUnauthorized());

        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        // Missing CSRF returns 403
        mockMvc.perform(post("/api/projects")
                        .session(aliceSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"T\",\"description\":\"D\",\"maxTeamSize\":4,\"deadlineWeeks\":4}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/projects/10").session(aliceSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/projects/10/requirements")
                        .session(aliceSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillName\":\"Java\",\"minProficiency\":3,\"weight\":2.0,\"mandatory\":true}"))
                .andExpect(status().isForbidden());

        // Invalid numeric IDs / non-numeric IDs return 400
        mockMvc.perform(get("/api/projects/0").session(aliceSession))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/projects/abc").session(aliceSession))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/projects/10/requirements/-5")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isBadRequest());

        // Invalid project create fields return 400
        mockMvc.perform(post("/api/projects")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"","description":" ","maxTeamSize":1,"deadlineWeeks":99}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.description").exists())
                .andExpect(jsonPath("$.fieldErrors.maxTeamSize").exists())
                .andExpect(jsonPath("$.fieldErrors.deadlineWeeks").exists());

        // Invalid requirement values return 400
        mockMvc.perform(post("/api/projects/10/requirements")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skillName":"","minProficiency":6,"weight":0.0,"mandatory":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.skillName").exists())
                .andExpect(jsonPath("$.fieldErrors.minProficiency").exists())
                .andExpect(jsonPath("$.fieldErrors.weight").exists());
    }
}
