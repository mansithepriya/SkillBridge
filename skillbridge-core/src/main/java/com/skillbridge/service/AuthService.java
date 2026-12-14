package com.skillbridge.service;

import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Student;

import java.util.Optional;

/**
 * Handles student registration, credential validation, and login authentication.
 */
public class AuthService {

    private final StudentDao studentDao;

    public AuthService(StudentDao studentDao) {
        this.studentDao = studentDao;
    }

    public Student register(String fullName, String email, String password,
                            String department, int academicYear, int availabilityHours,
                            String preferredRole, String bio) {
        if (fullName == null || fullName.isBlank()) {
            throw new ValidationException("Full name is required.");
        }
        if (email == null || !email.contains("@") || !email.contains(".")) {
            throw new ValidationException("Please enter a valid academic or personal email address.");
        }
        if (password == null || password.isBlank()) {
            throw new ValidationException("Password is required.");
        }
        if (password.length() < 6) {
            throw new ValidationException("Password must be at least 6 characters.");
        }
        if (password.length() > 128) {
            throw new ValidationException("Password must not exceed 128 characters.");
        }
        if (department == null || department.isBlank()) {
            throw new ValidationException("Department is required.");
        }

        Optional<Student> existing = studentDao.findByEmail(email.trim());
        if (existing.isPresent()) {
            throw new ValidationException("An account with this email already exists.");
        }

        Student student = new Student();
        student.setFullName(fullName.trim());
        student.setEmail(email.trim().toLowerCase());
        student.setPasswordHash(PasswordHasher.hash(password));
        student.setDepartment(department.trim());
        student.setAcademicYear(Math.max(1, Math.min(6, academicYear)));
        student.setAvailabilityHours(Math.max(1, Math.min(60, availabilityHours)));
        student.setPreferredRole(preferredRole == null || preferredRole.isBlank()
                ? "Full-Stack Developer" : preferredRole.trim());
        student.setBio(bio == null ? "" : bio.trim());

        return studentDao.create(student);
    }

    public Student login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new AuthenticationException("Email and password are required.");
        }
        Student student = studentDao.findByEmail(email.trim())
                .orElseThrow(() -> new AuthenticationException("No student account found for " + email.trim()));
        if (!PasswordHasher.verify(password, student.getPasswordHash())) {
            throw new AuthenticationException("Incorrect password. Please try again.");
        }
        return student;
    }
}
