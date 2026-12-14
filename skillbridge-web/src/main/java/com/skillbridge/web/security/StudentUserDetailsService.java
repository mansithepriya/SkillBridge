package com.skillbridge.web.security;

import com.skillbridge.dao.StudentDao;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Objects;

/**
 * Loads student authentication principals by email via {@link StudentDao}
 * without exposing account existence through HTTP responses.
 */
public class StudentUserDetailsService implements UserDetailsService {

    private final StudentDao studentDao;

    public StudentUserDetailsService(StudentDao studentDao) {
        this.studentDao = Objects.requireNonNull(studentDao, "studentDao must not be null");
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        if (email == null || email.isBlank()) {
            throw new UsernameNotFoundException("Invalid credentials.");
        }
        return studentDao.findByEmail(email.trim())
                .map(SkillBridgeUserPrincipal::fromStudent)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials."));
    }
}
