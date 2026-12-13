package com.skillbridge.algorithm;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.SkillMatchDetail;
import com.skillbridge.model.Student;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Computes weighted skill match scores between students and projects,
 * generating transparent explanations and functional Stream-based rankings.
 */
public class WeightedSkillMatcher {

    private final ScoringStrategy scoringStrategy;

    public WeightedSkillMatcher() {
        this(ScoringStrategy.linearCapped());
    }

    public WeightedSkillMatcher(ScoringStrategy scoringStrategy) {
        this.scoringStrategy = Objects.requireNonNull(scoringStrategy, "scoringStrategy must not be null");
    }

    public MatchResult evaluate(Student student, Project project) {
        Objects.requireNonNull(student, "student must not be null");
        Objects.requireNonNull(project, "project must not be null");

        List<ProjectSkillRequirement> requirements = project.getRequirements();
        if (requirements.isEmpty()) {
            return new MatchResult(
                    student, project, 100.0, 0, 0, List.of(),
                    "Project has no explicit skill requirements yet (default 100% open fit)."
            );
        }

        List<SkillMatchDetail> details = requirements.stream()
                .map(req -> evaluateSingleRequirement(student, req))
                .sorted(Comparator.comparing(SkillMatchDetail::mandatory).reversed()
                        .thenComparing(Comparator.comparingDouble(SkillMatchDetail::weight).reversed()))
                .toList();

        double totalWeight = requirements.stream()
                .mapToDouble(ProjectSkillRequirement::getWeight)
                .sum();

        double weightedSum = details.stream()
                .mapToDouble(SkillMatchDetail::weightedContribution)
                .sum();

        double scorePercent = totalWeight > 0 ? (weightedSum / totalWeight) * 100.0 : 0.0;
        scorePercent = Math.round(scorePercent * 10.0) / 10.0;

        int mandatoryTotal = (int) requirements.stream()
                .filter(ProjectSkillRequirement::isMandatory)
                .count();

        int mandatoryMet = (int) details.stream()
                .filter(d -> d.mandatory() && d.studentLevel() >= d.requiredLevel())
                .count();

        String explanation = buildExplanation(student, scorePercent, mandatoryMet, mandatoryTotal, details);

        return new MatchResult(student, project, scorePercent, mandatoryMet, mandatoryTotal, details, explanation);
    }

    private SkillMatchDetail evaluateSingleRequirement(Student student, ProjectSkillRequirement req) {
        int actual = student.getProficiencyForSkill(req.getSkill().getId());
        int required = req.getMinProficiency();
        double ratio = scoringStrategy.score(actual, required);
        double contribution = req.getWeight() * ratio;
        return new SkillMatchDetail(
                req.getSkill(),
                actual,
                required,
                req.getWeight(),
                req.isMandatory(),
                ratio,
                contribution
        );
    }

    /**
     * Ranks eligible candidates for a project using Streams and a multi-stage Comparator:
     * 1. All mandatory skills satisfied first
     * 2. Higher weighted match percentage
     * 3. Higher proficiency surplus across matched skills
     * 4. Higher weekly availability hours
     */
    public List<MatchResult> rankCandidates(Project project, List<Student> candidates,
                                            Predicate<Student> eligibilityFilter) {
        Predicate<Student> filter = eligibilityFilter != null
                ? eligibilityFilter
                : s -> !project.hasMember(s.getId());

        Comparator<MatchResult> rankingComparator = Comparator
                .comparing(MatchResult::allMandatoryMet).reversed()
                .thenComparing(Comparator.comparingDouble(MatchResult::getWeightedScorePercent).reversed())
                .thenComparing(Comparator.comparingInt(this::computeSurplusPoints).reversed())
                .thenComparing(Comparator.comparingInt((MatchResult r) -> r.getStudent().getAvailabilityHours()).reversed())
                .thenComparing(r -> r.getStudent().getFullName(), String.CASE_INSENSITIVE_ORDER);

        return candidates.stream()
                .filter(filter)
                .map(student -> evaluate(student, project))
                .sorted(rankingComparator)
                .toList();
    }

    /**
     * Ranks projects for a given student ordered by best weighted fit.
     */
    public List<MatchResult> rankProjectsForStudent(Student student, List<Project> projects) {
        return projects.stream()
                .map(project -> evaluate(student, project))
                .sorted(Comparator.comparingDouble(MatchResult::getWeightedScorePercent).reversed()
                        .thenComparing(MatchResult::allMandatoryMet, Comparator.reverseOrder())
                        .thenComparing(r -> r.getProject().getTitle(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private int computeSurplusPoints(MatchResult result) {
        return result.getDetails().stream()
                .mapToInt(d -> Math.max(0, d.studentLevel() - d.requiredLevel()))
                .sum();
    }

    private String buildExplanation(Student student, double scorePercent, int mandatoryMet,
                                    int mandatoryTotal, List<SkillMatchDetail> details) {
        long strongMatches = details.stream().filter(d -> d.studentLevel() >= d.requiredLevel()).count();
        long partialMatches = details.stream().filter(d -> d.studentLevel() > 0 && d.studentLevel() < d.requiredLevel()).count();
        long missingCount = details.stream().filter(d -> d.studentLevel() <= 0).count();

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%.1f%% weighted fit", scorePercent));
        if (mandatoryTotal > 0) {
            sb.append(String.format(" | Mandatory: %d/%d met", mandatoryMet, mandatoryTotal));
        }
        sb.append(String.format(" | Skills: %d met, %d partial, %d missing", strongMatches, partialMatches, missingCount));
        sb.append(String.format(" | %d hrs/wk (%s)", student.getAvailabilityHours(), student.getPreferredRole()));
        return sb.toString();
    }
}
