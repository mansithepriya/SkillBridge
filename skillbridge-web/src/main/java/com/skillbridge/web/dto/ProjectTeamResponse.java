package com.skillbridge.web.dto;

import com.skillbridge.model.Project;

import java.util.List;
import java.util.Objects;

/**
 * Safe response DTO representing a project team roster and capacity summary.
 */
public record ProjectTeamResponse(
        long projectId,
        String projectTitle,
        long ownerId,
        String status,
        int maxTeamSize,
        int currentMemberCount,
        int openSlots,
        List<ProjectMemberResponse> members
) {

    public static ProjectTeamResponse from(Project project) {
        Objects.requireNonNull(project, "project must not be null");
        List<ProjectMemberResponse> members = project.getMembers().stream()
                .map(ProjectMemberResponse::from)
                .toList();
        return new ProjectTeamResponse(
                project.getId(),
                project.getTitle(),
                project.getOwnerId(),
                project.getStatus() != null ? project.getStatus().name() : Project.ProjectStatus.OPEN.name(),
                project.getMaxTeamSize(),
                members.size(),
                project.getOpenSlots(),
                members
        );
    }
}
