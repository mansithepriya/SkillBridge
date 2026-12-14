package com.skillbridge.service;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.model.BatchInvitationResult;
import com.skillbridge.model.CandidateInvitationState;
import com.skillbridge.model.CandidateInvitationStatus;
import com.skillbridge.model.InvitationBoxView;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.model.TeamPickStep;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvitationAndProjectAuthorizationServiceTest {

    @Test
    void invitationServiceResolvesStatusesBatchInvitesAndFiltersCorrectly() {
        Student owner = new Student(1L, "Aarav", "aarav@edu", "CS", 3, 15, "Lead", "");
        Student meera = new Student(2L, "Meera", "meera@edu", "SE", 4, 12, "QA", "");
        Student rohan = new Student(3L, "Rohan", "rohan@edu", "DS", 3, 18, "ML", "");
        Student priya = new Student(4L, "Priya", "priya@edu", "CS", 4, 14, "UX", "");

        Project project = new Project(10L, owner.getId(), "SkillBridge", "Desc", "EdTech",
                Project.ProjectStatus.OPEN, 4, 8);
        project.setMembers(new ArrayList<>(List.of(
                new ProjectMember(10L, owner, "Lead", LocalDateTime.now()),
                new ProjectMember(10L, priya, "UX", LocalDateTime.now())
        )));

        Map<Long, TeamInvitation> store = new LinkedHashMap<>();
        long[] seq = {1L};

        // Pre-populate: Meera already has PENDING, Rohan previously REJECTED
        TeamInvitation meeraPending = new TeamInvitation();
        meeraPending.setId(seq[0]++);
        meeraPending.setProjectId(10L);
        meeraPending.setProjectTitle("SkillBridge");
        meeraPending.setSenderId(1L);
        meeraPending.setSenderName("Aarav");
        meeraPending.setRecipientId(2L);
        meeraPending.setRecipientName("Meera");
        meeraPending.setProposedRole("QA");
        meeraPending.setMessage("Join QA");
        meeraPending.setStatus(TeamInvitation.InvitationStatus.PENDING);
        meeraPending.setCreatedAt(LocalDateTime.now().minusHours(2));
        store.put(meeraPending.getId(), meeraPending);

        TeamInvitation rohanRejected = new TeamInvitation();
        rohanRejected.setId(seq[0]++);
        rohanRejected.setProjectId(10L);
        rohanRejected.setProjectTitle("SkillBridge");
        rohanRejected.setSenderId(1L);
        rohanRejected.setSenderName("Aarav");
        rohanRejected.setRecipientId(3L);
        rohanRejected.setRecipientName("Rohan");
        rohanRejected.setProposedRole("ML");
        rohanRejected.setMessage("Join ML");
        rohanRejected.setStatus(TeamInvitation.InvitationStatus.REJECTED);
        rohanRejected.setCreatedAt(LocalDateTime.now().minusDays(1));
        store.put(rohanRejected.getId(), rohanRejected);

        InvitationDao dao = new InvitationDao() {
            @Override
            public TeamInvitation create(TeamInvitation inv) {
                inv.setId(seq[0]++);
                inv.setProjectTitle("SkillBridge");
                inv.setSenderName("Aarav");
                inv.setRecipientName(inv.getRecipientId() == 3L ? "Rohan" : "Candidate");
                inv.setStatus(TeamInvitation.InvitationStatus.PENDING);
                inv.setCreatedAt(LocalDateTime.now());
                store.put(inv.getId(), inv);
                return inv;
            }
            @Override public Optional<TeamInvitation> findById(long id) { return Optional.ofNullable(store.get(id)); }
            @Override public List<TeamInvitation> findByRecipient(long id) {
                return store.values().stream().filter(i -> i.getRecipientId() == id).toList();
            }
            @Override public List<TeamInvitation> findBySender(long id) {
                return store.values().stream().filter(i -> i.getSenderId() == id).toList();
            }
            @Override public List<TeamInvitation> findByProject(long id) {
                return store.values().stream().filter(i -> i.getProjectId() == id).toList();
            }
            @Override public boolean hasPendingInvitation(long p, long r) {
                return store.values().stream().anyMatch(i -> i.getProjectId() == p && i.getRecipientId() == r
                        && i.getStatus() == TeamInvitation.InvitationStatus.PENDING);
            }
            @Override public void acceptInvitation(long i, long r) {}
            @Override public void rejectInvitation(long i, long r) {}
            @Override public void cancelInvitation(long i, long s) {}
        };

        InvitationService service = new InvitationService(dao);

        // Status resolution
        Map<Long, CandidateInvitationStatus> statuses = service.resolveCandidateStatuses(project);
        assertEquals(CandidateInvitationState.INVITED, statuses.get(meera.getId()).state());
        assertFalse(service.isEligibleForInvitation(project, meera, statuses));
        assertEquals(CandidateInvitationState.DECLINED, statuses.get(rohan.getId()).state());
        assertTrue(statuses.get(rohan.getId()).reinviteAllowed());
        assertTrue(service.isEligibleForInvitation(project, rohan, statuses));
        assertFalse(service.isEligibleForInvitation(project, priya, statuses));

        // Non-owner cannot send or batch-send
        assertThrows(AuthorizationException.class, () ->
                service.sendInvitation(project, rohan.getId(), meera, "QA", "Hi", 80.0));
        assertThrows(AuthorizationException.class, () ->
                service.sendBatchInvitations(project, rohan.getId(), List.of()));

        // Batch invitation: Meera fails (duplicate pending), Rohan succeeds (reinvite after rejection)
        List<TeamPickStep> picks = List.of(
                new TeamPickStep(1, meera, 90.0, 20.0, 70.0, List.of("Java"), "Strong QA"),
                new TeamPickStep(2, rohan, 85.0, 25.0, 95.0, List.of("ML"), "Covers ML")
        );
        BatchInvitationResult batch = service.sendBatchInvitations(project, owner.getId(), picks);
        assertEquals(1, batch.succeeded().size());
        assertEquals(3L, batch.succeeded().get(0).getRecipientId());
        assertEquals(1, batch.failed().size());
        assertEquals("Meera", batch.failed().get(0).studentName());

        // Sent view summarizes all 3 invites (2 PENDING, 0 ACCEPTED, 1 DECLINED) and sorts PENDING first
        InvitationBoxView sentAll = service.getSentInvitationView(owner.getId(), "All", "");
        assertEquals(3, sentAll.summary().total());
        assertEquals(2, sentAll.summary().pending());
        assertEquals(0, sentAll.summary().accepted());
        assertEquals(1, sentAll.summary().declined());
        assertEquals(TeamInvitation.InvitationStatus.PENDING, sentAll.invitations().get(0).getStatus());
        assertEquals(TeamInvitation.InvitationStatus.PENDING, sentAll.invitations().get(1).getStatus());
        assertEquals(TeamInvitation.InvitationStatus.REJECTED, sentAll.invitations().get(2).getStatus());

        InvitationBoxView filteredDeclined = service.getSentInvitationView(owner.getId(), "Declined", "Rohan");
        assertEquals(1, filteredDeclined.invitations().size());
        assertEquals(3, filteredDeclined.summary().total());

        // Project-level invitation listing enforces ownership
        assertThrows(ResourceNotFoundException.class, () ->
                service.getProjectInvitationsForOwner(null, owner.getId()));
        assertThrows(AuthorizationException.class, () ->
                service.getProjectInvitationsForOwner(project, rohan.getId()));
        assertEquals(3, service.getProjectInvitationsForOwner(project, owner.getId()).size());
    }

    @Test
    void projectServiceThrowsAuthorizationExceptionForNonOwners() {
        Skill java = new Skill(1L, "Java", "Backend", "");
        Project project = new Project(10L, 1L, "Owned Project", "Desc", "CS",
                Project.ProjectStatus.OPEN, 4, 8);

        boolean[] deleted = {false};
        ProjectDao projectDao = new ProjectDao() {
            @Override public Project create(Project p) { return p; }
            @Override public void update(Project p) {}
            @Override public Optional<Project> findById(long id) {
                return id == 10L && !deleted[0] ? Optional.of(project) : Optional.empty();
            }
            @Override public List<Project> findAllWithDetails() { return deleted[0] ? List.of() : List.of(project); }
            @Override public void upsertRequirement(ProjectSkillRequirement r) {}
            @Override public void removeRequirement(long p, long s) {}
            @Override public void addMember(long p, long s, String r) {}
            @Override public void deleteById(long id) { deleted[0] = true; }
        };
        SkillDao skillDao = new SkillDao() {
            @Override public List<Skill> findAll() { return List.of(java); }
            @Override public Optional<Skill> findByName(String n) { return Optional.of(java); }
            @Override public Skill createOrGet(String n, String c, String d) { return java; }
        };

        ProjectService projectService = new ProjectService(projectDao, skillDao);
        long nonOwnerId = 99L;

        assertThrows(AuthorizationException.class, () ->
                projectService.updateProject(project, nonOwnerId, "Hijack", "Desc", "CS",
                        Project.ProjectStatus.OPEN, 4, 8));
        assertThrows(AuthorizationException.class, () ->
                projectService.addOrUpdateRequirement(project, nonOwnerId, "Java", "Backend", 4, 3.0, true));
        assertThrows(AuthorizationException.class, () ->
                projectService.removeRequirement(project, nonOwnerId, 1L));
        assertThrows(AuthorizationException.class, () ->
                projectService.deleteProject(10L, nonOwnerId));
        assertThrows(ResourceNotFoundException.class, () ->
                projectService.deleteProject(999L, 1L));

        projectService.deleteProject(10L, 1L);
        assertTrue(deleted[0]);

        Project teamProject = new Project(11L, 1L, "Team Project", "Desc", "CS",
                Project.ProjectStatus.OPEN, 4, 8);
        Student m1 = new Student(1L, "A", "a@edu", "CS", 3, 10, "Lead", "");
        Student m2 = new Student(2L, "B", "b@edu", "CS", 3, 10, "Dev", "");
        Student m3 = new Student(3L, "C", "c@edu", "CS", 3, 10, "QA", "");
        teamProject.setMembers(List.of(
                new ProjectMember(11L, m1, "Lead", LocalDateTime.now()),
                new ProjectMember(11L, m2, "Dev", LocalDateTime.now()),
                new ProjectMember(11L, m3, "QA", LocalDateTime.now())
        ));
        assertThrows(ValidationException.class, () ->
                projectService.updateProject(teamProject, 1L, "Team Project", "Desc", "CS",
                        Project.ProjectStatus.OPEN, 2, 8));
    }
}
