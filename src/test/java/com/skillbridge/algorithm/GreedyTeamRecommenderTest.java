package com.skillbridge.algorithm;

import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.model.TeamRecommendation;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GreedyTeamRecommenderTest {

    private final Skill java = new Skill(1, "Java", "Backend", "");
    private final Skill python = new Skill(2, "Python", "AI", "");
    private final Skill react = new Skill(3, "React", "Frontend", "");
    private final Skill docker = new Skill(4, "Docker", "DevOps", "");

    @Test
    void recommendTeamPicksComplementarySkillsInsteadOfRedundantOverlap() {
        Student owner = new Student(1, "Owner", "owner@edu", "CS", 4, 15, "Lead", "");
        owner.setSkills(List.of(new StudentSkill(1, java, 5, 3.0)));

        Project project = new Project(20, 1, "Full-Stack AI", "Desc", "AI",
                Project.ProjectStatus.OPEN, 3, 8);
        project.setMembers(List.of(new ProjectMember(20, owner, "Project Lead", LocalDateTime.now())));
        project.setRequirements(List.of(
                new ProjectSkillRequirement(20, java, 4, 3.0, true),
                new ProjectSkillRequirement(20, python, 4, 3.0, true),
                new ProjectSkillRequirement(20, react, 4, 2.0, false),
                new ProjectSkillRequirement(20, docker, 4, 2.0, false)
        ));

        // Duplicate Java specialist (offers 0 marginal gain since Owner already covers Java 5/5)
        Student javaClone = new Student(2, "Java Clone", "j@edu", "CS", 3, 15, "Backend", "");
        javaClone.setSkills(List.of(new StudentSkill(2, java, 5, 2.0)));

        // AI specialist covering Python
        Student mlDev = new Student(3, "ML Dev", "ml@edu", "DS", 3, 15, "ML", "");
        mlDev.setSkills(List.of(new StudentSkill(3, python, 4, 2.0)));

        // Frontend + DevOps specialist covering React & Docker
        Student fullStack = new Student(4, "WebOps Dev", "w@edu", "SE", 3, 15, "Frontend", "");
        fullStack.setSkills(List.of(
                new StudentSkill(4, react, 4, 2.0),
                new StudentSkill(4, docker, 4, 2.0)
        ));

        GreedyTeamRecommender recommender = new GreedyTeamRecommender();
        TeamRecommendation rec = recommender.recommendTeam(project, List.of(javaClone, mlDev, fullStack));

        // Owner covers 3/10 = 30%. Adding WebOps Dev gives +40% (React+Docker), then ML Dev gives +30% (Python) -> 100%!
        assertEquals(30.0, rec.initialTeamCoveragePercent(), 0.1);
        assertEquals(100.0, rec.finalTeamCoveragePercent(), 0.1);
        assertEquals(2, rec.steps().size());
        assertEquals("WebOps Dev", rec.steps().get(0).selectedStudent().getFullName());
        assertEquals("ML Dev", rec.steps().get(1).selectedStudent().getFullName());
        assertTrue(rec.remainingUncoveredSkills().isEmpty());
    }
}
