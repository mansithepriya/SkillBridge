package com.skillbridge.web.controller;

import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.service.AuthorizationException;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.ResourceNotFoundException;
import com.skillbridge.service.SkillBridgeException;
import com.skillbridge.service.ValidationException;
import com.skillbridge.web.dto.AddProjectRequirementRequest;
import com.skillbridge.web.dto.ApiMessageResponse;
import com.skillbridge.web.dto.CreateProjectRequest;
import com.skillbridge.web.dto.ProjectRequirementResponse;
import com.skillbridge.web.dto.ProjectResponse;
import com.skillbridge.web.dto.UpdateProjectRequest;
import com.skillbridge.web.dto.UpdateProjectRequirementRequest;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Authenticated REST endpoints for project discovery, lifecycle management,
 * and weighted skill requirement administration.
 */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    public ResponseEntity<List<ProjectResponse>> listProjects(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Project.ProjectStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean mine) {
        long currentStudentId = requireStudentId(principal);
        String kw = search == null ? "" : search.trim().toLowerCase();

        List<ProjectResponse> projects = projectService.listAllProjects().stream()
                .filter(p -> status == null || p.getStatus() == status)
                .filter(p -> !mine || p.hasMember(currentStudentId))
                .filter(p -> kw.isEmpty() || matchesSearch(p, kw))
                .map(p -> ProjectResponse.from(p, currentStudentId))
                .toList();
        return ResponseEntity.ok(projects);
    }

    @GetMapping("/{projectId}")
    public ResponseEntity<ProjectResponse> getProject(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId) {
        long currentStudentId = requireStudentId(principal);
        validatePositiveId(projectId, "projectId");
        Project project = findProjectOrThrow(projectId);
        return ResponseEntity.ok(ProjectResponse.from(project, currentStudentId));
    }

    @PostMapping
    public ResponseEntity<ProjectResponse> createProject(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @Valid @RequestBody CreateProjectRequest request) {
        long ownerId = requireStudentId(principal);
        Project created = projectService.createProject(
                ownerId,
                request.title(),
                request.description(),
                request.category(),
                request.maxTeamSize(),
                request.deadlineWeeks()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ProjectResponse.from(created, ownerId));
    }

    @PutMapping("/{projectId}")
    public ResponseEntity<ProjectResponse> updateProject(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId,
            @Valid @RequestBody UpdateProjectRequest request) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId, "projectId");
        Project existing = findProjectOrThrow(projectId);
        projectService.updateProject(
                existing,
                actingStudentId,
                request.title(),
                request.description(),
                request.category(),
                request.status(),
                request.maxTeamSize(),
                request.deadlineWeeks()
        );
        Project updated = projectService.getProject(projectId).orElse(existing);
        return ResponseEntity.ok(ProjectResponse.from(updated, actingStudentId));
    }

    @DeleteMapping("/{projectId}")
    public ResponseEntity<ApiMessageResponse> deleteProject(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId, "projectId");
        projectService.deleteProject(projectId, actingStudentId);
        return ResponseEntity.ok(new ApiMessageResponse("Project deleted successfully."));
    }

    @GetMapping("/{projectId}/requirements")
    public ResponseEntity<List<ProjectRequirementResponse>> listRequirements(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId) {
        requireStudentId(principal);
        validatePositiveId(projectId, "projectId");
        Project project = findProjectOrThrow(projectId);
        List<ProjectRequirementResponse> requirements = project.getRequirements().stream()
                .map(ProjectRequirementResponse::from)
                .toList();
        return ResponseEntity.ok(requirements);
    }

    @PostMapping("/{projectId}/requirements")
    public ResponseEntity<ProjectRequirementResponse> addRequirement(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId,
            @Valid @RequestBody AddProjectRequirementRequest request) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId, "projectId");
        Project existing = findProjectOrThrow(projectId);
        String category = request.category() == null || request.category().isBlank()
                ? "General" : request.category();

        Project updated = projectService.addOrUpdateRequirement(
                existing,
                actingStudentId,
                request.skillName(),
                category,
                request.minProficiency(),
                request.weight(),
                request.mandatory()
        );
        String targetName = request.skillName().trim();
        ProjectSkillRequirement saved = updated.getRequirements().stream()
                .filter(r -> r.getSkill() != null && r.getSkill().getName() != null
                        && r.getSkill().getName().equalsIgnoreCase(targetName))
                .findFirst()
                .orElseThrow(() -> new SkillBridgeException("Saved project requirement could not be reloaded."));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ProjectRequirementResponse.from(saved));
    }

    @PutMapping("/{projectId}/requirements/{skillId}")
    public ResponseEntity<ProjectRequirementResponse> updateRequirement(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId,
            @PathVariable long skillId,
            @Valid @RequestBody UpdateProjectRequirementRequest request) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId, "projectId");
        validatePositiveId(skillId, "skillId");

        Project existing = findProjectOrThrow(projectId);
        if (existing.getOwnerId() != actingStudentId) {
            throw new AuthorizationException("Only the project owner can modify skill requirements.");
        }
        ProjectSkillRequirement target = existing.getRequirements().stream()
                .filter(r -> r.getSkill() != null && r.getSkill().getId() == skillId)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project skill requirement not found (projectId=" + projectId + ", skillId=" + skillId + ")."));

        Project updated = projectService.addOrUpdateRequirement(
                existing,
                actingStudentId,
                target.getSkill().getName(),
                target.getSkill().getCategory(),
                request.minProficiency(),
                request.weight(),
                request.mandatory()
        );
        ProjectSkillRequirement saved = updated.getRequirements().stream()
                .filter(r -> r.getSkill() != null && r.getSkill().getId() == skillId)
                .findFirst()
                .orElseThrow(() -> new SkillBridgeException("Updated project requirement could not be reloaded."));
        return ResponseEntity.ok(ProjectRequirementResponse.from(saved));
    }

    @DeleteMapping("/{projectId}/requirements/{skillId}")
    public ResponseEntity<ApiMessageResponse> removeRequirement(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId,
            @PathVariable long skillId) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId, "projectId");
        validatePositiveId(skillId, "skillId");
        Project existing = findProjectOrThrow(projectId);
        projectService.removeRequirement(existing, actingStudentId, skillId);
        return ResponseEntity.ok(new ApiMessageResponse("Project requirement removed successfully."));
    }

    private Project findProjectOrThrow(long projectId) {
        return projectService.getProject(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found (id=" + projectId + ")."));
    }

    private static boolean matchesSearch(Project project, String kw) {
        return safeLower(project.getTitle()).contains(kw)
                || safeLower(project.getCategory()).contains(kw)
                || safeLower(project.getDescription()).contains(kw)
                || project.getRequirements().stream()
                .anyMatch(r -> r.getSkill() != null && safeLower(r.getSkill().getName()).contains(kw));
    }

    private static String safeLower(String value) {
        return value == null ? "" : value.toLowerCase();
    }

    private static void validatePositiveId(long id, String name) {
        if (id <= 0) {
            throw new ValidationException(name + " must be a positive identifier.");
        }
    }

    private static long requireStudentId(SkillBridgeUserPrincipal principal) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        return principal.getStudentId();
    }
}
