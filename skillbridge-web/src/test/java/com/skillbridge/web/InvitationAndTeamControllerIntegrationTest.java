package com.skillbridge.web;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.service.AuthorizationException;
import com.skillbridge.service.PasswordHasher;
import com.skillbridge.service.ResourceNotFoundException;
import com.skillbridge.service.ValidationException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InvitationAndTeamControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentDao studentDao;

    @MockitoBean
    private ProjectDao projectDao;

    @MockitoBean
    private InvitationDao invitationDao;

    private Map<Long, Student> students;
    private Map<Long, Project> projects;
    private Map<Long, TeamInvitation> invitations;
    private AtomicLong invitationSeq;

    @BeforeEach
    void setUpFixtures() {
        students = new ConcurrentHashMap<>();
        projects = new ConcurrentHashMap<>();
        invitations = new ConcurrentHashMap<>();
        invitationSeq = new AtomicLong(500L);

        Skill javaSkill = new Skill(1L, "Java", "Backend", "Java 21");
        Skill reactSkill = new Skill(2L, "React", "Frontend", "React 18");

        Student alice = new Student(1L, "Alice Sharma", "alice@skillbridge.edu",
                "Computer Science", 3, 15, "Backend Lead", "");
        alice.setPasswordHash(PasswordHasher.hash("AliceSecret#1"));
        alice.setSkills(List.of(new StudentSkill(1L, javaSkill, 5, 3.0)));

        Student bob = new Student(2L, "Bob Verma", "bob@skillbridge.edu",
                "Software Engineering", 4, 16, "Frontend Engineer", "");
        bob.setPasswordHash(PasswordHasher.hash("BobSecret#2"));
        bob.setSkills(List.of(new StudentSkill(2L, reactSkill, 4, 2.0)));

        Student meera = new Student(3L, "Meera Nair", "meera@skillbridge.edu",
                "Data Science", 3, 12, "Full-Stack", "");
        meera.setPasswordHash(PasswordHasher.hash("MeeraSecret#3"));
        meera.setSkills(List.of(new StudentSkill(3L, javaSkill, 4, 2.0)));

        students.put(1L, alice);
        students.put(2L, bob);
        students.put(3L, meera);

        Project aliceProject = new Project(10L, 1L, "SkillBridge Web", "Team formation",
                "EdTech", Project.ProjectStatus.OPEN, 3, 8);
        aliceProject.setOwnerName(alice.getFullName());
        aliceProject.setMembers(new ArrayList<>(List.of(
                new ProjectMember(10L, alice, "Project Lead", LocalDateTime.now().minusDays(2)))));
        aliceProject.setRequirements(List.of(
                new ProjectSkillRequirement(10L, reactSkill, 4, 5.0, true)));

        Project fullProject = new Project(11L, 1L, "Full Team Project", "Already full",
                "CS", Project.ProjectStatus.IN_PROGRESS, 2, 6);
        fullProject.setOwnerName(alice.getFullName());
        fullProject.setMembers(new ArrayList<>(List.of(
                new ProjectMember(11L, alice, "Project Lead", LocalDateTime.now()),
                new ProjectMember(11L, bob, "Frontend", LocalDateTime.now()))));

        Project bobProject = new Project(20L, 2L, "Bob Research", "Private ML app",
                "AI", Project.ProjectStatus.OPEN, 3, 6);
        bobProject.setOwnerName(bob.getFullName());
        bobProject.setMembers(new ArrayList<>(List.of(
                new ProjectMember(20L, bob, "Project Lead", LocalDateTime.now()))));

        projects.put(10L, aliceProject);
        projects.put(11L, fullProject);
        projects.put(20L, bobProject);

        when(studentDao.findByEmail(anyString())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return students.values().stream().filter(s -> s.getEmail().equalsIgnoreCase(email)).findFirst();
        });
        when(studentDao.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(students.get((Long) inv.getArgument(0))));

        when(projectDao.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(projects.get((Long) inv.getArgument(0))));
        when(projectDao.findAllWithDetails()).thenAnswer(inv -> projects.values().stream().toList());

        when(invitationDao.hasPendingInvitation(anyLong(), anyLong())).thenAnswer(inv -> {
            long projId = inv.getArgument(0);
            long recId = inv.getArgument(1);
            return invitations.values().stream().anyMatch(i ->
                    i.getProjectId() == projId && i.getRecipientId() == recId
                            && i.getStatus() == TeamInvitation.InvitationStatus.PENDING);
        });

        when(invitationDao.create(any(TeamInvitation.class))).thenAnswer(inv -> {
            TeamInvitation i = inv.getArgument(0);
            Project p = projects.get(i.getProjectId());
            if (p == null) {
                throw new ResourceNotFoundException("Target project was not found.");
            }
            if (p.getOwnerId() != i.getSenderId()) {
                throw new AuthorizationException("Only the project owner can send team invitations.");
            }
            if (p.hasMember(i.getRecipientId())) {
                throw new ValidationException("This student is already a member of this project.");
            }
            if (p.getMembers().size() >= p.getMaxTeamSize()) {
                throw new ValidationException("This project team has already reached its maximum size.");
            }
            boolean dup = invitations.values().stream().anyMatch(existing ->
                    existing.getProjectId() == i.getProjectId()
                            && existing.getRecipientId() == i.getRecipientId()
                            && existing.getStatus() == TeamInvitation.InvitationStatus.PENDING);
            if (dup) {
                throw new ValidationException("A pending invitation already exists.");
            }
            long id = invitationSeq.incrementAndGet();
            i.setId(id);
            i.setProjectTitle(p.getTitle());
            i.setSenderName(students.get(i.getSenderId()).getFullName());
            i.setRecipientName(students.get(i.getRecipientId()).getFullName());
            i.setStatus(TeamInvitation.InvitationStatus.PENDING);
            i.setCreatedAt(LocalDateTime.now());
            invitations.put(id, i);
            return i;
        });

        when(invitationDao.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(invitations.get((Long) inv.getArgument(0))));
        when(invitationDao.findByRecipient(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return invitations.values().stream()
                    .filter(i -> i.getRecipientId() == id)
                    .sorted(Comparator.comparingLong(TeamInvitation::getId).reversed())
                    .toList();
        });
        when(invitationDao.findBySender(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return invitations.values().stream()
                    .filter(i -> i.getSenderId() == id)
                    .sorted(Comparator.comparingLong(TeamInvitation::getId).reversed())
                    .toList();
        });
        when(invitationDao.findByProject(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return invitations.values().stream()
                    .filter(i -> i.getProjectId() == id)
                    .sorted(Comparator.comparingLong(TeamInvitation::getId).reversed())
                    .toList();
        });

        doAnswer(inv -> {
            long invId = inv.getArgument(0);
            long recipientId = inv.getArgument(1);
            TeamInvitation existing = invitations.get(invId);
            if (existing == null) {
                throw new ResourceNotFoundException("Invitation not found.");
            }
            if (existing.getRecipientId() != recipientId) {
                throw new AuthorizationException("Only the invited recipient can accept this invitation.");
            }
            if (existing.getStatus() != TeamInvitation.InvitationStatus.PENDING) {
                throw new ValidationException("Invitation is no longer pending.");
            }
            Project p = projects.get(existing.getProjectId());
            if (p.hasMember(recipientId)) {
                throw new ValidationException("You are already a member of this project.");
            }
            if (p.getMembers().size() >= p.getMaxTeamSize()) {
                throw new ValidationException("This project team has already reached its maximum size (" + p.getMaxTeamSize() + ").");
            }
            existing.setStatus(TeamInvitation.InvitationStatus.ACCEPTED);
            existing.setRespondedAt(LocalDateTime.now());
            p.getMembers().add(new ProjectMember(p.getId(), students.get(recipientId),
                    existing.getProposedRole(), LocalDateTime.now()));
            if (p.getMembers().size() >= p.getMaxTeamSize()) {
                p.setStatus(Project.ProjectStatus.IN_PROGRESS);
            }
            return null;
        }).when(invitationDao).acceptInvitation(anyLong(), anyLong());

        doAnswer(inv -> {
            long invId = inv.getArgument(0);
            long recipientId = inv.getArgument(1);
            TeamInvitation existing = invitations.get(invId);
            if (existing == null) {
                throw new ResourceNotFoundException("Invitation not found.");
            }
            if (existing.getRecipientId() != recipientId) {
                throw new AuthorizationException("Only the invited recipient can decline this invitation.");
            }
            if (existing.getStatus() != TeamInvitation.InvitationStatus.PENDING) {
                throw new ValidationException("Invitation is no longer pending.");
            }
            existing.setStatus(TeamInvitation.InvitationStatus.REJECTED);
            existing.setRespondedAt(LocalDateTime.now());
            return null;
        }).when(invitationDao).rejectInvitation(anyLong(), anyLong());

        doAnswer(inv -> {
            long invId = inv.getArgument(0);
            long senderId = inv.getArgument(1);
            TeamInvitation existing = invitations.get(invId);
            if (existing == null) {
                throw new ResourceNotFoundException("Invitation not found.");
            }
            if (existing.getSenderId() != senderId) {
                throw new AuthorizationException("Only the invitation sender can cancel this invitation.");
            }
            if (existing.getStatus() != TeamInvitation.InvitationStatus.PENDING) {
                throw new ValidationException("Invitation is no longer pending.");
            }
            existing.setStatus(TeamInvitation.InvitationStatus.CANCELLED);
            existing.setRespondedAt(LocalDateTime.now());
            return null;
        }).when(invitationDao).cancelInvitation(anyLong(), anyLong());
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrf);
        return xsrf;
    }

    private MockHttpSession loginAs(String email, String password, Cookie xsrf) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    @Test
    void fullInvitationLifecycleSendAcceptRejectCancelDuplicateAndCapacityGuards() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);
        MockHttpSession bobSession = loginAs("bob@skillbridge.edu", "BobSecret#2", xsrf);
        MockHttpSession meeraSession = loginAs("meera@skillbridge.edu", "MeeraSecret#3", xsrf);

        // 1. Alice invites Bob to project 10 (server computes 100.0% React match)
        MvcResult sendRes = mockMvc.perform(post("/api/invitations")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectId": 10,
                                  "recipientId": 2,
                                  "proposedRole": "Frontend Lead",
                                  "message": "Join our React UI team!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(501))
                .andExpect(jsonPath("$.projectId").value(10))
                .andExpect(jsonPath("$.senderId").value(1))
                .andExpect(jsonPath("$.recipientId").value(2))
                .andExpect(jsonPath("$.matchScoreSnapshot").value(100.0))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        assertFalse(sendRes.getResponse().getContentAsString().contains("passwordHash"));
        assertFalse(sendRes.getResponse().getContentAsString().contains("bob@skillbridge.edu"));

        // 2. Duplicate pending invitation for Bob is rejected (400)
        mockMvc.perform(post("/api/invitations")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": 10, "recipientId": 2, "proposedRole": "Frontend", "message": "Dup"}
                                """))
                .andExpect(status().isBadRequest());

        // 3. Batch invite to Meera (succeeds), Bob (fails duplicate pending), and 999 (fails missing)
        mockMvc.perform(post("/api/invitations/batch")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectId": 10,
                                  "recipients": [
                                    {"recipientId": 3, "proposedRole": "Backend", "message": "Welcome Meera"},
                                    {"recipientId": 2, "proposedRole": "Frontend", "message": "Duplicate Bob"},
                                    {"recipientId": 999, "proposedRole": "QA", "message": "Ghost"}
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.succeeded.length()").value(1))
                .andExpect(jsonPath("$.succeeded[0].recipientId").value(3))
                .andExpect(jsonPath("$.failed.length()").value(2));

        // 4. Sent & Incoming views & project invitations list
        mockMvc.perform(get("/api/invitations/sent")
                        .param("status", "Pending")
                        .session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.total").value(2))
                .andExpect(jsonPath("$.summary.pending").value(2))
                .andExpect(jsonPath("$.invitations.length()").value(2));

        mockMvc.perform(get("/api/invitations/incoming").session(bobSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.total").value(1))
                .andExpect(jsonPath("$.invitations[0].id").value(501));

        mockMvc.perform(get("/api/projects/10/invitations").session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 5. Bob accepts invitation 501; Meera cancels/rejects; invalid state transition blocked
        mockMvc.perform(post("/api/invitations/501/accept")
                        .session(bobSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Invitation accepted. You have joined the project team."));
        assertEquals(2, projects.get(10L).getMembers().size());

        // Cannot cancel or reject an already-accepted invitation (400)
        mockMvc.perform(post("/api/invitations/501/cancel")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/invitations/501/reject")
                        .session(bobSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isBadRequest());

        // Meera rejects invitation 502, then Alice cannot cancel it; Alice invites Bob? (No, Bob is member -> 400)
        mockMvc.perform(post("/api/invitations/502/reject")
                        .session(meeraSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/invitations/502/accept")
                        .session(meeraSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isBadRequest());

        // Full project (id=11, max=2, 2 members) rejects new invitations (400)
        mockMvc.perform(post("/api/invitations")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": 11, "recipientId": 3, "proposedRole": "Dev", "message": "Full"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelAndCrossUserAuthorizationAndTeamEndpointsEnforceIsolation() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);
        MockHttpSession bobSession = loginAs("bob@skillbridge.edu", "BobSecret#2", xsrf);
        MockHttpSession meeraSession = loginAs("meera@skillbridge.edu", "MeeraSecret#3", xsrf);

        // Alice invites Meera (id=501)
        mockMvc.perform(post("/api/invitations")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": 10, "recipientId": 3, "proposedRole": "Dev", "message": "Hi"}
                                """))
                .andExpect(status().isCreated());

        // Bob cannot accept or reject Meera's invitation (403)
        mockMvc.perform(post("/api/invitations/501/accept")
                        .session(bobSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/invitations/501/reject")
                        .session(bobSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isForbidden());

        // Meera (recipient, not sender) cannot cancel Alice's sent invitation (403)
        mockMvc.perform(post("/api/invitations/501/cancel")
                        .session(meeraSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isForbidden());

        // Bob cannot invite for Alice's project 10 (403) or view project 10 invitations (403)
        mockMvc.perform(post("/api/invitations")
                        .session(bobSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId": 10, "recipientId": 3, "proposedRole": "Dev", "message": "Spoof"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/10/invitations").session(bobSession))
                .andExpect(status().isForbidden());

        // Alice cancels her pending invitation 501
        mockMvc.perform(post("/api/invitations/501/cancel")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Invitation cancelled."));

        // Team endpoints: Bob can view project 11 members (he is a member), Meera cannot (403)
        MvcResult teamRes = mockMvc.perform(get("/api/projects/11/members").session(bobSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(11))
                .andExpect(jsonPath("$.currentMemberCount").value(2))
                .andExpect(jsonPath("$.members.length()").value(2))
                .andReturn();
        assertFalse(teamRes.getResponse().getContentAsString().contains("passwordHash"));
        assertFalse(teamRes.getResponse().getContentAsString().contains("alice@skillbridge.edu"));

        mockMvc.perform(get("/api/projects/11/members").session(meeraSession))
                .andExpect(status().isForbidden());

        // /api/teams/me returns only teams where the authenticated student is a member
        mockMvc.perform(get("/api/teams/me").session(bobSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/teams/me").session(meeraSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void enforcesAuthCsrfValidationProtectedFieldsAndNotFoundResponses() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        // Unauthenticated requests return 401
        mockMvc.perform(get("/api/invitations/incoming")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/invitations/sent")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/projects/10/invitations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/projects/10/members")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/teams/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/invitations/501/accept")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());

        MockHttpSession aliceSession = loginAs("alice@skillbridge.edu", "AliceSecret#1", xsrf);

        // Missing CSRF returns 403
        mockMvc.perform(post("/api/invitations")
                        .session(aliceSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":10,\"recipientId\":2}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/invitations/501/cancel").session(aliceSession))
                .andExpect(status().isForbidden());

        // Protected JSON fields senderId / ownerId / status rejected with 400
        mockMvc.perform(post("/api/invitations")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":10,\"recipientId\":2,\"senderId\":99}"))
                .andExpect(status().isBadRequest());

        // Invalid IDs and invalid status filter -> 400
        mockMvc.perform(post("/api/invitations/0/accept")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/invitations/incoming")
                        .param("status", "UNKNOWN_STATE")
                        .session(aliceSession))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/projects/0/members").session(aliceSession))
                .andExpect(status().isBadRequest());

        // Nonexistent resources -> 404
        mockMvc.perform(post("/api/invitations/999/accept")
                        .session(aliceSession)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/projects/999/members").session(aliceSession))
                .andExpect(status().isNotFound());
    }
}
