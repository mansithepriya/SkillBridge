package com.skillbridge.web.dto;

import com.skillbridge.model.DashboardSummary;
import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.Student;

import java.util.List;
import java.util.Objects;

/**
 * Safe response DTO for the authenticated student's home dashboard.
 * Excludes Student domain objects, email addresses, and password hashes.
 */
public record DashboardResponse(
        DashboardStudentDto student,
        int skillCount,
        int activeProjectCount,
        int pendingInvitationCount,
        double bestProjectFitPercent,
        List<RecommendedProjectMatchDto> recommendedOpenProjects,
        List<InvitationResponse> pendingIncomingInvitations
) {

    public record DashboardStudentDto(
            long id,
            String fullName,
            String department,
            int academicYear,
            int availabilityHours,
            String preferredRole
    ) {
        public static DashboardStudentDto from(Student student) {
            Objects.requireNonNull(student, "student must not be null");
            return new DashboardStudentDto(
                    student.getId(),
                    student.getFullName(),
                    student.getDepartment(),
                    student.getAcademicYear(),
                    student.getAvailabilityHours(),
                    student.getPreferredRole()
            );
        }
    }

    public record RecommendedProjectMatchDto(
            long projectId,
            String title,
            String category,
            String ownerName,
            int openSlots,
            int maxTeamSize,
            int deadlineWeeks,
            double weightedScorePercent,
            int mandatoryMet,
            int mandatoryTotal,
            boolean allMandatoryMet,
            String explanationSummary,
            List<SkillMatchDetailResponse> details
    ) {
        public static RecommendedProjectMatchDto from(MatchResult result) {
            Objects.requireNonNull(result, "matchResult must not be null");
            Project project = Objects.requireNonNull(result.getProject(), "project must not be null");
            List<SkillMatchDetailResponse> breakdown = result.getDetails().stream()
                    .map(SkillMatchDetailResponse::from)
                    .toList();
            return new RecommendedProjectMatchDto(
                    project.getId(),
                    project.getTitle(),
                    project.getCategory(),
                    project.getOwnerName(),
                    project.getOpenSlots(),
                    project.getMaxTeamSize(),
                    project.getDeadlineWeeks(),
                    result.getWeightedScorePercent(),
                    result.getMandatoryMet(),
                    result.getMandatoryTotal(),
                    result.allMandatoryMet(),
                    result.getExplanationSummary(),
                    breakdown
            );
        }
    }

    public static DashboardResponse from(DashboardSummary summary) {
        Objects.requireNonNull(summary, "summary must not be null");
        List<RecommendedProjectMatchDto> recs = summary.recommendedOpenProjects().stream()
                .map(RecommendedProjectMatchDto::from)
                .toList();
        List<InvitationResponse> pendingInvites = summary.pendingIncomingInvitations().stream()
                .map(InvitationResponse::from)
                .toList();
        return new DashboardResponse(
                DashboardStudentDto.from(summary.student()),
                summary.skillCount(),
                summary.activeProjectCount(),
                summary.pendingInvitationCount(),
                summary.bestProjectFitPercent(),
                recs,
                pendingInvites
        );
    }
}
