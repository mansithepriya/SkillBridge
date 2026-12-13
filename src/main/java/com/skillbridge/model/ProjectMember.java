package com.skillbridge.model;

import java.time.LocalDateTime;

/**
 * Represents a student who has joined a project team.
 */
public class ProjectMember {
    private long projectId;
    private Student student;
    private String projectRole;
    private LocalDateTime joinedAt;

    public ProjectMember() {
    }

    public ProjectMember(long projectId, Student student, String projectRole, LocalDateTime joinedAt) {
        this.projectId = projectId;
        this.student = student;
        this.projectRole = projectRole;
        this.joinedAt = joinedAt;
    }

    public long getProjectId() {
        return projectId;
    }

    public void setProjectId(long projectId) {
        this.projectId = projectId;
    }

    public Student getStudent() {
        return student;
    }

    public void setStudent(Student student) {
        this.student = student;
    }

    public String getProjectRole() {
        return projectRole;
    }

    public void setProjectRole(String projectRole) {
        this.projectRole = projectRole;
    }

    public LocalDateTime getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(LocalDateTime joinedAt) {
        this.joinedAt = joinedAt;
    }
}
