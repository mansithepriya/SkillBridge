package com.skillbridge.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Domain entity representing an academic/student project seeking collaborators.
 */
public class Project implements Identifiable {

    public enum ProjectStatus {
        OPEN, IN_PROGRESS, COMPLETED, CLOSED
    }

    private long id;
    private long ownerId;
    private String ownerName;
    private String title;
    private String description;
    private String category;
    private ProjectStatus status = ProjectStatus.OPEN;
    private int maxTeamSize = 4;
    private int deadlineWeeks = 8;
    private LocalDateTime createdAt;

    private final List<ProjectSkillRequirement> requirements = new ArrayList<>();
    private final List<ProjectMember> members = new ArrayList<>();

    public Project() {
    }

    public Project(long id, long ownerId, String title, String description, String category,
                   ProjectStatus status, int maxTeamSize, int deadlineWeeks) {
        this.id = id;
        this.ownerId = ownerId;
        this.title = title;
        this.description = description;
        this.category = category;
        this.status = status != null ? status : ProjectStatus.OPEN;
        this.maxTeamSize = maxTeamSize;
        this.deadlineWeeks = deadlineWeeks;
    }

    @Override
    public long getId() {
        return id;
    }

    @Override
    public void setId(long id) {
        this.id = id;
    }

    public long getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(long ownerId) {
        this.ownerId = ownerId;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public void setStatus(ProjectStatus status) {
        this.status = status;
    }

    public int getMaxTeamSize() {
        return maxTeamSize;
    }

    public void setMaxTeamSize(int maxTeamSize) {
        this.maxTeamSize = maxTeamSize;
    }

    public int getDeadlineWeeks() {
        return deadlineWeeks;
    }

    public void setDeadlineWeeks(int deadlineWeeks) {
        this.deadlineWeeks = deadlineWeeks;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<ProjectSkillRequirement> getRequirements() {
        return requirements;
    }

    public void setRequirements(List<ProjectSkillRequirement> newRequirements) {
        this.requirements.clear();
        if (newRequirements != null) {
            this.requirements.addAll(newRequirements);
        }
    }

    public List<ProjectMember> getMembers() {
        return members;
    }

    public void setMembers(List<ProjectMember> newMembers) {
        this.members.clear();
        if (newMembers != null) {
            this.members.addAll(newMembers);
        }
    }

    public boolean hasMember(long studentId) {
        return ownerId == studentId || members.stream()
                .anyMatch(m -> m.getStudent() != null && m.getStudent().getId() == studentId);
    }

    public int getOpenSlots() {
        int currentCount = Math.max(members.size(), 1);
        return Math.max(0, maxTeamSize - currentCount);
    }

    @Override
    public String toString() {
        return title + " [" + category + "]";
    }
}
