package com.skillbridge.algorithm;

import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.SkillGapItem;
import com.skillbridge.model.SkillGapReport;
import com.skillbridge.model.Student;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Analyzes missing and under-leveled skills for either a single student or an entire project team,
 * prioritizing remediation actions by weighted readiness gain.
 */
public class SkillGapAnalyzer {

    private final ScoringStrategy scoringStrategy;

    public SkillGapAnalyzer() {
        this(ScoringStrategy.linearCapped());
    }

    public SkillGapAnalyzer(ScoringStrategy scoringStrategy) {
        this.scoringStrategy = Objects.requireNonNull(scoringStrategy);
    }

    public SkillGapReport analyzeStudentGap(Student student, Project project) {
        Objects.requireNonNull(student);
        Objects.requireNonNull(project);

        Map<Long, Integer> levelBySkill = project.getRequirements().stream()
                .collect(Collectors.toMap(
                        r -> r.getSkill().getId(),
                        r -> student.getProficiencyForSkill(r.getSkill().getId()),
                        Math::max
                ));

        return buildReport(
                "Student Gap: " + student.getFullName() + " -> " + project.getTitle(),
                project.getRequirements(),
                req -> levelBySkill.getOrDefault(req.getSkill().getId(), 0),
                false
        );
    }

    public SkillGapReport analyzeTeamGap(Project project, List<Student> teamMembers) {
        Objects.requireNonNull(project);
        Objects.requireNonNull(teamMembers);

        return buildReport(
                "Team Coverage Gap: " + project.getTitle(),
                project.getRequirements(),
                req -> teamMembers.stream()
                        .mapToInt(m -> m.getProficiencyForSkill(req.getSkill().getId()))
                        .max()
                        .orElse(0),
                true
        );
    }

    private SkillGapReport buildReport(String title,
                                       List<ProjectSkillRequirement> requirements,
                                       Function<ProjectSkillRequirement, Integer> levelLookup,
                                       boolean teamScope) {
        if (requirements.isEmpty()) {
            return new SkillGapReport(title, 100.0, 0, 0, List.of(),
                    "No skill requirements defined for this project yet.");
        }

        double totalWeight = requirements.stream()
                .mapToDouble(ProjectSkillRequirement::getWeight)
                .sum();

        double currentWeighted = requirements.stream()
                .mapToDouble(req -> req.getWeight() * scoringStrategy.score(levelLookup.apply(req), req.getMinProficiency()))
                .sum();

        double readiness = totalWeight > 0 ? Math.round((currentWeighted / totalWeight) * 1000.0) / 10.0 : 100.0;

        int metCount = (int) requirements.stream()
                .filter(req -> levelLookup.apply(req) >= req.getMinProficiency())
                .count();

        List<SkillGapItem> gaps = requirements.stream()
                .filter(req -> levelLookup.apply(req) < req.getMinProficiency())
                .map(req -> toGapItem(req, levelLookup.apply(req), totalWeight, teamScope))
                .sorted(Comparator.comparing(SkillGapItem::mandatory).reversed()
                        .thenComparing(Comparator.comparingDouble(SkillGapItem::potentialScoreGainPercent).reversed()))
                .toList();

        String summary = gaps.isEmpty()
                ? String.format("100%% ready — all %d skill requirements are fully satisfied!", requirements.size())
                : String.format("%.1f%% ready (%d/%d requirements met). Top priority: %s (+%.1f%% score impact).",
                readiness, metCount, requirements.size(),
                gaps.get(0).skill().getName(), gaps.get(0).potentialScoreGainPercent());

        return new SkillGapReport(title, readiness, requirements.size(), metCount, gaps, summary);
    }

    private SkillGapItem toGapItem(ProjectSkillRequirement req, int currentLevel, double totalWeight, boolean teamScope) {
        int target = req.getMinProficiency();
        int gap = Math.max(0, target - currentLevel);
        double currentRatio = scoringStrategy.score(currentLevel, target);
        double potentialGain = totalWeight > 0
                ? Math.round((req.getWeight() * (1.0 - currentRatio) / totalWeight) * 1000.0) / 10.0
                : 0.0;

        String priority;
        if (req.isMandatory()) {
            priority = "CRITICAL";
        } else if (potentialGain >= 15.0 || req.getWeight() >= 3.0) {
            priority = "HIGH";
        } else if (potentialGain >= 7.0) {
            priority = "MEDIUM";
        } else {
            priority = "LOW";
        }

        String action = teamScope
                ? (currentLevel == 0
                ? String.format("Recruit a teammate with %s (Lv %d+)", req.getSkill().getName(), target)
                : String.format("Upskill or recruit %s from Lv %d to Lv %d", req.getSkill().getName(), currentLevel, target))
                : (currentLevel == 0
                ? String.format("Add & practice %s up to Lv %d (+%.1f%% fit)", req.getSkill().getName(), target, potentialGain)
                : String.format("Advance %s from Lv %d to Lv %d (+%.1f%% fit)", req.getSkill().getName(), currentLevel, target, potentialGain));

        return new SkillGapItem(
                req.getSkill(),
                currentLevel,
                target,
                gap,
                req.getWeight(),
                req.isMandatory(),
                potentialGain,
                priority,
                action
        );
    }
}
