package com.skillbridge.web.security;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.skillbridge.model.Student;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Spring Security {@link UserDetails} principal representing an authenticated student.
 * Holds only authentication identity and temporary verification hash (never for direct HTTP serialization).
 */
public class SkillBridgeUserPrincipal implements UserDetails, CredentialsContainer {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final List<GrantedAuthority> DEFAULT_AUTHORITIES =
            List.of(new SimpleGrantedAuthority("ROLE_STUDENT"));

    private final long studentId;
    private final String email;
    @JsonIgnore
    private String passwordHash;

    public SkillBridgeUserPrincipal(long studentId, String email, String passwordHash) {
        this.studentId = studentId;
        this.email = Objects.requireNonNull(email, "email must not be null");
        this.passwordHash = passwordHash;
    }

    public static SkillBridgeUserPrincipal fromStudent(Student student) {
        Objects.requireNonNull(student, "student must not be null");
        return new SkillBridgeUserPrincipal(student.getId(), student.getEmail(), student.getPasswordHash());
    }

    public long getStudentId() {
        return studentId;
    }

    public String getEmail() {
        return email;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return DEFAULT_AUTHORITIES;
    }

    @Override
    @JsonIgnore
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public void eraseCredentials() {
        this.passwordHash = null;
    }

    @Override
    public String toString() {
        return "SkillBridgeUserPrincipal[studentId=" + studentId + ", email=" + email + "]";
    }
}
