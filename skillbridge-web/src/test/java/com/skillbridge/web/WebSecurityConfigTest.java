package com.skillbridge.web;

import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Student;
import com.skillbridge.service.PasswordHasher;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.server.Cookie.SameSite;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WebSecurityConfigTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private ServerProperties serverProperties;

    @MockitoBean
    private StudentDao studentDao;

    @Test
    void isolatedSecurityContextRequiresNoDataSourceAndConfiguresSecureSessionCookies() {
        assertTrue(context.getBeansOfType(DataSource.class).isEmpty(),
                "Isolated security tests must run without a DataSource or live MySQL");

        var cookie = serverProperties.getServlet().getSession().getCookie();
        assertEquals("SKILLBRIDGE_SESSION", cookie.getName());
        assertEquals(Boolean.TRUE, cookie.getHttpOnly());
        assertEquals(SameSite.LAX, cookie.getSameSite());
        assertEquals(Boolean.FALSE, cookie.getSecure());
    }

    @Test
    void healthIsPublicWhileProtectedApiReturnsJson401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void csrfRejectsMissingTokenAndAcceptsValidSpaCookieHeaderToken() throws Exception {
        SkillBridgeUserPrincipal principal = new SkillBridgeUserPrincipal(1L, "aarav@skillbridge.edu", null);

        // Missing CSRF token on state-changing request must fail with JSON 403 even when authenticated
        mockMvc.perform(post("/api/projects").with(user(principal)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        // Fetch XSRF-TOKEN cookie from GET /api/health and send it in X-XSRF-TOKEN header like React
        MvcResult healthResult = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = healthResult.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrfCookie, "GET request should issue XSRF-TOKEN cookie for SPA clients");
        assertFalse(xsrfCookie.isHttpOnly(), "React client needs to read XSRF-TOKEN cookie");

        // Invalid CSRF header must fail with JSON 403
        mockMvc.perform(post("/api/projects")
                        .with(user(principal))
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", "invalid-csrf-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        // Valid XSRF-TOKEN cookie + X-XSRF-TOKEN header passes CSRF and hits JSON 401 when unauthenticated
        mockMvc.perform(post("/api/projects")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void authenticationManagerValidatesPbkdf2HashesAndHandlesFailuresSafely() {
        Student aarav = new Student(11L, "Aarav", "aarav@skillbridge.edu", "CS", 3, 12, "Lead", "");
        aarav.setPasswordHash(PasswordHasher.hash("SkillBridge@2026"));

        Student brokenHashUser = new Student(12L, "Broken", "broken@skillbridge.edu", "CS", 3, 12, "Dev", "");
        brokenHashUser.setPasswordHash("corrupted-non-pbkdf2-value");

        when(studentDao.findByEmail("aarav@skillbridge.edu")).thenReturn(Optional.of(aarav));
        when(studentDao.findByEmail("broken@skillbridge.edu")).thenReturn(Optional.of(brokenHashUser));
        when(studentDao.findByEmail("unknown@skillbridge.edu")).thenReturn(Optional.empty());

        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken("aarav@skillbridge.edu", "SkillBridge@2026"));
        assertTrue(auth.isAuthenticated());
        SkillBridgeUserPrincipal principal = assertInstanceOf(SkillBridgeUserPrincipal.class, auth.getPrincipal());
        assertEquals(11L, principal.getStudentId());
        assertEquals("aarav@skillbridge.edu", principal.getEmail());
        assertNull(principal.getPassword(), "ProviderManager should erase credentials after authentication");

        BadCredentialsException badPassword = assertThrows(BadCredentialsException.class, () ->
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken("aarav@skillbridge.edu", "WrongPassword")));

        BadCredentialsException unknownEmail = assertThrows(BadCredentialsException.class, () ->
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken("unknown@skillbridge.edu", "SkillBridge@2026")));

        assertEquals(badPassword.getMessage(), unknownEmail.getMessage(),
                "Authentication failures must not distinguish unknown email from wrong password");

        assertThrows(BadCredentialsException.class, () ->
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken("broken@skillbridge.edu", "Anything")));
    }

    @Test
    void corsAllowsConfiguredDevOriginWithCredentialsAndRejectsUntrustedOrigins() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Content-Type, X-XSRF-TOKEN"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));

        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "https://untrusted.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
