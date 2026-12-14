package com.skillbridge.web.dto;

import com.skillbridge.model.Project;
import com.skillbridge.model.Student;

import java.util.Objects;

/**
 * Safe candidate summary for matching and team recommendation responses.
 * Excludes email addresses, bio, and password hashes.
 */
public record CandidateSummaryDto(
        long studentId,
        String fullName,
        String department,
        int academicYear,
        int availabilityHours,
        String preferredRole,
        boolean alreadyMember
) {

    public static CandidateSummaryDto from(Student student, Project project) {
        Objects.requireNonNull(student, "student must not be null");
        boolean member = project != null && project.hasMember(student.getId());
        return new CandidateSummaryDto(
                student.getId(),
                student.getFullName(),
                student.getDepartment(),
                student.getAcademicYear(),
                student.getAvailabilityHours(),
                student.getPreferredRole(),
                member
        );
    }
}
