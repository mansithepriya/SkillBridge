package com.skillbridge.controller;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.desktop.AppContext;
import com.skillbridge.desktop.AppEventBus;
import com.skillbridge.service.InvitationService;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.SkillBridgeException;
import com.skillbridge.service.StudentService;
import com.skillbridge.service.ValidationException;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvitationWorkflowUxTest {

    @BeforeAll
    static void initJavaFxToolkit() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        Platform.setImplicitExit(false);
        assertTrue(latch.await(10, TimeUnit.SECONDS));
    }

    @Test
    void fullInvitationLifecyclePersistenceAndFeedback() throws Throwable {
        Student aarav = new Student(1L, "Aarav Sharma", "aarav@edu", "CS", 3, 15, "Backend", "");
        Student meera = new Student(2L, "Meera Iyer", "meera@edu", "SE", 4, 12, "QA & Backend", "");
        Student rohan = new Student(3L, "Rohan Verma", "rohan@edu", "DS", 3, 18, "ML Engineer", "");

        Skill java = new Skill(1L, "Java", "Backend", "");
        Skill ml = new Skill(2L, "Machine Learning", "AI / Data", "");
        aarav.setSkills(List.of(new StudentSkill(1L, java, 5, 2.5)));
        meera.setSkills(List.of(new StudentSkill(2L, java, 4, 2.0)));
        rohan.setSkills(List.of(new StudentSkill(3L, ml, 5, 2.5)));

        Project project = new Project(10L, aarav.getId(), "Campus AI Study Planner", "Desc", "EdTech",
                Project.ProjectStatus.OPEN, 3, 8);
        project.setOwnerName(aarav.getFullName());
        project.setMembers(new ArrayList<>(List.of(new ProjectMember(10L, aarav, "Project Lead", LocalDateTime.now()))));
        project.setRequirements(new ArrayList<>(List.of(
                new ProjectSkillRequirement(10L, java, 4, 4.0, true),
                new ProjectSkillRequirement(10L, ml, 3, 3.0, false)
        )));

        InMemoryStore store = new InMemoryStore(List.of(aarav, meera, rohan), List.of(java, ml), List.of(project));
        TestAppContext ctx = new TestAppContext(store);
        ctx.getEventBus().setCurrentStudent(aarav);

        AtomicReference<MatchingController> matchingRef = new AtomicReference<>();
        AtomicReference<Parent> matchingRootRef = new AtomicReference<>();
        AtomicReference<Parent> invitesRootRef = new AtomicReference<>();
        List<Stage> stages = new ArrayList<>();

        try {
        runOnFxThreadAndWait(() -> {
            MatchingController matching = new MatchingController(ctx);
            Parent mRoot = matching.createView();
            Stage mStage = new Stage();
            mStage.setOpacity(0);
            mStage.setScene(new Scene(mRoot, 1200, 800));
            mStage.show();
            stages.add(mStage);
            refreshLayout(mRoot);
            matchingRef.set(matching);
            matchingRootRef.set(mRoot);

            InvitationsController invitations = new InvitationsController(ctx);
            Parent iRoot = invitations.createView();
            Stage iStage = new Stage();
            iStage.setOpacity(0);
            iStage.setScene(new Scene(iRoot, 1200, 800));
            iStage.show();
            stages.add(iStage);
            refreshLayout(iRoot);
            invitesRootRef.set(iRoot);
        });

        // 1. Wait for TabPane/TableView FX pulse, then verify default button for Meera is "Invite"
        waitUntilFxCondition(() -> {
            refreshLayout(matchingRootRef.get());
            return findCandidateActionButton(matchingRootRef.get(), "Meera Iyer") != null;
        });
        runOnFxThreadAndWait(() -> {
            Button meeraBtn = findCandidateActionButton(matchingRootRef.get(), "Meera Iyer");
            assertNotNull(meeraBtn);
            assertEquals("Invite", meeraBtn.getText());
            assertTrue(meeraBtn.getStyleClass().contains("invite-btn-default"));
        });

        // 2. Send invitation with simulated slight DB delay so "Sending..." state is observable before completion
        CountDownLatch sendLatch = new CountDownLatch(1);
        store.delayNextCreateLatch = sendLatch;
        runOnFxThreadAndWait(() -> matchingRef.get().sendSingleInvitationAsync(
                project, aarav, meera, "Backend Engineer", "Join our team!", 100.0));

        // While DB write is blocked, button must show "Sending..." and be disabled, with no success toast yet
        runOnFxThreadAndWait(() -> {
            refreshLayout(matchingRootRef.get());
            Button meeraBtn = findCandidateActionButton(matchingRootRef.get(), "Meera Iyer");
            assertNotNull(meeraBtn);
            assertEquals("Sending...", meeraBtn.getText());
            assertTrue(meeraBtn.isDisabled());
            assertEquals("", findVisibleToastText(matchingRootRef.get()));
        });

        // Release DB write and wait for FX thread completion
        sendLatch.countDown();
        waitUntilFxCondition(() -> {
            refreshLayout(matchingRootRef.get());
            Button btn = findCandidateActionButton(matchingRootRef.get(), "Meera Iyer");
            return btn != null && "âœ“ Invited".equals(btn.getText());
        });

        runOnFxThreadAndWait(() -> {
            refreshLayout(matchingRootRef.get());
            refreshLayout(invitesRootRef.get());
            Button meeraBtn = findCandidateActionButton(matchingRootRef.get(), "Meera Iyer");
            assertNotNull(meeraBtn);
            assertEquals("âœ“ Invited", meeraBtn.getText());
            assertTrue(meeraBtn.isDisabled());
            assertTrue(meeraBtn.getStyleClass().contains("invite-btn-sent"));

            // Success toast displayed
            assertEquals("Invitation sent successfully to Meera Iyer!", findVisibleToastText(matchingRootRef.get()));

            // Sent Invitations card updated immediately with project, recipient, role, fit, status, message
            List<Node> sentCards = new ArrayList<>();
            for (Node n : invitesRootRef.get().lookupAll(".invitation-card-pending")) {
                sentCards.add(n);
            }
            assertEquals(1, sentCards.size());
            String cardText = collectLabelText(sentCards.get(0));
            assertTrue(cardText.contains("Campus AI Study Planner"));
            assertTrue(cardText.contains("To Meera Iyer"));
            assertTrue(cardText.contains("Role: Backend Engineer"));
            assertTrue(cardText.contains("Match Fit: 100.0%"));
            assertTrue(cardText.contains("Pending"));
            assertTrue(cardText.contains("Join our team!"));
        });

        // 3. Duplicate pending invitation must be rejected by service validation
        assertThrows(ValidationException.class, () ->
                ctx.getInvitationService().sendInvitation(project, aarav, meera, "Backend", "Dup", 100.0));
        assertEquals(1, store.invitations.size());

        // 4. Failed invitation feedback (e.g. DB error): no success toast, error toast shown, button stays "Invite"
        store.failNextCreate.set(true);
        runOnFxThreadAndWait(() -> matchingRef.get().sendSingleInvitationAsync(
                project, aarav, rohan, "ML Engineer", "Join!", 90.0));
        waitUntilFxCondition(() -> findVisibleToastText(matchingRootRef.get()).contains("Invitation failed for Rohan Verma"));

        runOnFxThreadAndWait(() -> {
            refreshLayout(matchingRootRef.get());
            Button rohanBtn = findCandidateActionButton(matchingRootRef.get(), "Rohan Verma");
            assertNotNull(rohanBtn);
            assertEquals("Invite", rohanBtn.getText());
            assertTrue(findVisibleToastText(matchingRootRef.get()).contains("Simulated DB error"));
        });

        // 5. Simulate navigation away/back & full application restart (brand-new AppContext + MatchingController)
        TestAppContext restartedCtx = new TestAppContext(store);
        restartedCtx.getEventBus().setCurrentStudent(aarav);
        AtomicReference<Parent> freshRootRef = new AtomicReference<>();
        runOnFxThreadAndWait(() -> {
            MatchingController freshMatching = new MatchingController(restartedCtx);
            Parent freshRoot = freshMatching.createView();
            Stage freshStage = new Stage();
            freshStage.setOpacity(0);
            freshStage.setScene(new Scene(freshRoot, 1200, 800));
            freshStage.show();
            stages.add(freshStage);
            refreshLayout(freshRoot);
            freshRootRef.set(freshRoot);
        });
        waitUntilFxCondition(() -> {
            refreshLayout(freshRootRef.get());
            return findCandidateActionButton(freshRootRef.get(), "Meera Iyer") != null;
        });
        runOnFxThreadAndWait(() -> {
            Button meeraBtnAfterRestart = findCandidateActionButton(freshRootRef.get(), "Meera Iyer");
            assertNotNull(meeraBtnAfterRestart);
            assertEquals("âœ“ Invited", meeraBtnAfterRestart.getText());
            assertTrue(meeraBtnAfterRestart.isDisabled());
        });

        // 6. Acceptance -> "âœ“ Joined Team" & Rejection -> "Declined" + "Re-invite"
        long meeraInviteId = store.invitations.values().iterator().next().getId();
        ctx.getInvitationService().acceptInvitation(meeraInviteId, meera.getId());

        // Send and reject invitation for Rohan
        TeamInvitation rohanInvite = ctx.getInvitationService().sendInvitation(
                project, aarav, rohan, "ML Engineer", "Help with AI", 90.0);
        ctx.getInvitationService().rejectInvitation(rohanInvite.getId(), rohan.getId());

        runOnFxThreadAndWait(() -> {
            ctx.getEventBus().publish(AppEventBus.EventType.PROJECTS_UPDATED);
            ctx.getEventBus().publish(AppEventBus.EventType.INVITATIONS_UPDATED);
            refreshLayout(matchingRootRef.get());

            Button meeraJoinedBtn = findCandidateActionButton(matchingRootRef.get(), "Meera Iyer");
            assertNotNull(meeraJoinedBtn);
            assertEquals("âœ“ Joined Team", meeraJoinedBtn.getText());
            assertTrue(meeraJoinedBtn.isDisabled());
            assertTrue(meeraJoinedBtn.getStyleClass().contains("invite-btn-joined"));

            Label rohanDeclined = findCandidateDeclinedLabel(matchingRootRef.get(), "Rohan Verma");
            assertNotNull(rohanDeclined, "Rejected candidate should display Declined indicator");
            assertEquals("Declined", rohanDeclined.getText());

            Button rohanReinvite = findCandidateActionButton(matchingRootRef.get(), "Rohan Verma");
            assertNotNull(rohanReinvite, "Re-invite should be allowed when open slots remain");
            assertEquals("Re-invite", rohanReinvite.getText());
        });
        } finally {
            runOnFxThreadAndWait(() -> stages.forEach(Stage::close));
        }
    }

    private static void waitUntilFxCondition(BooleanSupplier condition) throws Throwable {
        long deadline = System.currentTimeMillis() + 4000;
        while (System.currentTimeMillis() < deadline) {
            AtomicBoolean matched = new AtomicBoolean(false);
            runOnFxThreadAndWait(() -> matched.set(condition.getAsBoolean()));
            if (matched.get()) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Timed out waiting for FX UI state update");
    }

    private static void refreshLayout(Parent root) {
        if (root instanceof javafx.scene.layout.Region region) {
            region.resize(1200, 800);
        }
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
    }

    private static String collectLabelText(Node root) {
        StringBuilder sb = new StringBuilder();
        for (Node n : root.lookupAll(".label")) {
            if (n instanceof Label lbl && lbl.getText() != null) {
                sb.append(lbl.getText()).append('\n');
            }
        }
        return sb.toString();
    }

    private static List<TableView<?>> findTables(Parent root) {
        List<TableView<?>> result = new ArrayList<>();
        for (Node n : root.lookupAll(".table-view")) {
            if (n instanceof TableView<?> tv) {
                result.add(tv);
            }
        }
        return result;
    }

    private static String findVisibleToastText(Parent root) {
        for (Node n : root.lookupAll(".toast-success")) {
            if (n.isVisible()) {
                for (Node child : n.lookupAll(".label")) {
                    if (child instanceof Label lbl) return lbl.getText();
                }
            }
        }
        for (Node n : root.lookupAll(".toast-error")) {
            if (n.isVisible()) {
                for (Node child : n.lookupAll(".label")) {
                    if (child instanceof Label lbl) return lbl.getText();
                }
            }
        }
        return "";
    }

    private static Button findCandidateActionButton(Parent root, String studentName) {
        TableRow<?> row = findCandidateRow(root, studentName);
        if (row == null) return null;
        for (Node cellNode : row.lookupAll(".table-cell")) {
            if (cellNode instanceof TableCell<?, ?> cell && cell.getGraphic() != null) {
                if (cell.getGraphic() instanceof Button b) return b;
                for (Node sub : cell.getGraphic().lookupAll(".button")) {
                    if (sub instanceof Button b) return b;
                }
            }
        }
        return null;
    }

    private static Label findCandidateDeclinedLabel(Parent root, String studentName) {
        TableRow<?> row = findCandidateRow(root, studentName);
        if (row == null) return null;
        for (Node n : row.lookupAll(".declined-pill")) {
            if (n instanceof Label lbl) return lbl;
        }
        return null;
    }

    private static TableRow<?> findCandidateRow(Parent root, String studentName) {
        TableView<?> candidatesTable = findTables(root).stream()
                .filter(t -> !t.getColumns().isEmpty() && "Candidate".equals(t.getColumns().get(0).getText()))
                .findFirst()
                .orElse(null);
        if (candidatesTable == null) return null;
        for (Node n : candidatesTable.lookupAll(".table-row-cell")) {
            if (n instanceof TableRow<?> row && !row.isEmpty()
                    && row.getItem() instanceof com.skillbridge.model.MatchResult mr
                    && studentName.equals(mr.getStudent().getFullName())) {
                return row;
            }
        }
        return null;
    }

    private static void runOnFxThreadAndWait(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(15, TimeUnit.SECONDS));
        if (error.get() != null) {
            throw error.get();
        }
    }

    private static class InMemoryStore {
        final Map<Long, Student> students = new LinkedHashMap<>();
        final List<Skill> skills = new ArrayList<>();
        final Map<Long, Project> projects = new LinkedHashMap<>();
        final Map<Long, TeamInvitation> invitations = new LinkedHashMap<>();
        long inviteSeq = 1L;
        volatile CountDownLatch delayNextCreateLatch;
        final AtomicBoolean failNextCreate = new AtomicBoolean(false);

        InMemoryStore(List<Student> s, List<Skill> sk, List<Project> p) {
            s.forEach(st -> students.put(st.getId(), st));
            skills.addAll(sk);
            p.forEach(pr -> projects.put(pr.getId(), pr));
        }
    }

    private static class TestAppContext extends AppContext {
        private final StudentService studentService;
        private final ProjectService projectService;
        private final InvitationService invitationService;
        private final MatchingService matchingService = new MatchingService();
        private final AppEventBus eventBus = new AppEventBus();

        TestAppContext(InMemoryStore store) {
            SkillDao skillDao = new SkillDao() {
                @Override
                public List<Skill> findAll() {
                    return List.copyOf(store.skills);
                }

                @Override
                public Optional<Skill> findByName(String name) {
                    return store.skills.stream().filter(s -> s.getName().equalsIgnoreCase(name)).findFirst();
                }

                @Override
                public Skill createOrGet(String name, String category, String description) {
                    return findByName(name).orElse(store.skills.get(0));
                }
            };
            StudentDao studentDao = new StudentDao() {
                @Override public Student create(Student student) { return student; }
                @Override public void updateProfile(Student student) {}
                @Override public Optional<Student> findById(long id) { return Optional.ofNullable(store.students.get(id)); }
                @Override public Optional<Student> findByEmail(String email) { return Optional.empty(); }
                @Override public List<Student> findAllWithSkills() { return List.copyOf(store.students.values()); }
                @Override public List<StudentSkill> findSkillsForStudent(long studentId) { return List.of(); }
                @Override public void upsertStudentSkill(long studentId, long skillId, int proficiencyLevel, double yearsExperience) {}
                @Override public void removeStudentSkill(long studentId, long skillId) {}
            };
            ProjectDao projectDao = new ProjectDao() {
                @Override public Project create(Project project) { return project; }
                @Override public void update(Project project) {}
                @Override public Optional<Project> findById(long id) { return Optional.ofNullable(store.projects.get(id)); }
                @Override public List<Project> findAllWithDetails() { return List.copyOf(store.projects.values()); }
                @Override public void upsertRequirement(ProjectSkillRequirement requirement) {}
                @Override public void removeRequirement(long projectId, long skillId) {}
                @Override public void addMember(long projectId, long studentId, String role) {}
            };
            InvitationDao invitationDao = new InvitationDao() {
                @Override
                public TeamInvitation create(TeamInvitation invitation) {
                    CountDownLatch latch = store.delayNextCreateLatch;
                    if (latch != null) {
                        store.delayNextCreateLatch = null;
                        try {
                            latch.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException ignored) {
                        }
                    }
                    if (store.failNextCreate.getAndSet(false)) {
                        throw new SkillBridgeException("Simulated DB error");
                    }
                    invitation.setId(store.inviteSeq++);
                    invitation.setStatus(TeamInvitation.InvitationStatus.PENDING);
                    invitation.setCreatedAt(LocalDateTime.now());
                    invitation.setProjectTitle(store.projects.get(invitation.getProjectId()).getTitle());
                    invitation.setSenderName(store.students.get(invitation.getSenderId()).getFullName());
                    invitation.setRecipientName(store.students.get(invitation.getRecipientId()).getFullName());
                    store.invitations.put(invitation.getId(), invitation);
                    return invitation;
                }

                @Override
                public Optional<TeamInvitation> findById(long id) {
                    return Optional.ofNullable(store.invitations.get(id));
                }

                @Override
                public List<TeamInvitation> findByRecipient(long recipientId) {
                    return store.invitations.values().stream()
                            .filter(i -> i.getRecipientId() == recipientId)
                            .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                            .toList();
                }

                @Override
                public List<TeamInvitation> findBySender(long senderId) {
                    return store.invitations.values().stream()
                            .filter(i -> i.getSenderId() == senderId)
                            .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                            .toList();
                }

                @Override
                public List<TeamInvitation> findByProject(long projectId) {
                    return store.invitations.values().stream()
                            .filter(i -> i.getProjectId() == projectId)
                            .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                            .toList();
                }

                @Override
                public boolean hasPendingInvitation(long projectId, long recipientId) {
                    return store.invitations.values().stream()
                            .anyMatch(i -> i.getProjectId() == projectId
                                    && i.getRecipientId() == recipientId
                                    && i.getStatus() == TeamInvitation.InvitationStatus.PENDING);
                }

                @Override
                public void acceptInvitation(long invitationId, long recipientId) {
                    TeamInvitation inv = store.invitations.get(invitationId);
                    inv.setStatus(TeamInvitation.InvitationStatus.ACCEPTED);
                    Project p = store.projects.get(inv.getProjectId());
                    p.getMembers().add(new ProjectMember(p.getId(), store.students.get(recipientId),
                            inv.getProposedRole(), LocalDateTime.now()));
                }

                @Override
                public void rejectInvitation(long invitationId, long recipientId) {
                    store.invitations.get(invitationId).setStatus(TeamInvitation.InvitationStatus.REJECTED);
                }

                @Override
                public void cancelInvitation(long invitationId, long senderId) {
                    store.invitations.get(invitationId).setStatus(TeamInvitation.InvitationStatus.CANCELLED);
                }
            };

            this.studentService = new StudentService(studentDao, skillDao);
            this.projectService = new ProjectService(projectDao, skillDao);
            this.invitationService = new InvitationService(invitationDao);
        }

        @Override public StudentService getStudentService() { return studentService; }
        @Override public ProjectService getProjectService() { return projectService; }
        @Override public InvitationService getInvitationService() { return invitationService; }
        @Override public MatchingService getMatchingService() { return matchingService; }
        @Override public AppEventBus getEventBus() { return eventBus; }
    }
}
