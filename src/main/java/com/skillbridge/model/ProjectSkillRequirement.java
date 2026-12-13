package com.skillbridge.model;

/**
 * Defines a weighted skill requirement for a SkillBridge project.
 */
public class ProjectSkillRequirement {
    private long projectId;
    private Skill skill;
    private int minProficiency; // 1..5
    private double weight;      // > 0, e.g., 1.0 .. 5.0
    private boolean mandatory;

    public ProjectSkillRequirement() {
        this.minProficiency = 3;
        this.weight = 1.0;
    }

    public ProjectSkillRequirement(long projectId, Skill skill, int minProficiency, double weight, boolean mandatory) {
        this.projectId = projectId;
        this.skill = skill;
        this.minProficiency = minProficiency;
        this.weight = weight;
        this.mandatory = mandatory;
    }

    public long getProjectId() {
        return projectId;
    }

    public void setProjectId(long projectId) {
        this.projectId = projectId;
    }

    public Skill getSkill() {
        return skill;
    }

    public void setSkill(Skill skill) {
        this.skill = skill;
    }

    public int getMinProficiency() {
        return minProficiency;
    }

    public void setMinProficiency(int minProficiency) {
        this.minProficiency = minProficiency;
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = weight;
    }

    public boolean isMandatory() {
        return mandatory;
    }

    public void setMandatory(boolean mandatory) {
        this.mandatory = mandatory;
    }
}
