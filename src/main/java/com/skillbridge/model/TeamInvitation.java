package com.skillbridge.model;

import java.time.LocalDateTime;

/**
 * Represents a project team invitation sent from a project owner to a candidate student.
 */
public class TeamInvitation implements Identifiable {

    public enum InvitationStatus {
        PENDING, ACCEPTED, REJECTED, CANCELLED
    }

    private long id;
    private long projectId;
    private String projectTitle;
    private long senderId;
    private String senderName;
    private long recipientId;
    private String recipientName;
    private String proposedRole;
    private String message;
    private double matchScoreSnapshot;
    private InvitationStatus status = InvitationStatus.PENDING;
    private LocalDateTime createdAt;
    private LocalDateTime respondedAt;

    public TeamInvitation() {
    }

    @Override
    public long getId() {
        return id;
    }

    @Override
    public void setId(long id) {
        this.id = id;
    }

    public long getProjectId() {
        return projectId;
    }

    public void setProjectId(long projectId) {
        this.projectId = projectId;
    }

    public String getProjectTitle() {
        return projectTitle;
    }

    public void setProjectTitle(String projectTitle) {
        this.projectTitle = projectTitle;
    }

    public long getSenderId() {
        return senderId;
    }

    public void setSenderId(long senderId) {
        this.senderId = senderId;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public long getRecipientId() {
        return recipientId;
    }

    public void setRecipientId(long recipientId) {
        this.recipientId = recipientId;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public void setRecipientName(String recipientName) {
        this.recipientName = recipientName;
    }

    public String getProposedRole() {
        return proposedRole;
    }

    public void setProposedRole(String proposedRole) {
        this.proposedRole = proposedRole;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public double getMatchScoreSnapshot() {
        return matchScoreSnapshot;
    }

    public void setMatchScoreSnapshot(double matchScoreSnapshot) {
        this.matchScoreSnapshot = matchScoreSnapshot;
    }

    public InvitationStatus getStatus() {
        return status;
    }

    public void setStatus(InvitationStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getRespondedAt() {
        return respondedAt;
    }

    public void setRespondedAt(LocalDateTime respondedAt) {
        this.respondedAt = respondedAt;
    }
}
