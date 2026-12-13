package com.skillbridge.algorithm;

import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.SkillGapReport;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillGapAnalyzerTest {

    private final Skill java = new Skill(1, "Java", "Backend", "");
    private final Skill sql = new Skill(2, "MySQL", "Database", "");
    private final Skill docker = new Skill(3, "Docker", "DevOps", "");

    @Test
    void analyzeStudentGapIdentifiesMissingAndPartialSkillsByPriority() {
        Project project = new Project(30, 99, "Cloud Service", "Desc", "Backend",
                Project.ProjectStatus.OPEN, 4, 8);
        project.setRequirements(List.of(
                new ProjectSkillRequirement(30, java, 4, 4.0, false),
                new ProjectSkillRequirement(30, sql, 4, 4.0, true),
                new ProjectSkillRequirement(30, docker, 3, 2.0, false)
        ));

        Student dev = new Student(5, "Dev", "dev@edu", "CS", 2, 12, "Backend", "");
        dev.setSkills(List.of(
                new StudentSkill(5, java, 4, 2.0),  // fully met
                new StudentSkill(5, sql, 2, 0.5)    // partial: 50% of 4.0 -> +20% potential gain, MANDATORY -> CRITICAL
                // docker missing -> +20% potential gain
        ));

        SkillGapAnalyzer analyzer = new SkillGapAnalyzer();
        SkillGapReport report = analyzer.analyzeStudentGap(dev, project);

        // Current readiness: (4.0*1.0 + 4.0*0.5 + 2.0*0.0) / 10.0 = 60.0%
        assertEquals(60.0, report.currentReadinessPercent(), 0.1);
        assertEquals(3, report.totalRequirements());
        assertEquals(1, report.fullyMetCount());
        assertEquals(2, report.gaps().size());
        assertEquals("MySQL", report.gaps().get(0).skill().getName());
        assertEquals("CRITICAL", report.gaps().get(0).priorityLabel());
        assertEquals(20.0, report.gaps().get(0).potentialScoreGainPercent(), 0.1);
    }

    @Test
    void analyzeTeamGapAggregatesCollectiveTeamStrengths() {
        Project project = new Project(31, 1, "Team Project", "Desc", "Data",
                Project.ProjectStatus.OPEN, 4, 8);
        project.setRequirements(List.of(
                new ProjectSkillRequirement(31, java, 4, 5.0, true),
                new ProjectSkillRequirement(31, sql, 4, 5.0, true)
        ));

        Student s1 = new Student(1, "S1", "s1@edu", "CS", 3, 12, "Backend", "");
        s1.setSkills(List.of(new StudentSkill(1, java, 5, 2.0)));

        Student s2 = new Student(2, "S2", "s2@edu", "CS", 3, 12, "DB", "");
        s2.setSkills(List.of(new StudentSkill(2, sql, 4, 2.0)));

        SkillGapAnalyzer analyzer = new SkillGapAnalyzer();
        SkillGapReport teamReport = analyzer.analyzeTeamGap(project, List.of(s1, s2));

        assertEquals(100.0, teamReport.currentReadinessPercent(), 0.1);
        assertTrue(teamReport.gaps().isEmpty());
    }
}
