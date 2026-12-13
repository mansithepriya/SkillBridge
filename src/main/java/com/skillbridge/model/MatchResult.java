package com.skillbridge.model;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Complete weighted matching evaluation for a (Student, Project) pair with human-readable explanation.
 */
public class MatchResult {
    private final Student student;
    private final Project project;
    private final double weightedScorePercent;
    private final int mandatoryMet;
    private final int mandatoryTotal;
    private final List<SkillMatchDetail> details;
    private final String explanationSummary;

    public MatchResult(Student student, Project project, double weightedScorePercent,
                       int mandatoryMet, int mandatoryTotal, List<SkillMatchDetail> details,
                       String explanationSummary) {
        this.student = student;
        this.project = project;
        this.weightedScorePercent = weightedScorePercent;
        this.mandatoryMet = mandatoryMet;
        this.mandatoryTotal = mandatoryTotal;
        this.details = details;
        this.explanationSummary = explanationSummary;
    }

    public Student getStudent() {
        return student;
    }

    public Project getProject() {
        return project;
    }

    public double getWeightedScorePercent() {
        return weightedScorePercent;
    }

    public int getMandatoryMet() {
        return mandatoryMet;
    }

    public int getMandatoryTotal() {
        return mandatoryTotal;
    }

    public boolean allMandatoryMet() {
        return mandatoryMet >= mandatoryTotal;
    }

    public List<SkillMatchDetail> getDetails() {
        return details;
    }

    public String getExplanationSummary() {
        return explanationSummary;
    }

    public String getMatchedSkillsText() {
        return details.stream()
                .filter(d -> d.studentLevel() > 0)
                .map(SkillMatchDetail::formatExplanation)
                .collect(Collectors.joining("; "));
    }

    public String getMissingSkillsText() {
        String missing = details.stream()
                .filter(d -> d.studentLevel() <= 0)
                .map(d -> d.skill().getName() + " (Lv " + d.requiredLevel() + ")")
                .collect(Collectors.joining(", "));
        return missing.isBlank() ? "None" : missing;
    }
}
