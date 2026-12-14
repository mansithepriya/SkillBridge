package com.skillbridge.web.dto;

import com.skillbridge.model.Student;

import java.util.Objects;

/**
 * Safe response DTO for the authenticated student's own profile.
 * Never exposes password hashes or internal persistence metadata.
 */
public record StudentProfileResponse(
        long id,
        String fullName,
        String email,
        String department,
        int academicYear,
        int availabilityHours,
        String preferredRole,
        String bio
) {

    public static StudentProfileResponse from(Student student) {
        Objects.requireNonNull(student, "student must not be null");
        return new StudentProfileResponse(
                student.getId(),
                student.getFullName(),
                student.getEmail(),
                student.getDepartment(),
                student.getAcademicYear(),
                student.getAvailabilityHours(),
                student.getPreferredRole(),
                student.getBio()
        );
    }
}
