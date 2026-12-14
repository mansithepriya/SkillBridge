package com.skillbridge.web.dto;

import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.Student;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Safe response DTO representing a project team member without exposing Student entity,
 * email addresses, or password hashes.
 */
public record ProjectMemberResponse(
        long studentId,
        String fullName,
        String department,
        String projectRole,
        LocalDateTime joinedAt
) {

    public static ProjectMemberResponse from(ProjectMember member) {
        Objects.requireNonNull(member, "member must not be null");
        Student student = member.getStudent();
        return new ProjectMemberResponse(
                student != null ? student.getId() : 0L,
                student != null ? student.getFullName() : "",
                student != null ? student.getDepartment() : "",
                member.getProjectRole(),
                member.getJoinedAt()
        );
    }
}
