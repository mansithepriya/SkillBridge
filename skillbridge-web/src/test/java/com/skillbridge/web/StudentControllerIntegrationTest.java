package com.skillbridge.web;

import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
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
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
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
class StudentControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentDao studentDao;

    @MockitoBean
    private SkillDao skillDao;

    private Map<Long, Student> students;
    private Map<Long, Skill> skills;
    private AtomicLong skillSeq;

    @BeforeEach
    void setUpInMemoryRepositories() {
        students = new ConcurrentHashMap<>();
        skills = new ConcurrentHashMap<>();
        skillSeq = new AtomicLong(10L);

        Skill javaSkill = new Skill(1L, "Java", "Backend", "Core Java");
        Skill pythonSkill = new Skill(2L, "Python", "AI / Data", "ML & scripting");
        skills.put(1L, javaSkill);
        skills.put(2L, pythonSkill);

        Student alice = new Student(1L, "Alice Sharma", "alice@skillbridge.edu",
                "Computer Science", 3, 14, "Backend Engineer", "Loves distributed systems");
        alice.setPasswordHash(PasswordHasher.hash("AliceSecret#1"));
        alice.setSkills(new ArrayList<>(List.of(new StudentSkill(1L, javaSkill, 4, 2.0))));

        Student bob = new Student(2L, "Bob Verma", "bob@skillbridge.edu",
                "Data Science", 4, 18, "ML Engineer", "NLP enthusiast");
        bob.setPasswordHash(PasswordHasher.hash("BobSecret#2"));
        bob.setSkills(new ArrayList<>(List.of(new StudentSkill(2L, pythonSkill, 5, 3.0))));

        students.put(1L, alice);
        students.put(2L, bob);

        when(studentDao.findByEmail(anyString())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return students.values().stream()
                    .filter(s -> s.getEmail().equalsIgnoreCase(email))
                    .findFirst();
        });

        when(studentDao.findById(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return Optional.ofNullable(students.get(id));
        });

        doAnswer(inv -> {
            Student updated = inv.getArgument(0);
            Student target = students.get(updated.getId());
            if (target != null) {
                target.setFullName(updated.getFullName());
                target.setDepartment(updated.getDepartment());
                target.setAcademicYear(updated.getAcademicYear());
                target.setAvailabilityHours(updated.getAvailabilityHours());
                target.setPreferredRole(updated.getPreferredRole());
                target.setBio(updated.getBio());
            }
            return null;
        }).when(studentDao).updateProfile(any(Student.class));

        when(skillDao.findAll()).thenAnswer(inv -> List.copyOf(skills.values()));
        when(skillDao.findByName(anyString())).thenAnswer(inv -> {
            String name = inv.getArgument(0);
            return skills.values().stream()
                    .filter(sk -> sk.getName().equalsIgnoreCase(name.trim()))
                    .findFirst();
        });
        when(skillDao.createOrGet(anyString(), anyString(), anyString())).thenAnswer(inv -> {
            String name = inv.getArgument(0).toString().trim();
            String category = inv.getArgument(1);
            String desc = inv.getArgument(2);
            return skills.values().stream()
                    .filter(sk -> sk.getName().equalsIgnoreCase(name))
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

        doAnswer(inv -> {
            long studentId = inv.getArgument(0);
            long skillId = inv.getArgument(1);
            int level = inv.getArgument(2);
            double years = inv.getArgument(3);
            Student st = students.get(studentId);
            Skill sk = skills.get(skillId);
            if (st != null && sk != null) {
                st.getSkills().removeIf(ss -> ss.getSkill().getId() == skillId);
                st.getSkills().add(new StudentSkill(studentId, sk, level, years));
            }
            return null;
        }).when(studentDao).upsertStudentSkill(anyLong(), anyLong(), anyInt(), anyDouble());

        doAnswer(inv -> {
            long studentId = inv.getArgument(0);
            long skillId = inv.getArgument(1);
            Student st = students.get(studentId);
            if (st != null) {
                st.getSkills().removeIf(ss -> ss.getSkill().getId() == skillId);
            }
            return null;
        }).when(studentDao).removeStudentSkill(anyLong(), anyLong());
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
    void retrieveAndUpdateOwnProfileIgnoresClientSuppliedIdsAndProtectedFields() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);
        String originalAliceHash = students.get(1L).getPasswordHash();

        MvcResult getResult = mockMvc.perform(get("/api/students/me")
                        .param("studentId", "2")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.fullName").value("Alice Sharma"))
                .andExpect(jsonPath("$.email").value("alice@skillbridge.edu"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        assertFalse(getResult.getResponse().getContentAsString().contains("passwordHash"));

        String updatePayload = """
                {
                  "id": 2,
                  "studentId": 2,
                  "email": "attacker@evil.edu",
                  "passwordHash": "tampered",
                  "fullName": "Alice Updated",
                  "department": "AI & Robotics",
                  "academicYear": 4,
                  "availabilityHours": 20,
                  "preferredRole": "Tech Lead",
                  "bio": "Building scalable backends"
                }
                """;

        MvcResult putResult = mockMvc.perform(put("/api/students/me")
                        .param("studentId", "2")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.fullName").value("Alice Updated"))
                .andExpect(jsonPath("$.email").value("alice@skillbridge.edu"))
                .andExpect(jsonPath("$.department").value("AI & Robotics"))
                .andExpect(jsonPath("$.academicYear").value(4))
                .andExpect(jsonPath("$.availabilityHours").value(20))
                .andExpect(jsonPath("$.preferredRole").value("Tech Lead"))
                .andExpect(jsonPath("$.bio").value("Building scalable backends"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        assertFalse(putResult.getResponse().getContentAsString().contains("passwordHash"));
        assertFalse(putResult.getResponse().getContentAsString().contains("tampered"));

        // Verify Bob's profile and Alice's immutable email/passwordHash were untouched
        assertEquals("Bob Verma", students.get(2L).getFullName());
        assertEquals("alice@skillbridge.edu", students.get(1L).getEmail());
        assertEquals(originalAliceHash, students.get(1L).getPasswordHash());
    }

    @Test
    void manageOwnSkillsAddUpdateRemoveAndIsolateFromOtherStudent() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        // Retrieve own skills (Alice only has Java, never Bob's Python)
        MvcResult listBefore = mockMvc.perform(get("/api/students/me/skills")
                        .param("studentId", "2")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].skillId").value(1))
                .andExpect(jsonPath("$[0].skillName").value("Java"))
                .andReturn();

        assertFalse(listBefore.getResponse().getContentAsString().contains("passwordHash"));

        // Add a new skill
        mockMvc.perform(post("/api/students/me/skills")
                        .param("studentId", "2")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 2,
                                  "skillName": "Spring Boot",
                                  "category": "Backend",
                                  "proficiencyLevel": 4,
                                  "yearsExperience": 1.5
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skillName").value("Spring Boot"))
                .andExpect(jsonPath("$.category").value("Backend"))
                .andExpect(jsonPath("$.proficiencyLevel").value(4))
                .andExpect(jsonPath("$.yearsExperience").value(1.5));

        // Update existing skill (Java 4 -> 5)
        mockMvc.perform(post("/api/students/me/skills")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skillName": "Java",
                                  "category": "Backend",
                                  "proficiencyLevel": 5,
                                  "yearsExperience": 3.0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skillId").value(1))
                .andExpect(jsonPath("$.proficiencyLevel").value(5))
                .andExpect(jsonPath("$.yearsExperience").value(3.0));

        // Alice attempting to delete Python (skillId=2, owned only by Bob) returns 404 and leaves Bob intact
        mockMvc.perform(delete("/api/students/me/skills/2")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        assertEquals(1, students.get(2L).getSkills().size());

        // Remove Alice's own Java skill (skillId=1)
        mockMvc.perform(delete("/api/students/me/skills/1")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Skill removed successfully."));

        // Deleting already-removed skill returns 404
        mockMvc.perform(delete("/api/students/me/skills/1")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/students/me/skills").session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].skillName").value("Spring Boot"));
    }

    @Test
    void validationErrorsReturn400UnauthenticatedReturns401AndMissingCsrfReturns403() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        // Unauthenticated requests return 401
        mockMvc.perform(get("/api/students/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/students/me/skills"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/students/me")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"X\",\"department\":\"CS\",\"academicYear\":3,\"availabilityHours\":10}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/students/me/skills")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillName\":\"Java\",\"proficiencyLevel\":3,\"yearsExperience\":1.0}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/students/me/skills/1")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());

        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        // Missing CSRF on state-changing routes returns 403
        mockMvc.perform(put("/api/students/me")
                        .session(aliceSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"X\",\"department\":\"CS\",\"academicYear\":3,\"availabilityHours\":10}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/students/me/skills")
                        .session(aliceSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillName\":\"Java\",\"proficiencyLevel\":3,\"yearsExperience\":1.0}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/students/me/skills/1")
                        .session(aliceSession))
                .andExpect(status().isForbidden());

        // Invalid profile values return 400
        mockMvc.perform(put("/api/students/me")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "   ",
                                  "department": "",
                                  "academicYear": 0,
                                  "availabilityHours": 99
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.department").exists())
                .andExpect(jsonPath("$.fieldErrors.academicYear").exists())
                .andExpect(jsonPath("$.fieldErrors.availabilityHours").exists());

        // Invalid skill proficiency & blank skillName return 400
        mockMvc.perform(post("/api/students/me/skills")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skillName": "",
                                  "proficiencyLevel": 6,
                                  "yearsExperience": -1.0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.skillName").exists())
                .andExpect(jsonPath("$.fieldErrors.proficiencyLevel").exists())
                .andExpect(jsonPath("$.fieldErrors.yearsExperience").exists());
    }
}
