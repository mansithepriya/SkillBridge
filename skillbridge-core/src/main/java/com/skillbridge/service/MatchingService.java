package com.skillbridge.service;

import com.skillbridge.algorithm.GreedyTeamRecommender;
import com.skillbridge.algorithm.SkillGapAnalyzer;
import com.skillbridge.algorithm.WeightedSkillMatcher;
import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.SkillGapReport;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamRecommendation;

import java.util.List;

/**
 * Facade over weighted matching, candidate ranking, greedy team formation, and skill gap analysis.
 */
public class MatchingService {

    private final WeightedSkillMatcher matcher;
    private final GreedyTeamRecommender teamRecommender;
    private final SkillGapAnalyzer gapAnalyzer;

    public MatchingService() {
        this.matcher = new WeightedSkillMatcher();
        this.teamRecommender = new GreedyTeamRecommender(this.matcher, com.skillbridge.algorithm.ScoringStrategy.linearCapped());
        this.gapAnalyzer = new SkillGapAnalyzer();
    }

    public MatchResult evaluateStudentForProject(Student student, Project project) {
        return matcher.evaluate(student, project);
    }

    public List<MatchResult> rankProjectsForStudent(Student student, List<Project> projects) {
        return matcher.rankProjectsForStudent(student, projects);
    }

    public List<MatchResult> rankCandidatesForProject(Project project, List<Student> allStudents) {
        return matcher.rankCandidates(project, allStudents, s -> !project.hasMember(s.getId()));
    }

    public List<MatchResult> rankAllNonOwnerCandidates(Project project, List<Student> allStudents) {
        return matcher.rankCandidates(project, allStudents, s -> s.getId() != project.getOwnerId());
    }

    public TeamRecommendation recommendOptimalTeam(Project project, List<Student> allStudents) {
        return teamRecommender.recommendTeam(project, allStudents);
    }

    public SkillGapReport analyzeStudentSkillGap(Student student, Project project) {
        return gapAnalyzer.analyzeStudentGap(student, project);
    }

    public SkillGapReport analyzeProjectTeamGap(Project project) {
        List<Student> members = project.getMembers().stream()
                .map(ProjectMember::getStudent)
                .toList();
        return gapAnalyzer.analyzeTeamGap(project, members);
    }

    public List<MatchResult> rankCandidatesForOwner(Project project, long actingStudentId,
                                                    List<Student> allStudents, boolean includeMembers) {
        requireProjectOwner(project, actingStudentId);
        return includeMembers
                ? rankAllNonOwnerCandidates(project, allStudents)
                : rankCandidatesForProject(project, allStudents);
    }

    public TeamRecommendation recommendOptimalTeamForOwner(Project project, long actingStudentId,
                                                           List<Student> allStudents) {
        requireProjectOwner(project, actingStudentId);
        return recommendOptimalTeam(project, allStudents);
    }

    public SkillGapReport analyzeProjectTeamGapForOwner(Project project, long actingStudentId) {
        requireProjectOwner(project, actingStudentId);
        return analyzeProjectTeamGap(project);
    }

    private static void requireProjectOwner(Project project, long actingStudentId) {
        if (project == null) {
            throw new ResourceNotFoundException("Project not found.");
        }
        if (project.getOwnerId() != actingStudentId) {
            throw new AuthorizationException(
                    "Only the project owner can access project matching and team recommendations.");
        }
    }
}
