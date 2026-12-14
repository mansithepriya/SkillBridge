package com.skillbridge.web;

import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Student;
import com.skillbridge.service.PasswordHasher;
import com.skillbridge.web.config.RateLimitProperties;
import com.skillbridge.web.security.AuthRateLimitService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "skillbridge.security.rate-limit.login-max-requests=3",
        "skillbridge.security.rate-limit.login-window-seconds=60",
        "skillbridge.security.rate-limit.register-max-requests=2",
        "skillbridge.security.rate-limit.register-window-seconds=60"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthRateLimitTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentDao studentDao;

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrf);
        return xsrf;
    }

    @Test
    void rateLimitServiceTracksSeparateBucketsResetsAfterWindowAndBoundsKeys() {
        RateLimitProperties props = new RateLimitProperties();
        props.setLoginMaxRequests(2);
        props.setLoginWindowSeconds(30);
        props.setRegisterMaxRequests(1);
        props.setRegisterWindowSeconds(60);
        props.setMaxTrackedKeys(100);

        AtomicLong nowMillis = new AtomicLong(1_700_000_000_000L);
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.of("UTC");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return Instant.ofEpochMilli(nowMillis.get());
            }
        };

        AuthRateLimitService service = new AuthRateLimitService(props, mutableClock);

        var first = service.tryConsume(AuthRateLimitService.AuthEndpoint.LOGIN, "203.0.113.1");
        assertTrue(first.allowed());
        assertEquals(1, first.remaining());

        var second = service.tryConsume(AuthRateLimitService.AuthEndpoint.LOGIN, "203.0.113.1");
        assertTrue(second.allowed());
        assertEquals(0, second.remaining());

        var blocked = service.tryConsume(AuthRateLimitService.AuthEndpoint.LOGIN, "203.0.113.1");
        assertFalse(blocked.allowed());
        assertTrue(blocked.retryAfterSeconds() >= 1 && blocked.retryAfterSeconds() <= 30);

        // Register bucket for the same IP remains independent
        var regFirst = service.tryConsume(AuthRateLimitService.AuthEndpoint.REGISTER, "203.0.113.1");
        assertTrue(regFirst.allowed());

        // Advance clock past 30s login window -> resets cleanly
        nowMillis.addAndGet(30_001L);
        var afterReset = service.tryConsume(AuthRateLimitService.AuthEndpoint.LOGIN, "203.0.113.1");
        assertTrue(afterReset.allowed());
        assertEquals(1, afterReset.remaining());

        // Stress unique IPs beyond maxTrackedKeys to ensure cleanup handles high-cardinality scans
        for (int i = 0; i < 150; i++) {
            assertTrue(service.tryConsume(AuthRateLimitService.AuthEndpoint.LOGIN, "198.51.100." + i).allowed());
        }
    }

    @Test
    void loginRateLimiterReturnsGeneric429WithoutRevealingAccountExistenceAndAllowsNormalTraffic() throws Exception {
        Student student = new Student(1L, "Aarav", "aarav@skillbridge.edu", "CS", 3, 12, "Dev", "");
        student.setPasswordHash(PasswordHasher.hash("SkillBridge@2026"));
        when(studentDao.findByEmail("aarav@skillbridge.edu")).thenReturn(Optional.of(student));
        when(studentDao.findById(1L)).thenReturn(Optional.of(student));
        when(studentDao.findByEmail("missing@skillbridge.edu")).thenReturn(Optional.empty());

        Cookie xsrf = fetchCsrfCookie();

        // 3 attempts for known email (limit=3) -> first 3 are processed normally (401), 4th returns 429
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(req -> {
                                req.setRemoteAddr("198.51.100.10");
                                return req;
                            })
                            .cookie(xsrf)
                            .header("X-XSRF-TOKEN", xsrf.getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"WrongPassword\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("X-RateLimit-Limit", "3"));
        }

        MvcResult known429 = mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.10");
                            return req;
                        })
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"SkillBridge@2026\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"))
                .andReturn();

        // 4th attempt for unknown email from another saturated IP returns the exact same generic 429 payload
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(req -> {
                                req.setRemoteAddr("198.51.100.11");
                                return req;
                            })
                            .cookie(xsrf)
                            .header("X-XSRF-TOKEN", xsrf.getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"missing@skillbridge.edu\",\"password\":\"WrongPassword\"}"))
                    .andExpect(status().isUnauthorized());
        }

        MvcResult unknown429 = mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.11");
                            return req;
                        })
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"missing@skillbridge.edu\",\"password\":\"WrongPassword\"}"))
                .andExpect(status().isTooManyRequests())
                .andReturn();

        assertEquals(known429.getResponse().getContentAsString(), unknown429.getResponse().getContentAsString());

        // Legitimate login from a clean IP continues working normally
        mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.99");
                            return req;
                        })
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav@skillbridge.edu\",\"password\":\"SkillBridge@2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("aarav@skillbridge.edu"));
    }

    @Test
    void registerRateLimiterBlocksFloodWith429WhilePermittingNormalRegistrations() throws Exception {
        when(studentDao.findByEmail(anyString())).thenReturn(Optional.empty());
        when(studentDao.create(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            s.setId(55L);
            return s;
        });

        Cookie xsrf = fetchCsrfCookie();

        String regBody = """
                {
                  "fullName": "Rate Test",
                  "email": "ratetest%d@skillbridge.edu",
                  "password": "StrongPassword!1",
                  "department": "Computer Science",
                  "academicYear": 3,
                  "availabilityHours": 12
                }
                """;

        // Limit for register in this test context is 2
        mockMvc.perform(post("/api/auth/register")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.50");
                            return req;
                        })
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regBody.formatted(1)))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-RateLimit-Remaining", "1"));

        mockMvc.perform(post("/api/auth/register")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.50");
                            return req;
                        })
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regBody.formatted(2)))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-RateLimit-Remaining", "0"));

        mockMvc.perform(post("/api/auth/register")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.50");
                            return req;
                        })
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regBody.formatted(3)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"));

        // Public health remains accessible even from the rate-limited IP
        mockMvc.perform(get("/api/health")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.50");
                            return req;
                        }))
                .andExpect(status().isOk());
    }
}
