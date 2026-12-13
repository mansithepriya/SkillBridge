package com.skillbridge.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Domain entity representing a registered student user and their skill portfolio.
 */
public class Student implements Identifiable {
    private long id;
    private String fullName;
    private String email;
    private String passwordHash;
    private String department;
    private int academicYear;
    private int availabilityHours;
    private String preferredRole;
    private String bio;
    private LocalDateTime createdAt;
    private final List<StudentSkill> skills = new ArrayList<>();

    public Student() {
        this.academicYear = 3;
        this.availabilityHours = 12;
        this.preferredRole = "Full-Stack Developer";
    }

    public Student(long id, String fullName, String email, String department, int academicYear,
                   int availabilityHours, String preferredRole, String bio) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.department = department;
        this.academicYear = academicYear;
        this.availabilityHours = availabilityHours;
        this.preferredRole = preferredRole;
        this.bio = bio;
    }

    @Override
    public long getId() {
        return id;
    }

    @Override
    public void setId(long id) {
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public int getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(int academicYear) {
        this.academicYear = academicYear;
    }

    public int getAvailabilityHours() {
        return availabilityHours;
    }

    public void setAvailabilityHours(int availabilityHours) {
        this.availabilityHours = availabilityHours;
    }

    public String getPreferredRole() {
        return preferredRole;
    }

    public void setPreferredRole(String preferredRole) {
        this.preferredRole = preferredRole;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<StudentSkill> getSkills() {
        return skills;
    }

    public void setSkills(List<StudentSkill> newSkills) {
        this.skills.clear();
        if (newSkills != null) {
            this.skills.addAll(newSkills);
        }
    }

    public Optional<StudentSkill> findSkillById(long skillId) {
        return skills.stream()
                .filter(s -> s.getSkill() != null && s.getSkill().getId() == skillId)
                .findFirst();
    }

    public int getProficiencyForSkill(long skillId) {
        return findSkillById(skillId)
                .map(StudentSkill::getProficiencyLevel)
                .orElse(0);
    }

    @Override
    public String toString() {
        return fullName + " (" + department + ", Year " + academicYear + ")";
    }
}
