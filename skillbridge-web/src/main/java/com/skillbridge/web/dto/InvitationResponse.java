package com.skillbridge.web.dto;

import com.skillbridge.model.TeamInvitation;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Safe response DTO for incoming, sent, and project invitations.
 * Never exposes email addresses, password hashes, or internal entities.
 */
public record InvitationResponse(
        long id,
        long projectId,
        String projectTitle,
        long senderId,
        String senderName,
        long recipientId,
        String recipientName,
        String proposedRole,
        String message,
        double matchScoreSnapshot,
        String status,
        LocalDateTime createdAt,
        LocalDateTime respondedAt
) {

    public static InvitationResponse from(TeamInvitation inv) {
        Objects.requireNonNull(inv, "invitation must not be null");
        return new InvitationResponse(
                inv.getId(),
                inv.getProjectId(),
                inv.getProjectTitle(),
                inv.getSenderId(),
                inv.getSenderName(),
                inv.getRecipientId(),
                inv.getRecipientName(),
                inv.getProposedRole(),
                inv.getMessage(),
                inv.getMatchScoreSnapshot(),
                inv.getStatus() != null ? inv.getStatus().name() : TeamInvitation.InvitationStatus.PENDING.name(),
                inv.getCreatedAt(),
                inv.getRespondedAt()
        );
    }
}
