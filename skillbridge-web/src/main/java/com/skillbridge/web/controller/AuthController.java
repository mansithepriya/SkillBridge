package com.skillbridge.web.controller;

import com.skillbridge.model.Student;
import com.skillbridge.service.AuthService;
import com.skillbridge.service.StudentService;
import com.skillbridge.service.ValidationException;
import com.skillbridge.web.dto.ApiMessageResponse;
import com.skillbridge.web.dto.AuthenticatedStudentResponse;
import com.skillbridge.web.dto.LoginRequest;
import com.skillbridge.web.dto.RegisterRequest;
import com.skillbridge.web.exception.DuplicateEmailException;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for student registration, session-based login/logout, and current-user lookup.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final StudentService studentService;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextLogoutHandler securityContextLogoutHandler;
    private final String sessionCookieName;
    private final boolean sessionCookieSecure;
    private final String sessionCookieSameSite;

    public AuthController(
            AuthService authService,
            StudentService studentService,
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            SecurityContextLogoutHandler securityContextLogoutHandler,
            @Value("${server.servlet.session.cookie.name:SKILLBRIDGE_SESSION}") String sessionCookieName,
            @Value("${server.servlet.session.cookie.secure:false}") boolean sessionCookieSecure,
            @Value("${server.servlet.session.cookie.same-site:lax}") String sessionCookieSameSite) {
        this.authService = authService;
        this.studentService = studentService;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextLogoutHandler = securityContextLogoutHandler;
        this.sessionCookieName = sessionCookieName;
        this.sessionCookieSecure = sessionCookieSecure;
        this.sessionCookieSameSite = normalizeSameSite(sessionCookieSameSite);
    }

    @PostMapping("/register")
    public ResponseEntity<AuthenticatedStudentResponse> register(@Valid @RequestBody RegisterRequest request) {
        try {
            Student created = authService.register(
                    request.fullName(),
                    request.email(),
                    request.password(),
                    request.department(),
                    request.academicYear(),
                    request.availabilityHours(),
                    request.preferredRole(),
                    request.bio()
            );
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(AuthenticatedStudentResponse.from(created));
        } catch (ValidationException ex) {
            if (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("already exists")) {
                throw new DuplicateEmailException("An account with this email already exists.");
            }
            throw ex;
        }
    }

    @PostMapping("/login")
    public ResponseEntity<AuthenticatedStudentResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().trim(), request.password()));

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);

        sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);
        securityContextRepository.saveContext(securityContext, httpRequest, httpResponse);

        SkillBridgeUserPrincipal principal = (SkillBridgeUserPrincipal) authentication.getPrincipal();
        Student student = studentService.reloadStudent(principal.getStudentId());
        return ResponseEntity.ok(AuthenticatedStudentResponse.from(student));
    }

    @GetMapping("/me")
    public ResponseEntity<AuthenticatedStudentResponse> me(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        Student student = studentService.reloadStudent(principal.getStudentId());
        return ResponseEntity.ok(AuthenticatedStudentResponse.from(student));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiMessageResponse> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse,
            Authentication authentication) {
        securityContextLogoutHandler.logout(httpRequest, httpResponse, authentication);

        ResponseCookie clearedSessionCookie = ResponseCookie.from(sessionCookieName, "")
                .httpOnly(true)
                .secure(sessionCookieSecure)
                .sameSite(sessionCookieSameSite)
                .path("/")
                .maxAge(0)
                .build();
        httpResponse.addHeader(HttpHeaders.SET_COOKIE, clearedSessionCookie.toString());

        return ResponseEntity.ok(new ApiMessageResponse("Logged out successfully."));
    }

    private static String normalizeSameSite(String sameSite) {
        if (sameSite == null || sameSite.isBlank()) {
            return "Lax";
        }
        String trimmed = sameSite.trim();
        return Character.toUpperCase(trimmed.charAt(0)) + trimmed.substring(1).toLowerCase();
    }
}
