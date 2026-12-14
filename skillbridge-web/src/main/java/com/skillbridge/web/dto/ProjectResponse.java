package com.skillbridge.web.dto;

import com.skillbridge.model.Project;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Safe response DTO for project listings and details.
 * Maps nested members and requirements to dedicated DTOs and never serializes Student entities.
 */
public record ProjectResponse(
        long id,
        long ownerId,
        String ownerName,
        String title,
        String description,
        String category,
        String status,
        int maxTeamSize,
        int deadlineWeeks,
        int openSlots,
        boolean ownedByCurrentUser,
        LocalDateTime createdAt,
        List<ProjectRequirementResponse> requirements,
        List<ProjectMemberResponse> members
) {

    public static ProjectResponse from(Project project, long currentStudentId) {
        Objects.requireNonNull(project, "project must not be null");
        List<ProjectRequirementResponse> reqs = project.getRequirements().stream()
                .map(ProjectRequirementResponse::from)
                .toList();
        List<ProjectMemberResponse> team = project.getMembers().stream()
                .map(ProjectMemberResponse::from)
                .toList();
        return new ProjectResponse(
                project.getId(),
                project.getOwnerId(),
                project.getOwnerName(),
                project.getTitle(),
                project.getDescription(),
                project.getCategory(),
                project.getStatus() != null ? project.getStatus().name() : Project.ProjectStatus.OPEN.name(),
                project.getMaxTeamSize(),
                project.getDeadlineWeeks(),
                project.getOpenSlots(),
                project.getOwnerId() == currentStudentId,
                project.getCreatedAt(),
                reqs,
                team
        );
    }
}
