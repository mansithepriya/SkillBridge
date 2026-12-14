package com.skillbridge.model;

/**
 * Associates a student with a skill and their self-assessed proficiency (1-5).
 */
public class StudentSkill {
    private long studentId;
    private Skill skill;
    private int proficiencyLevel; // 1 = Beginner .. 5 = Expert
    private double yearsExperience;

    public StudentSkill() {
    }

    public StudentSkill(long studentId, Skill skill, int proficiencyLevel, double yearsExperience) {
        this.studentId = studentId;
        this.skill = skill;
        this.proficiencyLevel = proficiencyLevel;
        this.yearsExperience = yearsExperience;
    }

    public long getStudentId() {
        return studentId;
    }

    public void setStudentId(long studentId) {
        this.studentId = studentId;
    }

    public Skill getSkill() {
        return skill;
    }

    public void setSkill(Skill skill) {
        this.skill = skill;
    }

    public int getProficiencyLevel() {
        return proficiencyLevel;
    }

    public void setProficiencyLevel(int proficiencyLevel) {
        this.proficiencyLevel = proficiencyLevel;
    }

    public double getYearsExperience() {
        return yearsExperience;
    }

    public void setYearsExperience(double yearsExperience) {
        this.yearsExperience = yearsExperience;
    }

    public String getProficiencyLabel() {
        return switch (proficiencyLevel) {
            case 1 -> "1 - Beginner";
            case 2 -> "2 - Elementary";
            case 3 -> "3 - Intermediate";
            case 4 -> "4 - Advanced";
            case 5 -> "5 - Expert";
            default -> String.valueOf(proficiencyLevel);
        };
    }
}
