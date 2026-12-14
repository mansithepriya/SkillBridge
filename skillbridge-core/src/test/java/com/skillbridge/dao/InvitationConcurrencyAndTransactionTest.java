package com.skillbridge.dao;

import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.service.SkillBridgeException;
import com.skillbridge.service.ValidationException;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvitationConcurrencyAndTransactionTest {

    @Test
    void concurrentAcceptanceRespectsProjectCapacityWithProjectRowLocking() throws Exception {
        TransactionalDbSimulator db = new TransactionalDbSimulator();
        // Project 10: owner=1, max_team_size=2, 1 existing member (owner) -> 1 open slot remaining
        db.projects.put(10L, new ProjectRow(10L, 1L, "SkillBridge", 2, "OPEN"));
        db.members.add(new MemberRow(10L, 1L, "Project Lead"));

        // Two distinct pending invitations for Student 2 and Student 3 competing for the last slot
        db.invitations.put(101L, new InvitationRow(101L, 10L, 1L, 2L, "Backend", "PENDING"));
        db.invitations.put(102L, new InvitationRow(102L, 10L, 1L, 3L, "Frontend", "PENDING"));

        JdbcInvitationDao dao = new JdbcInvitationDao(db.connectionProvider);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);

        Callable<Throwable> accept101 = () -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            try {
                dao.acceptInvitation(101L, 2L);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };
        Callable<Throwable> accept102 = () -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            try {
                dao.acceptInvitation(102L, 3L);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };

        Future<Throwable> f1 = pool.submit(accept101);
        Future<Throwable> f2 = pool.submit(accept102);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();

        Throwable r1 = f1.get(5, TimeUnit.SECONDS);
        Throwable r2 = f2.get(5, TimeUnit.SECONDS);
        pool.shutdownNow();

        // Exactly one succeeds and one is rejected by capacity guard
        int successes = (r1 == null ? 1 : 0) + (r2 == null ? 1 : 0);
        Throwable failure = r1 != null ? r1 : r2;
        assertEquals(1, successes, "Exactly one concurrent acceptance should succeed for 1 open slot");
        assertTrue(failure instanceof ValidationException, "Second acceptance must fail with ValidationException");
        assertTrue(failure.getMessage().contains("maximum size"));

        assertEquals(2, db.members.size(), "Project membership must never exceed max_team_size=2");
        assertEquals("IN_PROGRESS", db.projects.get(10L).status);
        long acceptedCount = db.invitations.values().stream().filter(i -> "ACCEPTED".equals(i.status)).count();
        long pendingCount = db.invitations.values().stream().filter(i -> "PENDING".equals(i.status)).count();
        assertEquals(1, acceptedCount);
        assertEquals(1, pendingCount);
        assertEquals(db.connectionsOpened.get(), db.connectionsClosed.get());
    }

    @Test
    void concurrentDuplicatePendingInvitationCreationPermitsOnlyOne() throws Exception {
        TransactionalDbSimulator db = new TransactionalDbSimulator();
        db.projects.put(10L, new ProjectRow(10L, 1L, "SkillBridge", 4, "OPEN"));
        db.members.add(new MemberRow(10L, 1L, "Project Lead"));

        JdbcInvitationDao dao = new JdbcInvitationDao(db.connectionProvider);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);

        Callable<Throwable> sendInvite = () -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            TeamInvitation inv = new TeamInvitation();
            inv.setProjectId(10L);
            inv.setSenderId(1L);
            inv.setRecipientId(2L);
            inv.setProposedRole("Backend");
            inv.setMessage("Join us");
            inv.setMatchScoreSnapshot(92.0);
            try {
                dao.create(inv);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };

        Future<Throwable> f1 = pool.submit(sendInvite);
        Future<Throwable> f2 = pool.submit(sendInvite);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();

        Throwable r1 = f1.get(5, TimeUnit.SECONDS);
        Throwable r2 = f2.get(5, TimeUnit.SECONDS);
        pool.shutdownNow();

        int successes = (r1 == null ? 1 : 0) + (r2 == null ? 1 : 0);
        Throwable failure = r1 != null ? r1 : r2;
        assertEquals(1, successes, "Only one concurrent create for same (project, recipient) may succeed");
        assertTrue(failure instanceof ValidationException);
        assertTrue(failure.getMessage().contains("pending invitation already exists"));

        long pendingCount = db.invitations.values().stream()
                .filter(i -> i.projectId == 10L && i.recipientId == 2L && "PENDING".equals(i.status))
                .count();
        assertEquals(1, pendingCount);
        assertEquals(db.connectionsOpened.get(), db.connectionsClosed.get());
    }

    @Test
    void failedAcceptanceRollsBackInvitationUpdateAndMembershipInsert() {
        TransactionalDbSimulator db = new TransactionalDbSimulator();
        db.projects.put(10L, new ProjectRow(10L, 1L, "SkillBridge", 4, "OPEN"));
        db.members.add(new MemberRow(10L, 1L, "Project Lead"));
        db.invitations.put(101L, new InvitationRow(101L, 10L, 1L, 2L, "Backend", "PENDING"));
        db.failOnMemberInsert.set(true);

        JdbcInvitationDao dao = new JdbcInvitationDao(db.connectionProvider);

        assertThrows(SkillBridgeException.class, () -> dao.acceptInvitation(101L, 2L));

        // Invitation must remain PENDING and membership count unchanged after rollback
        assertEquals("PENDING", db.invitations.get(101L).status);
        assertEquals(1, db.members.size());
        assertEquals("OPEN", db.projects.get(10L).status);
        assertEquals(db.connectionsOpened.get(), db.connectionsClosed.get());
    }

    @Test
    void concurrentAcceptAndCancelPermitsOnlyOneTerminalTransition() throws Exception {
        TransactionalDbSimulator db = new TransactionalDbSimulator();
        db.projects.put(10L, new ProjectRow(10L, 1L, "SkillBridge", 4, "OPEN"));
        db.members.add(new MemberRow(10L, 1L, "Project Lead"));
        db.invitations.put(101L, new InvitationRow(101L, 10L, 1L, 2L, "Backend", "PENDING"));

        JdbcInvitationDao dao = new JdbcInvitationDao(db.connectionProvider);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);

        Callable<Throwable> acceptTask = () -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            try {
                dao.acceptInvitation(101L, 2L);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };
        Callable<Throwable> cancelTask = () -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            try {
                dao.cancelInvitation(101L, 1L);
                return null;
            } catch (Throwable t) {
                return t;
            }
        };

        Future<Throwable> fAccept = pool.submit(acceptTask);
        Future<Throwable> fCancel = pool.submit(cancelTask);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();

        Throwable acceptErr = fAccept.get(5, TimeUnit.SECONDS);
        Throwable cancelErr = fCancel.get(5, TimeUnit.SECONDS);
        pool.shutdownNow();

        int successes = (acceptErr == null ? 1 : 0) + (cancelErr == null ? 1 : 0);
        assertEquals(1, successes, "Exactly one terminal transition (accept or cancel) may succeed");
        String finalStatus = db.invitations.get(101L).status;
        if ("ACCEPTED".equals(finalStatus)) {
            assertEquals(2, db.members.size());
            assertTrue(cancelErr instanceof ValidationException);
        } else {
            assertEquals("CANCELLED", finalStatus);
            assertEquals(1, db.members.size());
            assertTrue(acceptErr instanceof ValidationException);
        }
        assertEquals(db.connectionsOpened.get(), db.connectionsClosed.get());
    }

    @Test
    void createTranslatesDuplicatePendingKeyToValidationExceptionAndPreservesForeignKeyErrors() {
        TransactionalDbSimulator db = new TransactionalDbSimulator();
        db.projects.put(10L, new ProjectRow(10L, 1L, "SkillBridge", 4, "OPEN"));

        ConnectionProvider duplicateKeyProvider = () -> {
            Connection base = db.connectionProvider.getConnection();
            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class[]{Connection.class},
                    (proxy, method, args) -> {
                        if ("prepareStatement".equals(method.getName())
                                && args != null && args.length > 0
                                && args[0] instanceof String sql
                                && sql.contains("INSERT INTO team_invitations")) {
                            PreparedStatement ps = (PreparedStatement) method.invoke(base, args);
                            return (PreparedStatement) Proxy.newProxyInstance(
                                    PreparedStatement.class.getClassLoader(),
                                    new Class[]{PreparedStatement.class},
                                    (pProxy, pMethod, pArgs) -> {
                                        if ("executeUpdate".equals(pMethod.getName())) {
                                            throw new java.sql.SQLIntegrityConstraintViolationException(
                                                    "Duplicate entry '10-2' for key 'team_invitations.uq_pending_invitation'",
                                                    "23000", 1062);
                                        }
                                        return pMethod.invoke(ps, pArgs);
                                    });
                        }
                        return method.invoke(base, args);
                    });
        };

        TeamInvitation inv = new TeamInvitation();
        inv.setProjectId(10L);
        inv.setSenderId(1L);
        inv.setRecipientId(2L);
        inv.setProposedRole("Backend");
        inv.setMessage("Join us");

        JdbcInvitationDao dupDao = new JdbcInvitationDao(duplicateKeyProvider);
        assertThrows(ValidationException.class, () -> dupDao.create(inv));

        ConnectionProvider fkFailureProvider = () -> {
            Connection base = db.connectionProvider.getConnection();
            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class[]{Connection.class},
                    (proxy, method, args) -> {
                        if ("prepareStatement".equals(method.getName())
                                && args != null && args.length > 0
                                && args[0] instanceof String sql
                                && sql.contains("INSERT INTO team_invitations")) {
                            PreparedStatement ps = (PreparedStatement) method.invoke(base, args);
                            return (PreparedStatement) Proxy.newProxyInstance(
                                    PreparedStatement.class.getClassLoader(),
                                    new Class[]{PreparedStatement.class},
                                    (pProxy, pMethod, pArgs) -> {
                                        if ("executeUpdate".equals(pMethod.getName())) {
                                            throw new java.sql.SQLIntegrityConstraintViolationException(
                                                    "Cannot add or update a child row: a foreign key constraint fails (`fk_inv_recipient`)",
                                                    "23000", 1452);
                                        }
                                        return pMethod.invoke(ps, pArgs);
                                    });
                        }
                        return method.invoke(base, args);
                    });
        };

        JdbcInvitationDao fkDao = new JdbcInvitationDao(fkFailureProvider);
        assertThrows(SkillBridgeException.class, () -> fkDao.create(inv));
        assertEquals(db.connectionsOpened.get(), db.connectionsClosed.get());
    }

    private static class ProjectRow {
        final long id;
        final long ownerId;
        final String title;
        final int maxTeamSize;
        String status;
        final ReentrantLock lock = new ReentrantLock();

        ProjectRow(long id, long ownerId, String title, int maxTeamSize, String status) {
            this.id = id;
            this.ownerId = ownerId;
            this.title = title;
            this.maxTeamSize = maxTeamSize;
            this.status = status;
        }
    }

    private record MemberRow(long projectId, long studentId, String role) {
    }

    private static class InvitationRow {
        final long id;
        final long projectId;
        final long senderId;
        final long recipientId;
        final String role;
        String status;
        final ReentrantLock lock = new ReentrantLock();

        InvitationRow(long id, long projectId, long senderId, long recipientId, String role, String status) {
            this.id = id;
            this.projectId = projectId;
            this.senderId = senderId;
            this.recipientId = recipientId;
            this.role = role;
            this.status = status;
        }
    }

    /**
     * Thread-safe, lock-simulating JDBC harness verifying canonical lock ordering,
     * uncommitted rollback isolation, and connection closure without touching live MySQL.
     */
    private static class TransactionalDbSimulator {
        final Map<Long, ProjectRow> projects = new LinkedHashMap<>();
        final List<MemberRow> members = new ArrayList<>();
        final Map<Long, InvitationRow> invitations = new LinkedHashMap<>();
        long invSeq = 500L;
        final AtomicInteger connectionsOpened = new AtomicInteger();
        final AtomicInteger connectionsClosed = new AtomicInteger();
        final AtomicBoolean failOnMemberInsert = new AtomicBoolean(false);

        final ConnectionProvider connectionProvider = this::openConnection;

        private Connection openConnection() {
            connectionsOpened.incrementAndGet();
            AtomicBoolean closed = new AtomicBoolean(false);
            AtomicBoolean autoCommit = new AtomicBoolean(true);
            List<ReentrantLock> heldLocks = new ArrayList<>();
            List<Runnable> stagedWork = new ArrayList<>();

            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "setAutoCommit" -> {
                            autoCommit.set((Boolean) args[0]);
                            yield null;
                        }
                        case "prepareStatement" -> createPreparedStatement(
                                (String) args[0], autoCommit, heldLocks, stagedWork);
                        case "commit" -> {
                            synchronized (this) {
                                for (Runnable r : stagedWork) {
                                    r.run();
                                }
                                stagedWork.clear();
                            }
                            releaseLocks(heldLocks);
                            yield null;
                        }
                        case "rollback" -> {
                            stagedWork.clear();
                            releaseLocks(heldLocks);
                            yield null;
                        }
                        case "close" -> {
                            if (closed.compareAndSet(false, true)) {
                                stagedWork.clear();
                                releaseLocks(heldLocks);
                                connectionsClosed.incrementAndGet();
                            }
                            yield null;
                        }
                        default -> null;
                    }
            );
        }

        private void releaseLocks(List<ReentrantLock> heldLocks) {
            for (int i = heldLocks.size() - 1; i >= 0; i--) {
                ReentrantLock l = heldLocks.get(i);
                if (l.isHeldByCurrentThread()) {
                    l.unlock();
                }
            }
            heldLocks.clear();
        }

        private PreparedStatement createPreparedStatement(String sql, AtomicBoolean autoCommit,
                                                          List<ReentrantLock> heldLocks, List<Runnable> stagedWork) {
            List<Object> params = new ArrayList<>();
            long[] lastGeneratedId = {0L};
            return (PreparedStatement) Proxy.newProxyInstance(
                    PreparedStatement.class.getClassLoader(),
                    new Class<?>[]{PreparedStatement.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "setLong", "setInt", "setString", "setDouble" -> {
                            int idx = (Integer) args[0] - 1;
                            while (params.size() <= idx) params.add(null);
                            params.set(idx, args[1]);
                            yield null;
                        }
                        case "executeQuery" -> executeQuery(sql, params, heldLocks);
                        case "executeUpdate" -> executeUpdate(sql, params, autoCommit.get(), stagedWork, lastGeneratedId);
                        case "getGeneratedKeys" -> singleKeyRs(lastGeneratedId[0]);
                        case "close" -> null;
                        default -> null;
                    }
            );
        }

        private ResultSet executeQuery(String sql, List<Object> params, List<ReentrantLock> heldLocks) {
            if (sql.contains("SELECT project_id FROM team_invitations WHERE id = ?")) {
                long invId = (Long) params.get(0);
                InvitationRow row;
                synchronized (this) {
                    row = invitations.get(invId);
                }
                if (row == null) return emptyRs();
                return singleRowRs(Map.of("project_id", row.projectId));
            }
            if (sql.contains("FROM projects WHERE id = ? FOR UPDATE")) {
                long projId = (Long) params.get(0);
                ProjectRow p;
                synchronized (this) {
                    p = projects.get(projId);
                }
                if (p == null) return emptyRs();
                p.lock.lock();
                heldLocks.add(p.lock);
                return singleRowRs(Map.of("owner_id", p.ownerId, "max_team_size", p.maxTeamSize, "status", p.status));
            }
            if (sql.contains("SELECT project_id, recipient_id, proposed_role, status FROM team_invitations WHERE id = ? FOR UPDATE")) {
                long invId = (Long) params.get(0);
                InvitationRow row;
                synchronized (this) {
                    row = invitations.get(invId);
                }
                if (row == null) return emptyRs();
                row.lock.lock();
                heldLocks.add(row.lock);
                return singleRowRs(Map.of(
                        "project_id", row.projectId,
                        "recipient_id", row.recipientId,
                        "proposed_role", row.role,
                        "status", row.status
                ));
            }
            if (sql.contains("FROM project_members WHERE project_id = ? AND student_id = ?")) {
                long projId = (Long) params.get(0);
                long studentId = (Long) params.get(1);
                int count;
                synchronized (this) {
                    count = (int) members.stream().filter(m -> m.projectId == projId && m.studentId == studentId).count();
                }
                return countRs(count);
            }
            if (sql.contains("FROM project_members WHERE project_id = ?")) {
                long projId = (Long) params.get(0);
                int count;
                synchronized (this) {
                    count = (int) members.stream().filter(m -> m.projectId == projId).count();
                }
                return countRs(count);
            }
            if (sql.contains("FROM team_invitations WHERE project_id = ? AND recipient_id = ? AND status = 'PENDING' FOR UPDATE")) {
                long projId = (Long) params.get(0);
                long recId = (Long) params.get(1);
                InvitationRow match;
                synchronized (this) {
                    match = invitations.values().stream()
                            .filter(i -> i.projectId == projId && i.recipientId == recId && "PENDING".equals(i.status))
                            .findFirst()
                            .orElse(null);
                }
                if (match == null) return emptyRs();
                return singleRowRs(Map.of("id", match.id));
            }
            if (sql.contains("WHERE ti.id = ?")) {
                long invId = (Long) params.get(0);
                InvitationRow row;
                synchronized (this) {
                    row = invitations.get(invId);
                }
                if (row == null) return emptyRs();
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("id", row.id);
                map.put("project_id", row.projectId);
                map.put("project_title", projects.get(row.projectId).title);
                map.put("sender_id", row.senderId);
                map.put("sender_name", "Sender");
                map.put("recipient_id", row.recipientId);
                map.put("recipient_name", "Recipient");
                map.put("proposed_role", row.role);
                map.put("message", "");
                map.put("match_score_snapshot", 90.0);
                map.put("status", row.status);
                map.put("created_at", null);
                map.put("responded_at", null);
                return singleRowRs(map);
            }
            return emptyRs();
        }

        private int executeUpdate(String sql, List<Object> params, boolean autoCommit,
                                  List<Runnable> stagedWork, long[] lastGenId) throws SQLException {
            Runnable action = null;
            if (sql.contains("INSERT INTO team_invitations")) {
                long projId = (Long) params.get(0);
                long senderId = (Long) params.get(1);
                long recId = (Long) params.get(2);
                String role = (String) params.get(3);
                long id;
                synchronized (this) {
                    id = ++invSeq;
                }
                lastGenId[0] = id;
                action = () -> invitations.put(id, new InvitationRow(id, projId, senderId, recId, role, "PENDING"));
            } else if (sql.contains("UPDATE team_invitations SET status = 'ACCEPTED'")) {
                long invId = (Long) params.get(0);
                action = () -> invitations.get(invId).status = "ACCEPTED";
            } else if (sql.contains("INSERT INTO project_members")) {
                if (failOnMemberInsert.get()) {
                    throw new SQLException("Simulated constraint/IO failure on project_members insert");
                }
                long projId = (Long) params.get(0);
                long studentId = (Long) params.get(1);
                String role = (String) params.get(2);
                action = () -> members.add(new MemberRow(projId, studentId, role));
            } else if (sql.contains("UPDATE projects SET status = 'IN_PROGRESS'")) {
                long projId = (Long) params.get(0);
                action = () -> projects.get(projId).status = "IN_PROGRESS";
            } else if (sql.contains("UPDATE team_invitations SET status = 'CANCELLED'")) {
                long invId = (Long) params.get(0);
                long senderId = (Long) params.get(1);
                InvitationRow row;
                synchronized (this) {
                    row = invitations.get(invId);
                }
                if (row == null) return 0;
                row.lock.lock();
                try {
                    if (row.senderId != senderId || !"PENDING".equals(row.status)) {
                        return 0;
                    }
                    row.status = "CANCELLED";
                    return 1;
                } finally {
                    row.lock.unlock();
                }
            }

            if (action != null) {
                if (autoCommit) {
                    synchronized (this) {
                        action.run();
                    }
                } else {
                    stagedWork.add(action);
                }
            }
            return 1;
        }

        private ResultSet emptyRs() {
            return (ResultSet) Proxy.newProxyInstance(
                    ResultSet.class.getClassLoader(),
                    new Class<?>[]{ResultSet.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "next" -> false;
                        case "close" -> null;
                        default -> null;
                    }
            );
        }

        private ResultSet countRs(int count) {
            AtomicInteger idx = new AtomicInteger(0);
            return (ResultSet) Proxy.newProxyInstance(
                    ResultSet.class.getClassLoader(),
                    new Class<?>[]{ResultSet.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "next" -> idx.getAndIncrement() == 0;
                        case "getInt" -> count;
                        case "close" -> null;
                        default -> null;
                    }
            );
        }

        private ResultSet singleKeyRs(long key) {
            AtomicInteger idx = new AtomicInteger(0);
            return (ResultSet) Proxy.newProxyInstance(
                    ResultSet.class.getClassLoader(),
                    new Class<?>[]{ResultSet.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "next" -> idx.getAndIncrement() == 0;
                        case "getLong" -> key;
                        case "close" -> null;
                        default -> null;
                    }
            );
        }

        private ResultSet singleRowRs(Map<String, Object> values) {
            AtomicInteger idx = new AtomicInteger(0);
            return (ResultSet) Proxy.newProxyInstance(
                    ResultSet.class.getClassLoader(),
                    new Class<?>[]{ResultSet.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "next" -> idx.getAndIncrement() == 0;
                        case "getLong" -> ((Number) values.get(a[0])).longValue();
                        case "getInt" -> ((Number) values.get(a[0])).intValue();
                        case "getDouble" -> ((Number) values.get(a[0])).doubleValue();
                        case "getString" -> (String) values.get(a[0]);
                        case "getTimestamp" -> values.get(a[0]);
                        case "close" -> null;
                        default -> null;
                    }
            );
        }
    }
}
