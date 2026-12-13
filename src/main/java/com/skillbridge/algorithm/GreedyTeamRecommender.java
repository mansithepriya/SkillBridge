package com.skillbridge.algorithm;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamPickStep;
import com.skillbridge.model.TeamRecommendation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Greedy Set-Cover inspired team formation algorithm.
 * At each step, selects the candidate maximizing marginal weighted skill coverage
 * across the project's remaining skill requirements.
 */
public class GreedyTeamRecommender {

    private final WeightedSkillMatcher matcher;
    private final ScoringStrategy scoringStrategy;

    public GreedyTeamRecommender() {
        this(new WeightedSkillMatcher(), ScoringStrategy.linearCapped());
    }

    public GreedyTeamRecommender(WeightedSkillMatcher matcher, ScoringStrategy scoringStrategy) {
        this.matcher = Objects.requireNonNull(matcher);
        this.scoringStrategy = Objects.requireNonNull(scoringStrategy);
    }

    public TeamRecommendation recommendTeam(Project project, List<Student> candidatePool) {
        Objects.requireNonNull(project, "project must not be null");
        Objects.requireNonNull(candidatePool, "candidatePool must not be null");

        List<ProjectSkillRequirement> requirements = project.getRequirements();
        if (requirements.isEmpty()) {
            return new TeamRecommendation(project, 100.0, 100.0, List.of(), List.of());
        }

        // Seed coverage vector with existing team members' maximum proficiency per required skill.
        Map<Long, Integer> teamSkillLevels = new HashMap<>();
        for (ProjectMember member : project.getMembers()) {
            if (member.getStudent() == null) continue;
            for (ProjectSkillRequirement req : requirements) {
                long skillId = req.getSkill().getId();
                int lvl = member.getStudent().getProficiencyForSkill(skillId);
                teamSkillLevels.merge(skillId, lvl, Math::max);
            }
        }

        double initialCoverage = computeCoveragePercent(requirements, teamSkillLevels);
        double currentCoverage = initialCoverage;

        List<Student> remainingCandidates = candidatePool.stream()
                .filter(s -> !project.hasMember(s.getId()))
                .toList();
        List<Student> mutablePool = new ArrayList<>(remainingCandidates);

        int slots = project.getOpenSlots();
        List<TeamPickStep> steps = new ArrayList<>();

        for (int step = 1; step <= slots && !mutablePool.isEmpty() && currentCoverage < 100.0; step++) {
            Student bestCandidate = null;
            double bestNewCoverage = currentCoverage;
            double bestGain = 0.0;
            double bestIndividualScore = -1.0;

            for (Student candidate : mutablePool) {
                Map<Long, Integer> simulatedLevels = simulateAddition(requirements, teamSkillLevels, candidate);
                double simulatedCoverage = computeCoveragePercent(requirements, simulatedLevels);
                double gain = simulatedCoverage - currentCoverage;
                double individualScore = matcher.evaluate(candidate, project).getWeightedScorePercent();

                if (gain > bestGain + 1e-6
                        || (Math.abs(gain - bestGain) <= 1e-6 && gain > 0.001 && individualScore > bestIndividualScore)) {
                    bestCandidate = candidate;
                    bestNewCoverage = simulatedCoverage;
                    bestGain = gain;
                    bestIndividualScore = individualScore;
                }
            }

            if (bestCandidate == null || bestGain <= 0.001) {
                break;
            }

            List<String> newlyCovered = findNewlyImprovedSkills(requirements, teamSkillLevels, bestCandidate);
            teamSkillLevels = simulateAddition(requirements, teamSkillLevels, bestCandidate);
            currentCoverage = roundOneDecimal(bestNewCoverage);
            double roundedGain = roundOneDecimal(bestGain);
            MatchResult match = matcher.evaluate(bestCandidate, project);

            String rationale = String.format(
                    "Adds +%.1f%% team skill coverage (individual fit %.1f%%) by strengthening: %s",
                    roundedGain,
                    match.getWeightedScorePercent(),
                    newlyCovered.isEmpty() ? "depth" : String.join(", ", newlyCovered)
            );

            steps.add(new TeamPickStep(
                    step,
                    bestCandidate,
                    match.getWeightedScorePercent(),
                    roundedGain,
                    currentCoverage,
                    newlyCovered,
                    rationale
            ));

            mutablePool.remove(bestCandidate);
        }

        Map<Long, Integer> finalLevels = teamSkillLevels;
        List<String> uncovered = requirements.stream()
                .filter(req -> finalLevels.getOrDefault(req.getSkill().getId(), 0) < req.getMinProficiency())
                .map(req -> String.format("%s (best Lv %d / need Lv %d)",
                        req.getSkill().getName(),
                        finalLevels.getOrDefault(req.getSkill().getId(), 0),
                        req.getMinProficiency()))
                .toList();

        return new TeamRecommendation(
                project,
                roundOneDecimal(initialCoverage),
                roundOneDecimal(currentCoverage),
                steps,
                uncovered
        );
    }

    private Map<Long, Integer> simulateAddition(List<ProjectSkillRequirement> requirements,
                                                Map<Long, Integer> currentLevels,
                                                Student candidate) {
        Map<Long, Integer> next = new HashMap<>(currentLevels);
        for (ProjectSkillRequirement req : requirements) {
            long skillId = req.getSkill().getId();
            int candidateLvl = candidate.getProficiencyForSkill(skillId);
            next.merge(skillId, candidateLvl, Math::max);
        }
        return next;
    }

    private double computeCoveragePercent(List<ProjectSkillRequirement> requirements,
                                          Map<Long, Integer> teamLevels) {
        double totalWeight = requirements.stream()
                .mapToDouble(ProjectSkillRequirement::getWeight)
                .sum();
        if (totalWeight <= 0) {
            return 100.0;
        }
        double weightedSatisfaction = requirements.stream()
                .mapToDouble(req -> {
                    int teamLvl = teamLevels.getOrDefault(req.getSkill().getId(), 0);
                    return req.getWeight() * scoringStrategy.score(teamLvl, req.getMinProficiency());
                })
                .sum();
        return (weightedSatisfaction / totalWeight) * 100.0;
    }

    private List<String> findNewlyImprovedSkills(List<ProjectSkillRequirement> requirements,
                                                 Map<Long, Integer> beforeLevels,
                                                 Student candidate) {
        List<String> improved = new ArrayList<>();
        for (ProjectSkillRequirement req : requirements) {
            long skillId = req.getSkill().getId();
            int before = beforeLevels.getOrDefault(skillId, 0);
            int candidateLvl = candidate.getProficiencyForSkill(skillId);
            if (candidateLvl > before && before < req.getMinProficiency()) {
                improved.add(String.format("%s (Lv %d->%d)", req.getSkill().getName(), before, Math.min(candidateLvl, req.getMinProficiency())));
            }
        }
        return improved;
    }

    private double roundOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
