package com.skillbridge.service;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.model.BatchInvitationResult;
import com.skillbridge.model.CandidateInvitationState;
import com.skillbridge.model.CandidateInvitationStatus;
import com.skillbridge.model.InvitationBoxView;
import com.skillbridge.model.InvitationSummary;
import com.skillbridge.model.Project;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.model.TeamPickStep;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Coordinates team invitation lifecycle, eligibility resolution, batch recommendations,
 * and incoming/sent invitation aggregation using explicit actor IDs.
 */
public class InvitationService {

    private final InvitationDao invitationDao;

    public InvitationService(InvitationDao invitationDao) {
        this.invitationDao = Objects.requireNonNull(invitationDao, "invitationDao must not be null");
    }

    public TeamInvitation sendInvitation(Project project, Student sender, Student recipient,
                                         String proposedRole, String message, double matchScore) {
        if (sender == null) {
            throw new AuthenticationException("Authenticated sender is required.");
        }
        return sendInvitation(project, sender.getId(), recipient, proposedRole, message, matchScore);
    }

    public TeamInvitation sendInvitation(Project project, long actingSenderId, Student recipient,
                                         String proposedRole, String message, double matchScore) {
        if (project == null) {
            throw new ResourceNotFoundException("Target project was not found.");
        }
        if (recipient == null) {
            throw new ResourceNotFoundException("Target recipient student was not found.");
        }
        if (project.getOwnerId() != actingSenderId) {
            throw new AuthorizationException("Only the project owner can send team invitations.");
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
        invitation.setSenderId(actingSenderId);
        invitation.setRecipientId(recipient.getId());
        invitation.setProposedRole(proposedRole == null || proposedRole.isBlank()
                ? recipient.getPreferredRole() : proposedRole.trim());
        invitation.setMessage(message == null ? "" : message.trim());
        invitation.setMatchScoreSnapshot(matchScore);

        return invitationDao.create(invitation);
    }

    public BatchInvitationResult sendBatchInvitations(Project project, long actingSenderId, List<TeamPickStep> steps) {
        if (project == null) {
            throw new ResourceNotFoundException("Target project was not found.");
        }
        if (project.getOwnerId() != actingSenderId) {
            throw new AuthorizationException("Only the project owner can send team invitations.");
        }
        List<TeamInvitation> succeeded = new ArrayList<>();
        List<BatchInvitationResult.BatchInvitationFailure> failed = new ArrayList<>();
        if (steps == null || steps.isEmpty()) {
            return new BatchInvitationResult(succeeded, failed);
        }

        for (TeamPickStep step : steps) {
            Student candidate = step.selectedStudent();
            if (candidate == null) {
                continue;
            }
            try {
                TeamInvitation created = sendInvitation(
                        project,
                        actingSenderId,
                        candidate,
                        candidate.getPreferredRole(),
                        "Greedy Team Recommender Pick #" + step.stepNumber() + ": " + step.rationale(),
                        step.individualMatchPercent()
                );
                succeeded.add(created);
            } catch (Exception ex) {
                failed.add(new BatchInvitationResult.BatchInvitationFailure(
                        candidate.getId(), candidate.getFullName(), ex.getMessage()));
            }
        }
        return new BatchInvitationResult(succeeded, failed);
    }

    public Map<Long, CandidateInvitationStatus> resolveCandidateStatuses(Project project) {
        Map<Long, CandidateInvitationStatus> resolved = new HashMap<>();
        if (project == null) {
            return resolved;
        }
        Map<Long, TeamInvitation> latestByRecipient = new HashMap<>();
        for (TeamInvitation inv : invitationDao.findByProject(project.getId())) {
            long recipientId = inv.getRecipientId();
            TeamInvitation existing = latestByRecipient.get(recipientId);
            if (existing == null
                    || inv.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED
                    || (inv.getStatus() == TeamInvitation.InvitationStatus.PENDING
                    && existing.getStatus() != TeamInvitation.InvitationStatus.ACCEPTED)) {
                latestByRecipient.put(recipientId, inv);
            }
        }

        latestByRecipient.forEach((recipientId, latest) -> {
            CandidateInvitationState state;
            if (project.hasMember(recipientId) || latest.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED) {
                state = CandidateInvitationState.JOINED;
            } else if (latest.getStatus() == TeamInvitation.InvitationStatus.PENDING) {
                state = CandidateInvitationState.INVITED;
            } else if (latest.getStatus() == TeamInvitation.InvitationStatus.REJECTED) {
                state = CandidateInvitationState.DECLINED;
            } else {
                state = CandidateInvitationState.AVAILABLE;
            }
            boolean reinviteAllowed = !project.hasMember(recipientId)
                    && project.getOpenSlots() > 0
                    && state != CandidateInvitationState.INVITED
                    && state != CandidateInvitationState.JOINED;
            resolved.put(recipientId, new CandidateInvitationStatus(state, latest, reinviteAllowed));
        });
        return resolved;
    }

    public boolean isEligibleForInvitation(Project project, Student candidate,
                                           Map<Long, CandidateInvitationStatus> statuses) {
        if (project == null || candidate == null || project.hasMember(candidate.getId()) || project.getOpenSlots() <= 0) {
            return false;
        }
        CandidateInvitationStatus status = statuses != null ? statuses.get(candidate.getId()) : null;
        if (status == null) {
            return true;
        }
        return status.state() != CandidateInvitationState.INVITED
                && status.state() != CandidateInvitationState.JOINED;
    }

    public List<TeamInvitation> getIncomingInvitations(long studentId) {
        return invitationDao.findByRecipient(studentId);
    }

    public List<TeamInvitation> getSentInvitations(long studentId) {
        return invitationDao.findBySender(studentId);
    }

    public InvitationBoxView getIncomingInvitationView(long studentId, String statusFilter, String searchQuery) {
        List<TeamInvitation> all = getIncomingInvitations(studentId);
        return new InvitationBoxView(summarize(all), filterAndSort(all, true, statusFilter, searchQuery));
    }

    public InvitationBoxView getSentInvitationView(long studentId, String statusFilter, String searchQuery) {
        List<TeamInvitation> all = getSentInvitations(studentId);
        return new InvitationBoxView(summarize(all), filterAndSort(all, false, statusFilter, searchQuery));
    }

    public InvitationSummary summarize(List<TeamInvitation> items) {
        if (items == null || items.isEmpty()) {
            return new InvitationSummary(0, 0, 0, 0);
        }
        int pending = (int) items.stream().filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.PENDING).count();
        int accepted = (int) items.stream().filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED).count();
        int declined = (int) items.stream().filter(i -> i.getStatus() == TeamInvitation.InvitationStatus.REJECTED).count();
        return new InvitationSummary(items.size(), pending, accepted, declined);
    }

    public List<TeamInvitation> filterAndSort(List<TeamInvitation> items, boolean incoming,
                                              String statusFilter, String searchQuery) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        String query = searchQuery == null ? "" : searchQuery.trim().toLowerCase();
        Comparator<TeamInvitation> order = Comparator
                .comparingInt((TeamInvitation inv) -> inv.getStatus() == TeamInvitation.InvitationStatus.PENDING ? 0 : 1)
                .thenComparing(TeamInvitation::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Comparator.comparingLong(TeamInvitation::getId).reversed());

        return items.stream()
                .filter(inv -> matchesStatusFilter(inv, statusFilter))
                .filter(inv -> matchesSearch(inv, query, incoming))
                .sorted(order)
                .toList();
    }

    private boolean matchesStatusFilter(TeamInvitation inv, String filter) {
        if (filter == null || filter.isBlank() || "All".equalsIgnoreCase(filter)) {
            return true;
        }
        return switch (filter.trim()) {
            case "Pending", "PENDING" -> inv.getStatus() == TeamInvitation.InvitationStatus.PENDING;
            case "Accepted", "ACCEPTED" -> inv.getStatus() == TeamInvitation.InvitationStatus.ACCEPTED;
            case "Declined", "REJECTED" -> inv.getStatus() == TeamInvitation.InvitationStatus.REJECTED;
            case "Cancelled", "CANCELLED" -> inv.getStatus() == TeamInvitation.InvitationStatus.CANCELLED;
            default -> true;
        };
    }

    private boolean matchesSearch(TeamInvitation inv, String query, boolean incoming) {
        if (query.isEmpty()) {
            return true;
        }
        String person = incoming ? safe(inv.getSenderName()) : safe(inv.getRecipientName());
        return safe(inv.getProjectTitle()).toLowerCase().contains(query)
                || person.toLowerCase().contains(query)
                || safe(inv.getProposedRole()).toLowerCase().contains(query)
                || safe(inv.getMessage()).toLowerCase().contains(query);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    public List<TeamInvitation> getProjectInvitations(long projectId) {
        return invitationDao.findByProject(projectId);
    }

    public List<TeamInvitation> getProjectInvitationsForOwner(Project project, long actingStudentId) {
        if (project == null) {
            throw new ResourceNotFoundException("Target project was not found.");
        }
        if (project.getOwnerId() != actingStudentId) {
            throw new AuthorizationException("Only the project owner can view project invitations.");
        }
        return invitationDao.findByProject(project.getId());
    }

    public void acceptInvitation(long invitationId, long actingRecipientId) {
        invitationDao.acceptInvitation(invitationId, actingRecipientId);
    }

    public void rejectInvitation(long invitationId, long actingRecipientId) {
        invitationDao.rejectInvitation(invitationId, actingRecipientId);
    }

    public void cancelInvitation(long invitationId, long actingSenderId) {
        invitationDao.cancelInvitation(invitationId, actingSenderId);
    }
}
