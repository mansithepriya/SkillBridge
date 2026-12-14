package com.skillbridge.web.controller;

import com.skillbridge.model.Project;
import com.skillbridge.service.AuthorizationException;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.ResourceNotFoundException;
import com.skillbridge.service.ValidationException;
import com.skillbridge.web.dto.ProjectTeamResponse;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Authenticated REST endpoints for viewing project team rosters and a student's own teams.
 */
@RestController
@RequestMapping("/api")
public class TeamController {

    private final ProjectService projectService;

    public TeamController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping("/projects/{projectId}/members")
    public ResponseEntity<ProjectTeamResponse> getProjectMembers(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId) {
        long actingStudentId = requireStudentId(principal);
        if (projectId <= 0) {
            throw new ValidationException("projectId must be a positive identifier.");
        }
        Project project = projectService.getProject(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found (id=" + projectId + ")."));
        if (!project.hasMember(actingStudentId)) {
            throw new AuthorizationException("Only project members can view the team roster.");
        }
        return ResponseEntity.ok(ProjectTeamResponse.from(project));
    }

    @GetMapping("/teams/me")
    public ResponseEntity<List<ProjectTeamResponse>> getMyTeams(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal) {
        long actingStudentId = requireStudentId(principal);
        List<ProjectTeamResponse> myTeams = projectService.listAllProjects().stream()
                .filter(p -> p.hasMember(actingStudentId))
                .map(ProjectTeamResponse::from)
                .toList();
        return ResponseEntity.ok(myTeams);
    }

    private static long requireStudentId(SkillBridgeUserPrincipal principal) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        return principal.getStudentId();
    }
}
