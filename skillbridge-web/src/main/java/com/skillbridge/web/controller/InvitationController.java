package com.skillbridge.web.controller;

import com.skillbridge.model.InvitationBoxView;
import com.skillbridge.model.Project;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.service.AuthorizationException;
import com.skillbridge.service.InvitationService;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.ResourceNotFoundException;
import com.skillbridge.service.StudentService;
import com.skillbridge.service.ValidationException;
import com.skillbridge.web.dto.ApiMessageResponse;
import com.skillbridge.web.dto.BatchInvitationRequest;
import com.skillbridge.web.dto.BatchInvitationResponse;
import com.skillbridge.web.dto.InvitationBoxResponse;
import com.skillbridge.web.dto.InvitationResponse;
import com.skillbridge.web.dto.SendInvitationRequest;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Authenticated REST endpoints for sending, listing, responding to, and cancelling team invitations.
 */
@RestController
@RequestMapping("/api")
public class InvitationController {

    private static final Set<String> VALID_STATUS_FILTERS = Set.of(
            "ALL", "PENDING", "ACCEPTED", "DECLINED", "REJECTED", "CANCELLED"
    );

    private final InvitationService invitationService;
    private final ProjectService projectService;
    private final StudentService studentService;
    private final MatchingService matchingService;

    public InvitationController(InvitationService invitationService,
                              ProjectService projectService,
                              StudentService studentService,
                              MatchingService matchingService) {
        this.invitationService = invitationService;
        this.projectService = projectService;
        this.studentService = studentService;
        this.matchingService = matchingService;
    }

    @PostMapping("/invitations")
    public ResponseEntity<InvitationResponse> sendInvitation(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @Valid @RequestBody SendInvitationRequest request) {
        long actingSenderId = requireStudentId(principal);
        Project project = findProjectOrThrow(request.projectId());
        if (project.getOwnerId() != actingSenderId) {
            throw new AuthorizationException("Only the project owner can send team invitations.");
        }

        Student recipient = studentService.reloadStudent(request.recipientId());
        double matchScore = matchingService.evaluateStudentForProject(recipient, project).getWeightedScorePercent();

        TeamInvitation created = invitationService.sendInvitation(
                project,
                actingSenderId,
                recipient,
                request.proposedRole(),
                request.message(),
                matchScore
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(InvitationResponse.from(created));
    }

    @PostMapping("/invitations/batch")
    public ResponseEntity<BatchInvitationResponse> sendBatchInvitations(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @Valid @RequestBody BatchInvitationRequest request) {
        long actingSenderId = requireStudentId(principal);
        Project project = findProjectOrThrow(request.projectId());
        if (project.getOwnerId() != actingSenderId) {
            throw new AuthorizationException("Only the project owner can send team invitations.");
        }

        List<InvitationResponse> succeeded = new ArrayList<>();
        List<BatchInvitationResponse.BatchInvitationFailureDto> failed = new ArrayList<>();

        for (BatchInvitationRequest.BatchInvitationCandidateRequest candidateReq : request.recipients()) {
            long recipientId = candidateReq.recipientId();
            String recipientName = "Student #" + recipientId;
            try {
                Student recipient = studentService.reloadStudent(recipientId);
                recipientName = recipient.getFullName();
                double matchScore = matchingService.evaluateStudentForProject(recipient, project)
                        .getWeightedScorePercent();
                TeamInvitation created = invitationService.sendInvitation(
                        project,
                        actingSenderId,
                        recipient,
                        candidateReq.proposedRole(),
                        candidateReq.message(),
                        matchScore
                );
                succeeded.add(InvitationResponse.from(created));
            } catch (ValidationException | ResourceNotFoundException ex) {
                failed.add(new BatchInvitationResponse.BatchInvitationFailureDto(
                        recipientId, recipientName, ex.getMessage()));
            }
        }
        return ResponseEntity.ok(BatchInvitationResponse.from(succeeded, failed));
    }

    @GetMapping("/invitations/incoming")
    public ResponseEntity<InvitationBoxResponse> getIncomingInvitations(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search) {
        long actingStudentId = requireStudentId(principal);
        validateStatusFilter(status);
        InvitationBoxView view = invitationService.getIncomingInvitationView(actingStudentId, status, search);
        return ResponseEntity.ok(InvitationBoxResponse.from(view));
    }

    @GetMapping("/invitations/sent")
    public ResponseEntity<InvitationBoxResponse> getSentInvitations(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search) {
        long actingStudentId = requireStudentId(principal);
        validateStatusFilter(status);
        InvitationBoxView view = invitationService.getSentInvitationView(actingStudentId, status, search);
        return ResponseEntity.ok(InvitationBoxResponse.from(view));
    }

    @GetMapping("/projects/{projectId}/invitations")
    public ResponseEntity<List<InvitationResponse>> getProjectInvitations(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long projectId) {
        long actingStudentId = requireStudentId(principal);
        validatePositiveId(projectId, "projectId");
        Project project = findProjectOrThrow(projectId);

        List<InvitationResponse> invitations = invitationService
                .getProjectInvitationsForOwner(project, actingStudentId).stream()
                .map(InvitationResponse::from)
                .toList();
        return ResponseEntity.ok(invitations);
    }

    @PostMapping("/invitations/{invitationId}/accept")
    public ResponseEntity<ApiMessageResponse> acceptInvitation(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long invitationId) {
        long actingRecipientId = requireStudentId(principal);
        validatePositiveId(invitationId, "invitationId");
        invitationService.acceptInvitation(invitationId, actingRecipientId);
        return ResponseEntity.ok(new ApiMessageResponse("Invitation accepted. You have joined the project team."));
    }

    @PostMapping("/invitations/{invitationId}/reject")
    public ResponseEntity<ApiMessageResponse> rejectInvitation(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long invitationId) {
        long actingRecipientId = requireStudentId(principal);
        validatePositiveId(invitationId, "invitationId");
        invitationService.rejectInvitation(invitationId, actingRecipientId);
        return ResponseEntity.ok(new ApiMessageResponse("Invitation declined."));
    }

    @PostMapping("/invitations/{invitationId}/cancel")
    public ResponseEntity<ApiMessageResponse> cancelInvitation(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long invitationId) {
        long actingSenderId = requireStudentId(principal);
        validatePositiveId(invitationId, "invitationId");
        invitationService.cancelInvitation(invitationId, actingSenderId);
        return ResponseEntity.ok(new ApiMessageResponse("Invitation cancelled."));
    }

    private Project findProjectOrThrow(long projectId) {
        return projectService.getProject(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found (id=" + projectId + ")."));
    }

    private static void validateStatusFilter(String status) {
        if (status == null || status.isBlank()) {
            return;
        }
        if (!VALID_STATUS_FILTERS.contains(status.trim().toUpperCase())) {
            throw new ValidationException("Invalid invitation status filter: " + status);
        }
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
