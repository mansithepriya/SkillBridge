package com.skillbridge.controller;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.model.Student;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.desktop.AppContext;
import com.skillbridge.desktop.AppEventBus;
import com.skillbridge.service.InvitationService;
import com.skillbridge.service.SkillBridgeException;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvitationsControllerCardUiTest {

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
    void rendersCardsStatsTruncationSortingFiltersAndAsyncTransitions() throws Throwable {
        Student current = new Student(1L, "Aarav Sharma", "aarav@edu", "CS", 3, 15, "Backend", "");
        StubInvitationDao dao = new StubInvitationDao();
        TestContext ctx = new TestContext(dao);
        ctx.getEventBus().setCurrentStudent(current);

        List<Stage> stages = new ArrayList<>();
        AtomicReference<InvitationsController> ctrlRef = new AtomicReference<>();
        AtomicReference<Parent> rootRef = new AtomicReference<>();

        try {
            // 1. Empty state check on initial render
            runOnFxThreadAndWait(() -> {
                InvitationsController controller = new InvitationsController(ctx);
                Parent root = controller.createView();
                Stage stage = new Stage();
                stage.setOpacity(0);
                stage.setScene(new Scene(root, 860, 640)); // also checks compact window size
                stage.show();
                stages.add(stage);
                refreshLayout(root, 860, 640);
                ctrlRef.set(controller);
                rootRef.set(root);
            });

            waitUntilFxCondition(() -> {
                refreshLayout(rootRef.get(), 860, 640);
                return rootRef.get().lookupAll(".empty-state-card").size() >= 1;
            });

            runOnFxThreadAndWait(() -> {
                String text = allLabelsText(rootRef.get());
                assertTrue(text.contains("No incoming invitations yet"));
                assertEquals(List.of("0", "0", "0", "0"), readSummaryCounts(findTabContent(rootRef.get(), 0)));
                assertEquals(List.of("0", "0", "0", "0"), readSummaryCounts(findTabContent(rootRef.get(), 1)));
            });

            // 2. Populate Incoming (Accepted older + Pending newer + Declined) and Sent (Accepted + Pending + Declined + Cancelled)
            String longMessage = "We really need your Java 21, MySQL schema design, and JUnit testing expertise for our semester capstone team. "
                    + "We meet twice a week on Tuesday and Thursday evenings and aim to ship a complete prototype before finals.";

            dao.add(makeInv(101L, 10L, "Alpha Accepted Project", 2L, "Priya Nair", 1L, "Aarav Sharma",
                    "Backend Lead", "Old accepted invite", 84.5, TeamInvitation.InvitationStatus.ACCEPTED,
                    LocalDateTime.now().minusDays(3)));
            dao.add(makeInv(102L, 11L, "Priority Pending Project", 3L, "Rohan Verma", 1L, "Aarav Sharma",
                    "Database Architect", longMessage, 92.0, TeamInvitation.InvitationStatus.PENDING,
                    LocalDateTime.now().minusHours(2)));
            dao.add(makeInv(103L, 12L, "Declined Research App", 4L, "Meera Iyer", 1L, "Aarav Sharma",
                    "QA Engineer", "Short note", 71.0, TeamInvitation.InvitationStatus.REJECTED,
                    LocalDateTime.now().minusDays(1)));

            dao.add(makeInv(201L, 20L, "SkillBridge Capstone", 1L, "Aarav Sharma", 2L, "Priya Nair",
                    "JavaFX Lead", "Excited to collaborate!", 95.0, TeamInvitation.InvitationStatus.ACCEPTED,
                    LocalDateTime.now().minusDays(2)));
            dao.add(makeInv(202L, 20L, "SkillBridge Capstone", 1L, "Aarav Sharma", 3L, "Rohan Verma",
                    "ML Engineer", longMessage, 88.5, TeamInvitation.InvitationStatus.PENDING,
                    LocalDateTime.now().minusHours(1)));
            dao.add(makeInv(203L, 20L, "SkillBridge Capstone", 1L, "Aarav Sharma", 4L, "Meera Iyer",
                    "QA Lead", "Interested?", 79.0, TeamInvitation.InvitationStatus.REJECTED,
                    LocalDateTime.now().minusDays(1)));
            dao.add(makeInv(204L, 20L, "SkillBridge Capstone", 1L, "Aarav Sharma", 5L, "Kabir Patel",
                    "DevOps", "Withdrawn", 67.0, TeamInvitation.InvitationStatus.CANCELLED,
                    LocalDateTime.now().minusDays(4)));

            runOnFxThreadAndWait(() -> {
                ctrlRef.get().refresh();
                refreshLayout(rootRef.get(), 1260, 780); // wider responsive check
            });

            // Verify Incoming counts, sorting (Pending first), long message truncation/toggle, and buttons
            runOnFxThreadAndWait(() -> {
                Node incomingTab = findTabContent(rootRef.get(), 0);
                assertEquals(List.of("3", "1", "1", "1"), readSummaryCounts(incomingTab));

                List<Node> cards = findCards(incomingTab);
                assertEquals(3, cards.size());
                // Pending card must be sorted first!
                assertEquals(102L, cards.get(0).getProperties().get("invitationId"));
                assertTrue(cards.get(0).getStyleClass().contains("invitation-card-pending"));

                // Match Fit progress bar present
                assertNotNull(cards.get(0).lookup(".match-progress-bar"));

                // Long message truncated initially, toggles Show more -> Show less
                Button showMoreBtn = findButtonByText(cards.get(0), "Show more");
                assertNotNull(showMoreBtn, "Long message should render Show more button");
                assertFalse(allLabelsText(cards.get(0)).contains("before finals."));
                showMoreBtn.fire();
                assertEquals("Show less", showMoreBtn.getText());
                assertTrue(allLabelsText(cards.get(0)).contains("before finals."));
                showMoreBtn.fire();
                assertEquals("Show more", showMoreBtn.getText());

                // Only Pending card has Accept & Decline
                assertNotNull(findButtonByText(cards.get(0), "Accept"));
                assertNotNull(findButtonByText(cards.get(0), "Decline"));
                assertNull(findButtonByText(cards.get(1), "Accept"));
                assertNull(findButtonByText(cards.get(2), "Accept"));
            });

            // Verify Sent counts, sorting (Pending first), and Cancel Invitation ONLY on Pending card
            runOnFxThreadAndWait(() -> {
                TabPane tp = (TabPane) rootRef.get().lookup(".tab-pane");
                tp.getSelectionModel().select(1);
                refreshLayout(rootRef.get(), 1260, 780);

                Node sentTab = findTabContent(rootRef.get(), 1);
                assertEquals(List.of("4", "1", "1", "1"), readSummaryCounts(sentTab));

                List<Node> sentCards = findCards(sentTab);
                assertEquals(4, sentCards.size());
                assertEquals(202L, sentCards.get(0).getProperties().get("invitationId"));
                assertNotNull(findButtonByText(sentCards.get(0), "Cancel Invitation"));
                for (int i = 1; i < sentCards.size(); i++) {
                    assertNull(findButtonByText(sentCards.get(i), "Cancel Invitation"),
                            "Non-pending sent card must not show Cancel Invitation");
                }

                // Filter Sent tab by "Declined" and search
                @SuppressWarnings("unchecked")
                ComboBox<String> statusBox = (ComboBox<String>) sentTab.lookup(".combo-box");
                statusBox.setValue("Declined");
                refreshLayout(rootRef.get(), 1260, 780);
                List<Node> declinedOnly = findCards(sentTab);
                assertEquals(1, declinedOnly.size());
                assertEquals(203L, declinedOnly.get(0).getProperties().get("invitationId"));

                TextField searchField = (TextField) sentTab.lookup(".text-field");
                searchField.setText("nonexistent-query");
                refreshLayout(rootRef.get(), 1260, 780);
                assertEquals(0, findCards(sentTab).size());
                assertTrue(allLabelsText(sentTab).contains("No matching invitations"));

                // Reset filters before action tests
                searchField.setText("");
                statusBox.setValue("All");
                tp.getSelectionModel().select(0);
                refreshLayout(rootRef.get(), 1260, 780);
            });

            // 3. Test failure during Accept keeps card pending, re-enables buttons, and shows error toast
            dao.failNextAccept.set(true);
            runOnFxThreadAndWait(() -> {
                Node incomingTab = findTabContent(rootRef.get(), 0);
                Button acceptBtn = findButtonByText(findCards(incomingTab).get(0), "Accept");
                assertNotNull(acceptBtn);
                acceptBtn.fire();
            });
            waitUntilFxCondition(() -> findToastText(rootRef.get()).contains("Action failed: Simulated DB outage"));
            runOnFxThreadAndWait(() -> {
                Node incomingTab = findTabContent(rootRef.get(), 0);
                assertEquals(List.of("3", "1", "1", "1"), readSummaryCounts(incomingTab));
                Button acceptBtn = findButtonByText(findCards(incomingTab).get(0), "Accept");
                assertNotNull(acceptBtn);
                assertFalse(acceptBtn.isDisabled());
            });

            // 4. Test successful Accept transitions card to Accepted & updates summary counts (Pending 1->0, Accepted 1->2)
            CountDownLatch acceptLatch = new CountDownLatch(1);
            dao.delayNextAcceptLatch = acceptLatch;
            runOnFxThreadAndWait(() -> {
                Node incomingTab = findTabContent(rootRef.get(), 0);
                Button acceptBtn = findButtonByText(findCards(incomingTab).get(0), "Accept");
                assertNotNull(acceptBtn);
                acceptBtn.fire();
                // Loading state while DB call is in flight
                Button loadingBtn = findButtonByText(findCards(incomingTab).get(0), "Accepting...");
                assertNotNull(loadingBtn);
                assertTrue(loadingBtn.isDisabled());
            });
            acceptLatch.countDown();

            waitUntilFxCondition(() -> {
                Node incomingTab = findTabContent(rootRef.get(), 0);
                return List.of("3", "0", "2", "1").equals(readSummaryCounts(incomingTab));
            });

            // 5. Test Sent cancellation updates status to Cancelled & removes Cancel button
            runOnFxThreadAndWait(() -> {
                TabPane tp = (TabPane) rootRef.get().lookup(".tab-pane");
                tp.getSelectionModel().select(1);
                refreshLayout(rootRef.get(), 1260, 780);
                ctrlRef.get().cancelAsync(dao.store.get(202L));
            });
            waitUntilFxCondition(() -> {
                Node sentTab = findTabContent(rootRef.get(), 1);
                return List.of("4", "0", "1", "1").equals(readSummaryCounts(sentTab));
            });
            runOnFxThreadAndWait(() -> {
                Node sentTab = findTabContent(rootRef.get(), 1);
                for (Node card : findCards(sentTab)) {
                    assertNull(findButtonByText(card, "Cancel Invitation"));
                }
            });
        } finally {
            runOnFxThreadAndWait(() -> stages.forEach(Stage::close));
        }
    }

    private static TeamInvitation makeInv(long id, long projectId, String projectTitle,
                                          long senderId, String senderName,
                                          long recipientId, String recipientName,
                                          String role, String msg, double fit,
                                          TeamInvitation.InvitationStatus status,
                                          LocalDateTime createdAt) {
        TeamInvitation inv = new TeamInvitation();
        inv.setId(id);
        inv.setProjectId(projectId);
        inv.setProjectTitle(projectTitle);
        inv.setSenderId(senderId);
        inv.setSenderName(senderName);
        inv.setRecipientId(recipientId);
        inv.setRecipientName(recipientName);
        inv.setProposedRole(role);
        inv.setMessage(msg);
        inv.setMatchScoreSnapshot(fit);
        inv.setStatus(status);
        inv.setCreatedAt(createdAt);
        return inv;
    }

    private static Node findTabContent(Parent root, int tabIndex) {
        TabPane tp = (TabPane) root.lookup(".tab-pane");
        return tp.getTabs().get(tabIndex).getContent();
    }

    private static List<String> readSummaryCounts(Node tabContent) {
        List<String> values = new ArrayList<>();
        for (Node n : tabContent.lookupAll(".summary-chip-value")) {
            if (n instanceof Label l) {
                values.add(l.getText());
            }
        }
        return values;
    }

    private static List<Node> findCards(Node tabContent) {
        List<Node> cards = new ArrayList<>();
        for (Node n : tabContent.lookupAll(".invitation-card-pending")) {
            cards.add(n);
        }
        for (Node n : tabContent.lookupAll(".invitation-card")) {
            cards.add(n);
        }
        return cards;
    }

    private static Button findButtonByText(Node root, String text) {
        for (Node n : root.lookupAll(".button")) {
            if (n instanceof Button b && text.equals(b.getText())) {
                return b;
            }
        }
        return null;
    }

    private static String allLabelsText(Node root) {
        StringBuilder sb = new StringBuilder();
        for (Node n : root.lookupAll(".label")) {
            if (n instanceof Label l && l.getText() != null) {
                sb.append(l.getText()).append('\n');
            }
        }
        return sb.toString();
    }

    private static String findToastText(Parent root) {
        for (String cls : List.of(".toast-success", ".toast-error")) {
            for (Node n : root.lookupAll(cls)) {
                if (n.isVisible()) {
                    return allLabelsText(n);
                }
            }
        }
        return "";
    }

    private static void refreshLayout(Parent root, double width, double height) {
        if (root instanceof javafx.scene.layout.Region r) {
            r.resize(width, height);
        }
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
    }

    private static void waitUntilFxCondition(BooleanSupplier condition) throws Throwable {
        long deadline = System.currentTimeMillis() + 4000;
        while (System.currentTimeMillis() < deadline) {
            AtomicBoolean ok = new AtomicBoolean(false);
            runOnFxThreadAndWait(() -> ok.set(condition.getAsBoolean()));
            if (ok.get()) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Timed out waiting for FX UI condition");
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
        if (error.get() != null) throw error.get();
    }

    private static class StubInvitationDao implements InvitationDao {
        final Map<Long, TeamInvitation> store = new LinkedHashMap<>();
        final AtomicBoolean failNextAccept = new AtomicBoolean(false);
        volatile CountDownLatch delayNextAcceptLatch;

        void add(TeamInvitation inv) {
            store.put(inv.getId(), inv);
        }

        @Override public TeamInvitation create(TeamInvitation invitation) { return invitation; }
        @Override public Optional<TeamInvitation> findById(long id) { return Optional.ofNullable(store.get(id)); }
        @Override public List<TeamInvitation> findByRecipient(long recipientId) {
            return store.values().stream().filter(i -> i.getRecipientId() == recipientId).toList();
        }
        @Override public List<TeamInvitation> findBySender(long senderId) {
            return store.values().stream().filter(i -> i.getSenderId() == senderId).toList();
        }
        @Override public List<TeamInvitation> findByProject(long projectId) {
            return store.values().stream().filter(i -> i.getProjectId() == projectId).toList();
        }
        @Override public boolean hasPendingInvitation(long projectId, long recipientId) { return false; }

        @Override
        public void acceptInvitation(long invitationId, long recipientId) {
            CountDownLatch latch = delayNextAcceptLatch;
            if (latch != null) {
                delayNextAcceptLatch = null;
                try {
                    latch.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }
            }
            if (failNextAccept.getAndSet(false)) {
                throw new SkillBridgeException("Simulated DB outage");
            }
            TeamInvitation inv = store.get(invitationId);
            inv.setStatus(TeamInvitation.InvitationStatus.ACCEPTED);
            inv.setRespondedAt(LocalDateTime.now());
        }

        @Override
        public void rejectInvitation(long invitationId, long recipientId) {
            TeamInvitation inv = store.get(invitationId);
            inv.setStatus(TeamInvitation.InvitationStatus.REJECTED);
            inv.setRespondedAt(LocalDateTime.now());
        }

        @Override
        public void cancelInvitation(long invitationId, long senderId) {
            TeamInvitation inv = store.get(invitationId);
            inv.setStatus(TeamInvitation.InvitationStatus.CANCELLED);
            inv.setRespondedAt(LocalDateTime.now());
        }
    }

    private static class TestContext extends AppContext {
        private final InvitationService invitationService;
        private final AppEventBus eventBus = new AppEventBus();

        TestContext(InvitationDao dao) {
            this.invitationService = new InvitationService(dao);
        }

        @Override public InvitationService getInvitationService() { return invitationService; }
        @Override public AppEventBus getEventBus() { return eventBus; }
    }
}
