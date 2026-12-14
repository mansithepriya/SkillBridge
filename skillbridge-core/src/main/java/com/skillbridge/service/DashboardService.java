package com.skillbridge.service;

import com.skillbridge.model.DashboardSummary;
import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;

import java.util.List;
import java.util.Objects;

/**
 * Framework-independent service aggregating dashboard metrics, ranked open project matches,
 * and pending incoming invitations for an explicitly supplied student ID.
 */
public class DashboardService {

    private final StudentService studentService;
    private final ProjectService projectService;
    private final MatchingService matchingService;
    private final InvitationService invitationService;

    public DashboardService(StudentService studentService,
                            ProjectService projectService,
                            MatchingService matchingService,
                            InvitationService invitationService) {
        this.studentService = Objects.requireNonNull(studentService);
        this.projectService = Objects.requireNonNull(projectService);
        this.matchingService = Objects.requireNonNull(matchingService);
        this.invitationService = Objects.requireNonNull(invitationService);
    }

    public DashboardSummary getDashboardSummary(long studentId) {
        Student student = studentService.reloadStudent(studentId);
        List<Project> allProjects = projectService.listAllProjects();

        int activeCount = (int) allProjects.stream()
                .filter(p -> p.hasMember(studentId))
                .count();

        List<Project> discoverable = allProjects.stream()
                .filter(p -> p.getStatus() == Project.ProjectStatus.OPEN && !p.hasMember(studentId))
                .toList();

        List<MatchResult> recommended = matchingService.rankProjectsForStudent(student, discoverable);
        double bestMatch = recommended.isEmpty() ? 0.0 : recommended.get(0).getWeightedScorePercent();

        List<TeamInvitation> pendingIncoming = invitationService.getIncomingInvitations(studentId).stream()
                .filter(inv -> inv.getStatus() == TeamInvitation.InvitationStatus.PENDING)
                .toList();

        return new DashboardSummary(
                student,
                student.getSkills().size(),
                activeCount,
                pendingIncoming.size(),
                bestMatch,
                recommended,
                pendingIncoming
        );
    }
}
