package com.skillbridge.web.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.service.PasswordHasher;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillBridgePasswordEncoderAndPrincipalTest {

    private final SkillBridgePasswordEncoder encoder = new SkillBridgePasswordEncoder();

    @Test
    void passwordEncoderReusesPbkdf2FormatAndHandlesInvalidHashes() {
        String encoded = encoder.encode("SecretPass#2026");

        assertTrue(encoded.startsWith("65536:"));
        assertTrue(encoder.matches("SecretPass#2026", encoded));
        assertTrue(PasswordHasher.verify("SecretPass#2026", encoded));

        assertFalse(encoder.matches("WrongPass", encoded));
        assertFalse(encoder.matches(null, encoded));
        assertFalse(encoder.matches("SecretPass#2026", null));
        assertFalse(encoder.matches("SecretPass#2026", "not-a-valid-hash"));
        assertFalse(encoder.matches("SecretPass#2026", "-1:c2FsdA==:aGFzaA=="));
        assertFalse(encoder.matches("SecretPass#2026", "65536:!!!bad!!!:aGFzaA=="));
        assertFalse(encoder.upgradeEncoding(encoded));
    }

    @Test
    void principalDoesNotExposePasswordHashInToStringOrJsonAndErasesCredentials() throws Exception {
        Student student = new Student(42L, "Aarav", "aarav@skillbridge.edu", "CS", 3, 15, "Backend", "");
        student.setPasswordHash("65536:c2FsdA==:aGFzaA==");

        SkillBridgeUserPrincipal principal = SkillBridgeUserPrincipal.fromStudent(student);
        assertEquals(42L, principal.getStudentId());
        assertEquals("aarav@skillbridge.edu", principal.getEmail());
        assertEquals("aarav@skillbridge.edu", principal.getUsername());
        assertTrue(principal.getAuthorities().stream().anyMatch(a -> "ROLE_STUDENT".equals(a.getAuthority())));

        assertFalse(principal.toString().contains("65536:c2FsdA==:aGFzaA=="));

        String json = new ObjectMapper().writeValueAsString(principal);
        assertFalse(json.contains("password"));
        assertFalse(json.contains("c2FsdA=="));

        principal.eraseCredentials();
        assertNull(principal.getPassword());
    }

    @Test
    void userDetailsServiceLoadsByEmailAndHidesMissingEmailInExceptionMessage() {
        Student student = new Student(7L, "Meera", "meera@skillbridge.edu", "SE", 4, 12, "QA", "");
        student.setPasswordHash(PasswordHasher.hash("MeeraPass1"));

        StudentDao stubDao = new StudentDao() {
            @Override public Student create(Student s) { return s; }
            @Override public void updateProfile(Student s) {}
            @Override public Optional<Student> findById(long id) { return Optional.empty(); }
            @Override public Optional<Student> findByEmail(String email) {
                return "meera@skillbridge.edu".equalsIgnoreCase(email) ? Optional.of(student) : Optional.empty();
            }
            @Override public List<Student> findAllWithSkills() { return List.of(); }
            @Override public List<StudentSkill> findSkillsForStudent(long studentId) { return List.of(); }
            @Override public void upsertStudentSkill(long s, long k, int l, double y) {}
            @Override public void removeStudentSkill(long s, long k) {}
        };

        StudentUserDetailsService uds = new StudentUserDetailsService(stubDao);
        SkillBridgeUserPrincipal loaded = (SkillBridgeUserPrincipal) uds.loadUserByUsername("  meera@skillbridge.edu ");
        assertEquals(7L, loaded.getStudentId());
        assertEquals("meera@skillbridge.edu", loaded.getEmail());

        UsernameNotFoundException missing = assertThrows(UsernameNotFoundException.class,
                () -> uds.loadUserByUsername("missing-user@skillbridge.edu"));
        assertFalse(missing.getMessage().contains("missing-user@skillbridge.edu"));

        assertThrows(UsernameNotFoundException.class, () -> uds.loadUserByUsername("   "));
    }
}
