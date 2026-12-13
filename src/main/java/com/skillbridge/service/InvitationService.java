package com.skillbridge.service;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.model.Project;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;

import java.util.List;

/**
 * Coordinates team invitation lifecycle: sending, accepting (transactional), rejecting, and cancelling.
 */
public class InvitationService {

    private final InvitationDao invitationDao;

    public InvitationService(InvitationDao invitationDao) {
        this.invitationDao = invitationDao;
    }

    public TeamInvitation sendInvitation(Project project, Student sender, Student recipient,
                                         String proposedRole, String message, double matchScore) {
        if (project.getOwnerId() != sender.getId()) {
            throw new ValidationException("Only the project owner can send team invitations.");
        }
        if (project.hasMember(recipient.getId())) {
            throw new ValidationException(recipient.getFullName() + " is already a member of this project.");
        }
        if (project.getOpenSlots() <= 0) {
            throw new ValidationException("This project team has already reached its maximum size.");
        }
        if (invitationDao.hasPendingInvitation(project.getId(), recipient.getId())) {
            throw new ValidationException("A pending invitation already exists for " + recipient.getFullName() + ".");
        }

        TeamInvitation invitation = new TeamInvitation();
        invitation.setProjectId(project.getId());
        invitation.setSenderId(sender.getId());
        invitation.setRecipientId(recipient.getId());
        invitation.setProposedRole(proposedRole == null || proposedRole.isBlank()
                ? recipient.getPreferredRole() : proposedRole.trim());
        invitation.setMessage(message == null ? "" : message.trim());
        invitation.setMatchScoreSnapshot(matchScore);

        return invitationDao.create(invitation);
    }

    public List<TeamInvitation> getIncomingInvitations(long studentId) {
        return invitationDao.findByRecipient(studentId);
    }

    public List<TeamInvitation> getSentInvitations(long studentId) {
        return invitationDao.findBySender(studentId);
    }

    public List<TeamInvitation> getProjectInvitations(long projectId) {
        return invitationDao.findByProject(projectId);
    }

    public void acceptInvitation(long invitationId, long recipientId) {
        invitationDao.acceptInvitation(invitationId, recipientId);
    }

    public void rejectInvitation(long invitationId, long recipientId) {
        invitationDao.rejectInvitation(invitationId, recipientId);
    }

    public void cancelInvitation(long invitationId, long senderId) {
        invitationDao.cancelInvitation(invitationId, senderId);
    }
}
