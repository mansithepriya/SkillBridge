package com.skillbridge.model;

import java.util.List;

/**
 * Outcome of a batch invitation request separating successful submissions from per-candidate failures.
 */
public record BatchInvitationResult(
        List<TeamInvitation> succeeded,
        List<BatchInvitationFailure> failed
) {
    public record BatchInvitationFailure(long studentId, String studentName, String reason) {
    }
}
