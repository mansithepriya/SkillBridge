package com.skillbridge.web.controller;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.SkillGapReport;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamRecommendation;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.ResourceNotFoundException;
import com.skillbridge.service.StudentService;
import com.skillbridge.service.ValidationException;
import com.skillbridge.web.dto.CandidateMatchResponse;
import com.skillbridge.web.dto.TeamRecommendationResponse;
import com.skillbridge.web.dto.TeamSkillGapResponse;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Authenticated, owner-restricted REST endpoints exposing weighted candidate ranking,
 * greedy team formation recommendations, and team skill coverage/gap analysis.
 */
@RestController
@RequestMapping("/api/projects/{projectId}/matching")
public class MatchingController {

    private final ProjectService projectService;
    private final StudentService studentService;
    private final MatchingService matchingService;

    public MatchingController(ProjectService projectService,
                              StudentService studentService,
                              MatchingService matchingService) {
        this.projectService = projectService;
        this.studentService = studentService;
        this.matchingService = matchingService;
    }

    @GetMapping("/candidates")
    public ResponseEntity<List<CandidateMatchResponse>> rankCandidates(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId,
            @RequestParam(required = false, defaultValue = "true") boolean includeMembers) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId);
        Project project = findProjectOrThrow(projectId);

        List<Student> candidatePool = project.getOwnerId() == actingStudentId
                ? studentService.listAllStudents()
                : List.of();
        List<MatchResult> ranked = matchingService.rankCandidatesForOwner(
                project, actingStudentId, candidatePool, includeMembers);

        return ResponseEntity.ok(ranked.stream()
                .map(result -> CandidateMatchResponse.from(result, project))
                .toList());
    }

    @GetMapping("/recommendations")
    public ResponseEntity<TeamRecommendationResponse> recommendTeam(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId);
        Project project = findProjectOrThrow(projectId);

        List<Student> candidatePool = project.getOwnerId() == actingStudentId
                ? studentService.listAllStudents()
                : List.of();
        TeamRecommendation recommendation = matchingService.recommendOptimalTeamForOwner(
                project, actingStudentId, candidatePool);

        return ResponseEntity.ok(TeamRecommendationResponse.from(recommendation));
    }

    @GetMapping("/gaps")
    public ResponseEntity<TeamSkillGapResponse> analyzeTeamGaps(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId);
        Project project = findProjectOrThrow(projectId);

        SkillGapReport report = matchingService.analyzeProjectTeamGapForOwner(project, actingStudentId);
        return ResponseEntity.ok(TeamSkillGapResponse.from(project, report));
    }

    private Project findProjectOrThrow(long projectId) {
        return projectService.getProject(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found (id=" + projectId + ")."));
    }

    private static void validatePositiveId(long projectId) {
        if (projectId <= 0) {
            throw new ValidationException("projectId must be a positive identifier.");
        }
    }

    private static long requireStudentId(SkillBridgeUserPrincipal principal) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        return principal.getStudentId();
    }
}
