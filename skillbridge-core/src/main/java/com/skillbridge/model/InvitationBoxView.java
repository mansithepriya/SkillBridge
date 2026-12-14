package com.skillbridge.model;

import java.util.List;

/**
 * Filtered, sorted invitation view paired with summary counts calculated over all items.
 */
public record InvitationBoxView(
        InvitationSummary summary,
        List<TeamInvitation> invitations
) {
}
