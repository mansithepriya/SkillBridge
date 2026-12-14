package com.skillbridge.model;

/**
 * Resolved invitation status and reinvite eligibility for a candidate on a project.
 */
public record CandidateInvitationStatus(
        CandidateInvitationState state,
        TeamInvitation latestInvitation,
        boolean reinviteAllowed
) {
}
