package com.skillbridge.web;

import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Student;
import com.skillbridge.service.PasswordHasher;
import com.skillbridge.service.SkillBridgeException;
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

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentDao studentDao;

    private Map<Long, Student> store;
    private AtomicLong idSeq;

    @BeforeEach
    void setUpInMemoryStudentDao() {
        store = new ConcurrentHashMap<>();
        idSeq = new AtomicLong(100L);

        Student seeded = new Student(1L, "Aarav Mehta", "aarav@skillbridge.edu",
                "Computer Science", 3, 14, "Backend Engineer", "Java and SQL");
        seeded.setPasswordHash(PasswordHasher.hash("SkillBridge@2026"));
        store.put(seeded.getId(), seeded);

        when(studentDao.create(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            boolean duplicate = store.values().stream()
                    .anyMatch(existing -> existing.getEmail().equalsIgnoreCase(s.getEmail()));
            if (duplicate) {
                throw new com.skillbridge.service.ValidationException("An account with this email already exists.");
            }
            s.setId(idSeq.incrementAndGet());
            store.put(s.getId(), s);
            return s;
        });

        when(studentDao.findByEmail(anyString())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return store.values().stream()
                    .filter(s -> s.getEmail().equalsIgnoreCase(email))
                    .findFirst();
        });

        when(studentDao.findById(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return Optional.ofNullable(store.get(id));
        });
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrf);
        return xsrf;
    }

    @Test
    void registerSucceedsWithoutAutoLoginIgnoresClientIdAndEnforcesDuplicateEmail409() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        String payload = """
                {
                  "id": 9999,
                  "studentId": 9999,
                  "fullName": "Neha Rao",
                  "email": "NEHA@College.edu",
                  "password": "StrongPassword!1",
                  "department": "Software Engineering",
                  "academicYear": 3,
                  "availabilityHours": 16
                }
                """;

        MvcResult createdResult = mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(101))
                .andExpect(jsonPath("$.fullName").value("Neha Rao"))
                .andExpect(jsonPath("$.email").value("neha@college.edu"))
                .andExpect(jsonPath("$.department").value("Software Engineering"))
                .andExpect(jsonPath("$.academicYear").value(3))
                .andExpect(jsonPath("$.availabilityHours").value(16))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        String body = createdResult.getResponse().getContentAsString();
        assertFalse(body.contains("StrongPassword!1"));
        assertFalse(body.contains("passwordHash"));
        assertEquals(null, createdResult.getRequest().getSession(false),
                "Registration must not create an authenticated session automatically");

        // Registering the same email again must return HTTP 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"));
    }

    @Test
    void registerRejectsInvalidFieldsWith400WithoutLeakingSecrets() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        String invalidPayload = """
                {
                  "fullName": "",
                  "email": "not-an-email",
                  "password": "   ",
                  "department": "",
                  "academicYear": 9,
                  "availabilityHours": 0
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.department").exists())
                .andExpect(jsonPath("$.fieldErrors.academicYear").exists())
                .andExpect(jsonPath("$.fieldErrors.availabilityHours").exists())
                .andReturn();

        assertFalse(result.getResponse().getContentAsString().contains("passwordHash"));
    }

    @Test
    void loginPersistsSessionRotatesSessionIdMeUsesPrincipalAndLogoutInvalidatesSession() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        // Pre-existing anonymous session ID before login to verify session fixation protection
        MockHttpSession preLoginSession = new MockHttpSession();
        String initialSessionId = preLoginSession.getId();

        String loginJson = """
                {
                  "email": "aarav@skillbridge.edu",
                  "password": "SkillBridge@2026"
                }
                """;

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .session(preLoginSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.fullName").value("Aarav Mehta"))
                .andExpect(jsonPath("$.email").value("aarav@skillbridge.edu"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        String loginBody = loginResult.getResponse().getContentAsString();
        assertFalse(loginBody.contains("SkillBridge@2026"));

        MockHttpSession authenticatedSession = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertNotNull(authenticatedSession);
        assertNotEquals(initialSessionId, authenticatedSession.getId(),
                "Login must rotate pre-existing session ID against session fixation");

        // /api/auth/me persists across requests and ignores any forged studentId parameter
        MvcResult meResult = mockMvc.perform(get("/api/auth/me")
                        .param("studentId", "999")
                        .session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("aarav@skillbridge.edu"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        assertFalse(meResult.getResponse().getContentAsString().contains("passwordHash"));

        // Logout requires valid CSRF and invalidates session + clears cookie
        MvcResult logoutResult = mockMvc.perform(post("/api/auth/logout")
                        .session(authenticatedSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully."))
                .andReturn();

        assertTrue(authenticatedSession.isInvalid(), "Server-side HTTP session must be invalidated on logout");
        String setCookie = logoutResult.getResponse().getHeader("Set-Cookie");
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("SKILLBRIDGE_SESSION="));
        assertTrue(setCookie.contains("Max-Age=0"));
        assertTrue(setCookie.contains("HttpOnly"));

        // Subsequent /api/auth/me with old session or no session must fail with 401
        mockMvc.perform(get("/api/auth/me").session(authenticatedSession))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void loginReturnsIdenticalGeneric401ForUnknownEmailAndWrongPassword() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        MvcResult unknownEmail = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "nobody@skillbridge.edu", "password": "SkillBridge@2026"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid email or password."))
                .andReturn();

        MvcResult wrongPassword = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "aarav@skillbridge.edu", "password": "WrongPassword!"}
                                """))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertEquals(unknownEmail.getResponse().getContentAsString(),
                wrongPassword.getResponse().getContentAsString(),
                "Unknown email and wrong password must produce identical 401 responses");
    }

    @Test
    void csrfIsEnforcedOnAllAuthStateChangingEndpointsAndMeRequiresAuth() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"A","email":"a@b.edu","password":"Password1","department":"CS","academicYear":2,"availabilityHours":10}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"aarav@skillbridge.edu","password":"SkillBridge@2026"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        Cookie xsrf = fetchCsrfCookie();
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"aarav@skillbridge.edu","password":"SkillBridge@2026"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginRes.getRequest().getSession(false);

        mockMvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void unexpectedPersistenceErrorReturnsGeneric500WithoutSqlLeak() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        when(studentDao.create(any(Student.class)))
                .thenThrow(new SkillBridgeException("Failed to register student: Table 'skillbridge.students' failed"));

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Kiran Patel",
                                  "email": "kiran@skillbridge.edu",
                                  "password": "Password#1",
                                  "department": "CS",
                                  "academicYear": 3,
                                  "availabilityHours": 12
                                }
                                """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message").value("An unexpected internal error occurred."))
                .andReturn();

        assertFalse(result.getResponse().getContentAsString().contains("skillbridge.students"));
    }
}
