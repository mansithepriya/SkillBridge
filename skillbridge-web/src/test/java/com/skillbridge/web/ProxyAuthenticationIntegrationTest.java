package com.skillbridge.web;

import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Student;
import com.skillbridge.service.PasswordHasher;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies same-origin Cloudflare Pages reverse-proxy authentication,
 * proxy-origin secret enforcement, anti-spoofing client-IP resolution,
 * Secure/HttpOnly/SameSite=Lax host-only cookies, and CORS restrictions.
 */
@SpringBootTest(properties = {
        "server.forward-headers-strategy=native",
        "server.servlet.session.cookie.secure=true",
        "server.servlet.session.cookie.same-site=lax",
        "skillbridge.cors.allowed-origins=https://staging.skillbridge.pages.dev",
        "skillbridge.security.proxy.require-proxy-secret=true",
        "skillbridge.security.proxy.shared-secret=test-cloudflare-proxy-secret-32-chars-min",
        "skillbridge.security.rate-limit.login-max-requests=2",
        "skillbridge.security.rate-limit.login-window-seconds=60"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProxyAuthenticationIntegrationTest {

    private static final String PUBLIC_ORIGIN = "https://staging.skillbridge.pages.dev";
    private static final String PROXY_SECRET = "test-cloudflare-proxy-secret-32-chars-min";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentDao studentDao;

    @BeforeEach
    void setUpStudent() {
        Student aarav = new Student(1L, "Aarav Mehta", "aarav@skillbridge.edu",
                "Computer Science", 3, 14, "Backend Engineer", "");
        aarav.setPasswordHash(PasswordHasher.hash("SkillBridge@2026"));
        when(studentDao.findByEmail("aarav@skillbridge.edu")).thenReturn(Optional.of(aarav));
        when(studentDao.findById(1L)).thenReturn(Optional.of(aarav));
    }

    @Test
    void rejectsDirectRequestsMissingProxySecretWhilePermittingHealthCheckAndValidProxySessionFlow() throws Exception {
        // 1. Platform health check remains accessible without proxy secret
        MvcResult healthRes = mockMvc.perform(get("/api/health")
                        .with(req -> {
                            req.setSecure(true);
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().exists("Strict-Transport-Security"))
                .andReturn();

        Cookie xsrfCookie = healthRes.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrfCookie);
        assertEquals("/", xsrfCookie.getPath());
        assertFalse(xsrfCookie.isHttpOnly());
        assertTrue(xsrfCookie.getSecure(), "XSRF-TOKEN must carry Secure flag under HTTPS");
        assertEquals("Lax", xsrfCookie.getAttribute("SameSite"));
        assertNull(xsrfCookie.getDomain(), "Cookie must stay host-only for public origin");

        // 2. Direct internet request bypassing Cloudflare proxy is blocked (403) even with valid CSRF
        mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setSecure(true);
                            return req;
                        })
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .header("X-SkillBridge-Client-Ip", "203.0.113.10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"SkillBridge@2026\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        // Wrong proxy secret is also rejected with 403
        mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setSecure(true);
                            return req;
                        })
                        .header("X-SkillBridge-Proxy-Secret", "wrong-secret")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"SkillBridge@2026\"}"))
                .andExpect(status().isForbidden());

        // 3. Valid Cloudflare Pages proxy request succeeds end-to-end
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setSecure(true);
                            return req;
                        })
                        .header("Origin", PUBLIC_ORIGIN)
                        .header("X-SkillBridge-Proxy-Secret", PROXY_SECRET)
                        .header("X-SkillBridge-Client-Ip", "203.0.113.10")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"SkillBridge@2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("aarav@skillbridge.edu"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginRes.getRequest().getSession(false);
        assertNotNull(session);

        // 4. Authenticated GET /api/auth/me works via verified proxy
        mockMvc.perform(get("/api/auth/me")
                        .session(session)
                        .with(req -> {
                            req.setSecure(true);
                            return req;
                        })
                        .header("X-SkillBridge-Proxy-Secret", PROXY_SECRET)
                        .header("X-SkillBridge-Client-Ip", "203.0.113.10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        // 5. Logout clears SKILLBRIDGE_SESSION with Secure, HttpOnly, SameSite=Lax, Path=/, Max-Age=0
        MvcResult logoutRes = mockMvc.perform(post("/api/auth/logout")
                        .session(session)
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .header("Origin", PUBLIC_ORIGIN)
                        .header("X-SkillBridge-Proxy-Secret", PROXY_SECRET)
                        .header("X-SkillBridge-Client-Ip", "203.0.113.10")
                        .with(req -> {
                            req.setSecure(true);
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully."))
                .andReturn();

        String clearSessionHeader = logoutRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(h -> h.startsWith("SKILLBRIDGE_SESSION="))
                .findFirst()
                .orElse("");
        assertTrue(clearSessionHeader.contains("HttpOnly"));
        assertTrue(clearSessionHeader.contains("Secure"));
        assertTrue(clearSessionHeader.contains("SameSite=Lax"));
        assertTrue(clearSessionHeader.contains("Path=/"));
        assertTrue(clearSessionHeader.contains("Max-Age=0"));
        assertFalse(clearSessionHeader.toLowerCase().contains("domain="));

        // 6. Untrusted external origin CORS preflight is still rejected
        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "https://attacker.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void rateLimiterUsesVerifiedProxyClientIpAndIgnoresMalformedClientIpHeaders() throws Exception {
        MvcResult healthRes = mockMvc.perform(get("/api/health")
                        .with(req -> {
                            req.setSecure(true);
                            return req;
                        }))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = healthRes.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrfCookie);

        // Client A exhausts 2-attempt limit via authenticated proxy header X-SkillBridge-Client-Ip
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(req -> {
                                req.setSecure(true);
                                req.setRemoteAddr("100.64.0.10");
                                return req;
                            })
                            .header("Origin", PUBLIC_ORIGIN)
                            .header("X-SkillBridge-Proxy-Secret", PROXY_SECRET)
                            .header("X-SkillBridge-Client-Ip", "198.51.100.77")
                            .cookie(xsrfCookie)
                            .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"WrongPassword\"}"))
                    .andExpect(status().isUnauthorized());
        }

        // Spoofed comma-separated X-Forwarded-For cannot bypass the exhausted 198.51.100.77 bucket
        mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setSecure(true);
                            req.setRemoteAddr("100.64.0.10");
                            return req;
                        })
                        .header("Origin", PUBLIC_ORIGIN)
                        .header("X-SkillBridge-Proxy-Secret", PROXY_SECRET)
                        .header("X-SkillBridge-Client-Ip", "198.51.100.77")
                        .header("X-Forwarded-For", "1.2.3.4")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"SkillBridge@2026\"}"))
                .andExpect(status().isTooManyRequests());

        // Client B on distinct verified IP succeeds normally
        mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setSecure(true);
                            req.setRemoteAddr("100.64.0.10");
                            return req;
                        })
                        .header("Origin", PUBLIC_ORIGIN)
                        .header("X-SkillBridge-Proxy-Secret", PROXY_SECRET)
                        .header("X-SkillBridge-Client-Ip", "198.51.100.88")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"SkillBridge@2026\"}"))
                .andExpect(status().isOk());
    }
}
