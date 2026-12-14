package com.skillbridge.model;

import java.util.List;

/**
 * Aggregated student dashboard view combining profile metrics, ranked open projects,
 * and pending incoming invitations.
 */
public record DashboardSummary(
        Student student,
        int skillCount,
        int activeProjectCount,
        int pendingInvitationCount,
        double bestProjectFitPercent,
        List<MatchResult> recommendedOpenProjects,
        List<TeamInvitation> pendingIncomingInvitations
) {
}
