package com.skillbridge.service;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.SkillGapReport;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.model.TeamRecommendation;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MatchingServiceAuthorizationTest {

    @Test
    void ownerScopedMatchingMethodsEnforceProjectExistenceAndOwnership() {
        Skill java = new Skill(1L, "Java", "Backend", "");
        Skill react = new Skill(2L, "React", "Frontend", "");

        Student owner = new Student(1L, "Alice", "alice@edu", "CS", 3, 15, "Lead", "");
        owner.setSkills(List.of(new StudentSkill(1L, java, 5, 3.0)));

        Student candidate = new Student(2L, "Bob", "bob@edu", "SE", 4, 14, "Frontend", "");
        candidate.setSkills(List.of(new StudentSkill(2L, react, 4, 2.0)));

        Project project = new Project(10L, 1L, "SkillBridge", "Desc", "EdTech",
                Project.ProjectStatus.OPEN, 3, 8);
        project.setMembers(List.of(new ProjectMember(10L, owner, "Project Lead", LocalDateTime.now())));
        project.setRequirements(List.of(
                new ProjectSkillRequirement(10L, java, 4, 5.0, true),
                new ProjectSkillRequirement(10L, react, 4, 5.0, true)
        ));

        MatchingService matchingService = new MatchingService();
        List<Student> pool = List.of(owner, candidate);

        assertThrows(ResourceNotFoundException.class,
                () -> matchingService.rankCandidatesForOwner(null, 1L, pool, true));
        assertThrows(ResourceNotFoundException.class,
                () -> matchingService.recommendOptimalTeamForOwner(null, 1L, pool));
        assertThrows(ResourceNotFoundException.class,
                () -> matchingService.analyzeProjectTeamGapForOwner(null, 1L));

        assertThrows(AuthorizationException.class,
                () -> matchingService.rankCandidatesForOwner(project, 2L, pool, true));
        assertThrows(AuthorizationException.class,
                () -> matchingService.recommendOptimalTeamForOwner(project, 2L, pool));
        assertThrows(AuthorizationException.class,
                () -> matchingService.analyzeProjectTeamGapForOwner(project, 2L));

        List<MatchResult> ranked = matchingService.rankCandidatesForOwner(project, 1L, pool, true);
        assertEquals(1, ranked.size());
        assertEquals(50.0, ranked.get(0).getWeightedScorePercent());

        TeamRecommendation rec = matchingService.recommendOptimalTeamForOwner(project, 1L, pool);
        assertEquals(50.0, rec.initialTeamCoveragePercent());
        assertEquals(100.0, rec.finalTeamCoveragePercent());
        assertEquals(1, rec.steps().size());

        SkillGapReport gap = matchingService.analyzeProjectTeamGapForOwner(project, 1L);
        assertEquals(50.0, gap.currentReadinessPercent());
        assertEquals(1, gap.gaps().size());
        assertEquals("React", gap.gaps().get(0).skill().getName());
    }
}
