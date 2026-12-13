package com.skillbridge.service;

import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import org.junit.jupiter.api.Test;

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
