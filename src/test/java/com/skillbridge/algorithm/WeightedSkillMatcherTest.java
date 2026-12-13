package com.skillbridge.algorithm;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeightedSkillMatcherTest {

    private final Skill java = new Skill(1, "Java", "Backend", "");
    private final Skill mysql = new Skill(2, "MySQL", "Database", "");
    private final Skill javafx = new Skill(3, "JavaFX", "Frontend", "");

    @Test
    void evaluateComputesWeightedScoreAndMandatoryCountAccurately() {
        Project project = new Project(10, 99, "Campus App", "Desc", "EdTech",
                Project.ProjectStatus.OPEN, 4, 8);
        project.setRequirements(List.of(
                new ProjectSkillRequirement(10, java, 4, 4.0, true),
                new ProjectSkillRequirement(10, mysql, 4, 2.0, false),
                new ProjectSkillRequirement(10, javafx, 3, 2.0, false)
        ));

        Student alice = new Student(1, "Alice", "alice@edu", "CS", 3, 15, "Backend", "");
        alice.setSkills(List.of(
                new StudentSkill(1, java, 5, 2.0),  // ratio 1.0 -> 4.0
                new StudentSkill(1, mysql, 2, 1.0)  // ratio 0.5 -> 1.0
                // javafx missing -> 0.0
        ));

        WeightedSkillMatcher matcher = new WeightedSkillMatcher();
        MatchResult result = matcher.evaluate(alice, project);

        // (4.0*1.0 + 2.0*0.5 + 2.0*0.0) / 8.0 * 100 = 5.0 / 8.0 * 100 = 62.5%
        assertEquals(62.5, result.getWeightedScorePercent(), 0.01);
        assertEquals(1, result.getMandatoryMet());
        assertEquals(1, result.getMandatoryTotal());
        assertTrue(result.allMandatoryMet());
        assertTrue(result.getExplanationSummary().contains("62.5%"));
        assertTrue(result.getMissingSkillsText().contains("JavaFX"));
    }

    @Test
    void rankCandidatesPrioritizesMandatoryComplianceOverRawScore() {
        Project project = new Project(11, 99, "Core Backend", "Desc", "Systems",
                Project.ProjectStatus.OPEN, 3, 6);
        project.setRequirements(List.of(
                new ProjectSkillRequirement(11, java, 4, 2.0, true),
                new ProjectSkillRequirement(11, mysql, 4, 4.0, false),
                new ProjectSkillRequirement(11, javafx, 4, 4.0, false)
        ));

        // Bob lacks mandatory Java, even though he has 80% weighted score
        Student bob = new Student(2, "Bob", "bob@edu", "CS", 3, 20, "Frontend", "");
        bob.setSkills(List.of(
                new StudentSkill(2, mysql, 4, 2.0),
                new StudentSkill(2, javafx, 4, 2.0)
        ));

        // Carol meets mandatory Java (20% weighted score), so she ranks ahead of Bob
        Student carol = new Student(3, "Carol", "carol@edu", "CS", 3, 10, "Backend", "");
        carol.setSkills(List.of(
                new StudentSkill(3, java, 4, 2.0)
        ));

        WeightedSkillMatcher matcher = new WeightedSkillMatcher();
        List<MatchResult> ranked = matcher.rankCandidates(project, List.of(bob, carol), null);

        assertEquals(2, ranked.size());
        assertEquals("Carol", ranked.get(0).getStudent().getFullName());
        assertTrue(ranked.get(0).allMandatoryMet());
        assertFalse(ranked.get(1).allMandatoryMet());
    }
}
