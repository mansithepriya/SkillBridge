package com.skillbridge.dao;

import com.skillbridge.model.TeamInvitation;

import java.util.List;
import java.util.Optional;

public interface InvitationDao {
    TeamInvitation create(TeamInvitation invitation);
    Optional<TeamInvitation> findById(long id);
    List<TeamInvitation> findByRecipient(long recipientId);
    List<TeamInvitation> findBySender(long senderId);
    List<TeamInvitation> findByProject(long projectId);
    boolean hasPendingInvitation(long projectId, long recipientId);
    void acceptInvitation(long invitationId, long recipientId);
    void rejectInvitation(long invitationId, long recipientId);
    void cancelInvitation(long invitationId, long senderId);
}
