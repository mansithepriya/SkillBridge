package com.skillbridge.service;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.DashboardSummary;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.model.TeamInvitation;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DashboardServiceTest {

    @Test
    void getDashboardSummaryAggregatesSkillsProjectsMatchesAndPendingInvites() {
        Skill java = new Skill(1L, "Java", "Backend", "");
        Skill python = new Skill(2L, "Python", "AI", "");

        Student aarav = new Student(1L, "Aarav", "aarav@edu", "CS", 3, 15, "Backend", "");
        aarav.setSkills(List.of(new StudentSkill(1L, java, 5, 2.0)));

        Student rohan = new Student(2L, "Rohan", "rohan@edu", "DS", 3, 16, "ML", "");

        // Project 1: Aarav is already a member -> counts in activeProjectCount, excluded from discoverable
        Project joinedProj = new Project(10L, 2L, "Already Joined", "Desc", "Backend",
                Project.ProjectStatus.OPEN, 4, 8);
        joinedProj.setMembers(List.of(new ProjectMember(10L, aarav, "Backend", LocalDateTime.now())));

        // Project 2: Open and Aarav is NOT a member, requires Java (100% match)
        Project openMatch = new Project(11L, 2L, "Java Platform", "Desc", "Backend",
                Project.ProjectStatus.OPEN, 4, 8);
        openMatch.setRequirements(List.of(new ProjectSkillRequirement(11L, java, 4, 5.0, true)));

        // Project 3: Open and Aarav is NOT a member, requires Python (0% match)
        Project openLow = new Project(12L, 2L, "Python ML", "Desc", "AI",
                Project.ProjectStatus.OPEN, 4, 8);
        openLow.setRequirements(List.of(new ProjectSkillRequirement(12L, python, 4, 5.0, true)));

        // Project 4: IN_PROGRESS -> excluded from discoverable recommendations
        Project closedProj = new Project(13L, 2L, "In Progress App", "Desc", "Web",
                Project.ProjectStatus.IN_PROGRESS, 4, 8);

        TeamInvitation pendingInv = new TeamInvitation();
        pendingInv.setId(100L);
        pendingInv.setRecipientId(1L);
        pendingInv.setStatus(TeamInvitation.InvitationStatus.PENDING);

        TeamInvitation acceptedInv = new TeamInvitation();
        acceptedInv.setId(101L);
        acceptedInv.setRecipientId(1L);
        acceptedInv.setStatus(TeamInvitation.InvitationStatus.ACCEPTED);

        StudentDao studentDao = new StudentDao() {
            @Override public Student create(Student s) { return s; }
            @Override public void updateProfile(Student s) {}
            @Override public Optional<Student> findById(long id) { return id == 1L ? Optional.of(aarav) : Optional.empty(); }
            @Override public Optional<Student> findByEmail(String e) { return Optional.empty(); }
            @Override public List<Student> findAllWithSkills() { return List.of(aarav, rohan); }
            @Override public List<StudentSkill> findSkillsForStudent(long id) { return aarav.getSkills(); }
            @Override public void upsertStudentSkill(long s, long k, int l, double y) {}
            @Override public void removeStudentSkill(long s, long k) {}
        };
        SkillDao skillDao = new SkillDao() {
            @Override public List<Skill> findAll() { return List.of(java, python); }
            @Override public Optional<Skill> findByName(String n) { return Optional.empty(); }
            @Override public Skill createOrGet(String n, String c, String d) { return java; }
        };
        ProjectDao projectDao = new ProjectDao() {
            @Override public Project create(Project p) { return p; }
            @Override public void update(Project p) {}
            @Override public Optional<Project> findById(long id) { return Optional.empty(); }
            @Override public List<Project> findAllWithDetails() { return List.of(joinedProj, openMatch, openLow, closedProj); }
            @Override public void upsertRequirement(ProjectSkillRequirement r) {}
            @Override public void removeRequirement(long p, long s) {}
            @Override public void addMember(long p, long s, String r) {}
        };
        InvitationDao invitationDao = new InvitationDao() {
            @Override public TeamInvitation create(TeamInvitation i) { return i; }
            @Override public Optional<TeamInvitation> findById(long id) { return Optional.empty(); }
            @Override public List<TeamInvitation> findByRecipient(long id) { return List.of(pendingInv, acceptedInv); }
            @Override public List<TeamInvitation> findBySender(long id) { return List.of(); }
            @Override public List<TeamInvitation> findByProject(long id) { return List.of(); }
            @Override public boolean hasPendingInvitation(long p, long r) { return false; }
            @Override public void acceptInvitation(long i, long r) {}
            @Override public void rejectInvitation(long i, long r) {}
            @Override public void cancelInvitation(long i, long s) {}
        };

        DashboardService dashboardService = new DashboardService(
                new StudentService(studentDao, skillDao),
                new ProjectService(projectDao, skillDao),
                new MatchingService(),
                new InvitationService(invitationDao)
        );

        DashboardSummary summary = dashboardService.getDashboardSummary(1L);
        assertEquals(1, summary.skillCount());
        assertEquals(1, summary.activeProjectCount());
        assertEquals(1, summary.pendingInvitationCount());
        assertEquals(100.0, summary.bestProjectFitPercent(), 0.01);
        assertEquals(2, summary.recommendedOpenProjects().size());
        assertEquals("Java Platform", summary.recommendedOpenProjects().get(0).getProject().getTitle());

        assertThrows(ResourceNotFoundException.class, () -> dashboardService.getDashboardSummary(999L));
    }
}
