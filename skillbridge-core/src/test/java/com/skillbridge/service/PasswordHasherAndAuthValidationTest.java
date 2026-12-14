package com.skillbridge.service;

import com.skillbridge.dao.JdbcStudentDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherAndAuthValidationTest {

    @Test
    void passwordHasherGeneratesSaltedHashAndVerifiesCorrectly() {
        String h1 = PasswordHasher.hash("MySecret#2026");
        String h2 = PasswordHasher.hash("MySecret#2026");

        assertFalse(h1.equals(h2), "Unique random salts should produce distinct hashes");
        assertTrue(PasswordHasher.verify("MySecret#2026", h1));
        assertFalse(PasswordHasher.verify("WrongPassword", h1));
    }

    @Test
    void authServiceRegistersAndAuthenticatesUsingDaoContract() {
        InMemoryStudentDao dao = new InMemoryStudentDao();
        AuthService auth = new AuthService(dao);

        Student created = auth.register("Neha Rao", "neha@college.edu", "SecurePass1",
                "Computer Science", 3, 14, "Backend Engineer", "Java developer");
        assertEquals(1L, created.getId());

        assertThrows(ValidationException.class, () ->
                auth.register("Duplicate", "neha@college.edu", "SecurePass1", "CS", 3, 10, "Dev", ""));

        Student loggedIn = auth.login("neha@college.edu", "SecurePass1");
        assertEquals("Neha Rao", loggedIn.getFullName());

        assertThrows(AuthenticationException.class, () ->
                auth.login("neha@college.edu", "Incorrect"));
    }

    @Test
    void passwordHasherVerifyReturnsFalseForNullBlankAndMalformedHashes() {
        String validHash = PasswordHasher.hash("ValidPass#2026");

        assertTrue(PasswordHasher.verify("ValidPass#2026", validHash));
        assertFalse(PasswordHasher.verify("WrongPass#2026", validHash));
        assertFalse(PasswordHasher.verify(null, validHash));
        assertFalse(PasswordHasher.verify("   ", validHash));
        assertFalse(PasswordHasher.verify("ValidPass#2026", null));
        assertFalse(PasswordHasher.verify("ValidPass#2026", "   "));
        assertFalse(PasswordHasher.verify("ValidPass#2026", "65536:onlyTwoSegments"));
        assertFalse(PasswordHasher.verify("ValidPass#2026", "65536:c2FsdA==:"));
        assertFalse(PasswordHasher.verify("ValidPass#2026", "notANumber:c2FsdA==:aGFzaA=="));
        assertFalse(PasswordHasher.verify("ValidPass#2026", "0:c2FsdA==:aGFzaA=="));
        assertFalse(PasswordHasher.verify("ValidPass#2026", "-100:c2FsdA==:aGFzaA=="));
        assertFalse(PasswordHasher.verify("ValidPass#2026", "65536:!!!not-base64!!!:aGFzaA=="));
        assertFalse(PasswordHasher.verify("ValidPass#2026", "65536:c2FsdA==:!!!not-base64!!!"));
    }

    @Test
    void authServiceEnforcesPasswordBoundsAndBlankChecksWithValidationException() {
        InMemoryStudentDao dao = new InMemoryStudentDao();
        AuthService auth = new AuthService(dao);

        assertThrows(ValidationException.class, () ->
                auth.register("Asha", "asha@college.edu", "      ", "CS", 3, 12, "Dev", ""));
        assertThrows(ValidationException.class, () ->
                auth.register("Asha", "asha@college.edu", "12345", "CS", 3, 12, "Dev", ""));
        assertThrows(ValidationException.class, () ->
                auth.register("Asha", "asha@college.edu", "a".repeat(129), "CS", 3, 12, "Dev", ""));

        Student valid = auth.register("Asha", "ASHA@College.edu", "a".repeat(128), "CS", 3, 12, "Dev", "");
        assertEquals("asha@college.edu", valid.getEmail());
        assertTrue(PasswordHasher.verify("a".repeat(128), valid.getPasswordHash()));

        assertThrows(ValidationException.class, () ->
                auth.register("Asha 2", "asha@college.edu", "AnotherPass1", "CS", 3, 12, "Dev", ""));
    }

    @Test
    void jdbcStudentDaoMapsDuplicateEmailConstraintToValidationExceptionAndPreservesOtherSqlErrors() {
        Student student = new Student();
        student.setFullName("Kiran");
        student.setEmail("kiran@college.edu");
        student.setPasswordHash(PasswordHasher.hash("Secret123"));
        student.setDepartment("CS");
        student.setAcademicYear(3);
        student.setAvailabilityHours(10);
        student.setPreferredRole("Backend");
        student.setBio("");

        JdbcStudentDao duplicateEmailDao = new JdbcStudentDao(failingProvider(
                new SQLIntegrityConstraintViolationException(
                        "Duplicate entry 'kiran@college.edu' for key 'students.email'", "23000", 1062)));
        assertThrows(ValidationException.class, () -> duplicateEmailDao.create(student));

        JdbcStudentDao notNullDao = new JdbcStudentDao(failingProvider(
                new SQLIntegrityConstraintViolationException(
                        "Column 'full_name' cannot be null", "23000", 1048)));
        assertThrows(SkillBridgeException.class, () -> notNullDao.create(student));

        JdbcStudentDao otherDupKeyDao = new JdbcStudentDao(failingProvider(
                new SQLIntegrityConstraintViolationException(
                        "Duplicate entry '99' for key 'PRIMARY'", "23000", 1062)));
        assertThrows(SkillBridgeException.class, () -> otherDupKeyDao.create(student));

        JdbcStudentDao connectionErrorDao = new JdbcStudentDao(failingProvider(
                new SQLException("Communications link failure", "08S01", 0)));
        assertThrows(SkillBridgeException.class, () -> connectionErrorDao.create(student));
    }

    private static ConnectionProvider failingProvider(SQLException failure) {
        return () -> (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "prepareStatement" -> (PreparedStatement) Proxy.newProxyInstance(
                            PreparedStatement.class.getClassLoader(),
                            new Class<?>[]{PreparedStatement.class},
                            (psProxy, psMethod, psArgs) -> switch (psMethod.getName()) {
                                case "executeUpdate" -> throw failure;
                                case "close" -> null;
                                default -> null;
                            }
                    );
                    case "close" -> null;
                    default -> null;
                }
        );
    }

    private static class InMemoryStudentDao implements StudentDao {
        private final Map<Long, Student> store = new HashMap<>();
        private long seq = 1L;

        @Override
        public Student create(Student student) {
            student.setId(seq++);
            store.put(student.getId(), student);
            return student;
        }

        @Override
        public void updateProfile(Student student) {
            store.put(student.getId(), student);
        }

        @Override
        public Optional<Student> findById(long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<Student> findByEmail(String email) {
            return store.values().stream()
                    .filter(s -> s.getEmail().equalsIgnoreCase(email))
                    .findFirst();
        }

        @Override
        public List<Student> findAllWithSkills() {
            return List.copyOf(store.values());
        }

        @Override
        public List<StudentSkill> findSkillsForStudent(long studentId) {
            return List.of();
        }

        @Override
        public void upsertStudentSkill(long studentId, long skillId, int proficiencyLevel, double yearsExperience) {
        }

        @Override
        public void removeStudentSkill(long studentId, long skillId) {
        }
    }
}
