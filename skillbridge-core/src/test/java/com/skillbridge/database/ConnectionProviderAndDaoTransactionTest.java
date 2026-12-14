package com.skillbridge.database;

import com.skillbridge.dao.JdbcInvitationDao;
import com.skillbridge.dao.JdbcProjectDao;
import com.skillbridge.dao.JdbcSkillDao;
import com.skillbridge.dao.JdbcStudentDao;
import com.skillbridge.model.Project;
import com.skillbridge.service.AuthorizationException;
import com.skillbridge.service.ResourceNotFoundException;
import com.skillbridge.service.SkillBridgeException;
import com.zaxxer.hikari.HikariConfig;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectionProviderAndDaoTransactionTest {

    @Test
    void dataSourceConnectionProviderRejectsNullAndMissingCredentialsAndMapsHikariConfig() {
        assertThrows(NullPointerException.class, () -> new DataSourceConnectionProvider(null));
        assertThrows(IllegalArgumentException.class, () ->
                DataSourceConnectionProvider.buildHikariConfig(new DatabaseConfig("", "user", "pass")));
        assertThrows(IllegalArgumentException.class, () ->
                DataSourceConnectionProvider.buildHikariConfig(new DatabaseConfig("jdbc:mysql://host:3306/db", "", "pass")));

        DatabaseConfig cfg = new DatabaseConfig("jdbc:mysql://db.example:3307/skillbridge", "app_user", "secret");
        HikariConfig hikari = DataSourceConnectionProvider.buildHikariConfig(cfg);
        assertEquals("jdbc:mysql://db.example:3307/skillbridge", hikari.getJdbcUrl());
        assertEquals("app_user", hikari.getUsername());
        assertEquals("secret", hikari.getPassword());
        assertEquals("SkillBridgeHikariPool", hikari.getPoolName());
        assertEquals(10, hikari.getMaximumPoolSize());
    }

    @Test
    void databaseConnectionManagerSupportsDataSourceAndDriverManagerValidation() throws SQLException {
        DatabaseConnectionManager missingCreds = new DatabaseConnectionManager(
                new DatabaseConfig(DatabaseConfig.DEFAULT_URL, "", ""));
        assertThrows(SQLException.class, missingCreds::getConnection);
        assertFalse(missingCreds.isAvailable());
        assertTrue(missingCreds.testConnectivity().startsWith("Disconnected:"));

        RecordingJdbcHarness harness = new RecordingJdbcHarness();
        DatabaseConnectionManager dsManager = new DatabaseConnectionManager(harness.dataSource);
        assertTrue(dsManager.isAvailable());
        assertEquals("Connected: MySQL 8.4.13 (skillbridge)", dsManager.testConnectivity());
        assertEquals(2, harness.connectionsOpened.get());
        assertEquals(2, harness.connectionsClosed.get());
        assertThrows(IllegalStateException.class, () ->
                dsManager.reloadConfig(new DatabaseConfig("jdbc:mysql://h:3306/d", "u", "p")));
    }

    @Test
    void daosAcquireAndCloseConnectionsOnSuccessAndFailure() {
        RecordingJdbcHarness harness = new RecordingJdbcHarness();
        ConnectionProvider provider = new DataSourceConnectionProvider(harness.dataSource);

        JdbcSkillDao skillDao = new JdbcSkillDao(provider);
        JdbcStudentDao studentDao = new JdbcStudentDao(provider);
        JdbcProjectDao projectDao = new JdbcProjectDao(provider, studentDao);
        JdbcInvitationDao invitationDao = new JdbcInvitationDao(provider);

        assertTrue(skillDao.findAll().isEmpty());
        assertTrue(studentDao.findById(99L).isEmpty());

        Project p = new Project(1L, 1L, "Test", "Desc", "CS", Project.ProjectStatus.OPEN, 4, 8);
        projectDao.update(p);
        invitationDao.rejectInvitation(10L, 1L);

        assertEquals(4, harness.connectionsOpened.get());
        assertEquals(4, harness.connectionsClosed.get());

        // Even when PreparedStatement throws SQLException, connection must still close
        harness.failOnExecuteUpdate.set(true);
        assertThrows(SkillBridgeException.class, () -> invitationDao.rejectInvitation(10L, 1L));
        assertEquals(5, harness.connectionsOpened.get());
        assertEquals(5, harness.connectionsClosed.get());
    }

    @Test
    void projectDaoCreateCommitsOnSuccessAndRollsBackOnFailure() {
        RecordingJdbcHarness harness = new RecordingJdbcHarness();
        harness.generatedKeyValue = 42L;
        ConnectionProvider provider = new DataSourceConnectionProvider(harness.dataSource);
        JdbcStudentDao studentDao = new JdbcStudentDao(provider);
        JdbcProjectDao projectDao = new JdbcProjectDao(provider, studentDao);

        Project project = new Project(0L, 7L, "Smart Planner", "Desc", "EdTech", Project.ProjectStatus.OPEN, 4, 8);
        Project created = projectDao.create(project);

        assertEquals(42L, created.getId());
        assertTrue(harness.txEvents.contains("autoCommit=false"));
        assertTrue(harness.txEvents.contains("commit"));
        assertTrue(harness.txEvents.contains("autoCommit=true"));
        assertFalse(harness.txEvents.contains("rollback"));
        assertEquals(harness.connectionsOpened.get(), harness.connectionsClosed.get());

        // Now fail on the second statement (project_members insert) -> must rollback & restore autoCommit & close
        harness.txEvents.clear();
        harness.executeUpdateCalls = 0;
        harness.failOnNthExecuteUpdate = 2;
        assertThrows(SkillBridgeException.class, () -> projectDao.create(project));
        assertTrue(harness.txEvents.contains("autoCommit=false"));
        assertTrue(harness.txEvents.contains("rollback"));
        assertFalse(harness.txEvents.contains("commit"));
        assertTrue(harness.txEvents.contains("autoCommit=true"));
        assertEquals(harness.connectionsOpened.get(), harness.connectionsClosed.get());
    }

    @Test
    void invitationDaoAcceptCommitsAndRollsBackOnBusinessOrSqlErrors() {
        RecordingJdbcHarness harness = new RecordingJdbcHarness();
        ConnectionProvider provider = new DataSourceConnectionProvider(harness.dataSource);
        JdbcInvitationDao invitationDao = new JdbcInvitationDao(provider);

        // Missing invitation row -> throws ResourceNotFoundException and rolls back + restores autoCommit + closes
        assertThrows(ResourceNotFoundException.class, () -> invitationDao.acceptInvitation(999L, 1L));
        assertTrue(harness.txEvents.contains("autoCommit=false"));
        assertTrue(harness.txEvents.contains("rollback"));
        assertTrue(harness.txEvents.contains("autoCommit=true"));
        assertEquals(harness.connectionsOpened.get(), harness.connectionsClosed.get());

        // Wrong recipient -> throws AuthorizationException and rolls back
        harness.txEvents.clear();
        harness.acceptRowPresent = true;
        harness.acceptRowRecipientId = 2L;
        assertThrows(AuthorizationException.class, () -> invitationDao.acceptInvitation(1L, 99L));
        assertTrue(harness.txEvents.contains("rollback"));
        assertTrue(harness.txEvents.contains("autoCommit=true"));

        // Valid PENDING row for matching recipient -> commits cleanly
        harness.txEvents.clear();
        invitationDao.acceptInvitation(1L, 2L);
        assertTrue(harness.txEvents.contains("autoCommit=false"));
        assertTrue(harness.txEvents.contains("commit"));
        assertTrue(harness.txEvents.contains("autoCommit=true"));
        assertFalse(harness.txEvents.contains("rollback"));
        assertEquals(harness.connectionsOpened.get(), harness.connectionsClosed.get());

        // Reject/Cancel returning 0 affected rows -> throws ResourceNotFoundException when lookup finds nothing
        harness.acceptRowPresent = false;
        harness.forceZeroUpdate = true;
        assertThrows(ResourceNotFoundException.class, () -> invitationDao.rejectInvitation(999L, 2L));
        assertThrows(ResourceNotFoundException.class, () -> invitationDao.cancelInvitation(999L, 1L));
    }

    private static class RecordingJdbcHarness {
        final AtomicInteger connectionsOpened = new AtomicInteger();
        final AtomicInteger connectionsClosed = new AtomicInteger();
        final AtomicBoolean failOnExecuteUpdate = new AtomicBoolean(false);
        final List<String> txEvents = new ArrayList<>();
        int failOnNthExecuteUpdate = -1;
        int executeUpdateCalls = 0;
        long generatedKeyValue = 1L;
        boolean acceptRowPresent = false;
        long acceptRowRecipientId = 2L;
        boolean forceZeroUpdate = false;

        final DataSource dataSource = (DataSource) Proxy.newProxyInstance(
                DataSource.class.getClassLoader(),
                new Class<?>[]{DataSource.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getConnection" -> newConnectionProxy();
                    default -> null;
                }
        );

        private Connection newConnectionProxy() {
            connectionsOpened.incrementAndGet();
            AtomicBoolean closed = new AtomicBoolean(false);
            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "prepareStatement" -> newPreparedStatementProxy((String) args[0]);
                        case "setAutoCommit" -> {
                            txEvents.add("autoCommit=" + args[0]);
                            yield null;
                        }
                        case "commit" -> {
                            txEvents.add("commit");
                            yield null;
                        }
                        case "rollback" -> {
                            txEvents.add("rollback");
                            yield null;
                        }
                        case "isValid" -> !closed.get();
                        case "getCatalog" -> "skillbridge";
                        case "getMetaData" -> newMetaDataProxy();
                        case "close" -> {
                            if (closed.compareAndSet(false, true)) {
                                connectionsClosed.incrementAndGet();
                            }
                            yield null;
                        }
                        case "isClosed" -> closed.get();
                        default -> null;
                    }
            );
        }

        private DatabaseMetaData newMetaDataProxy() {
            return (DatabaseMetaData) Proxy.newProxyInstance(
                    DatabaseMetaData.class.getClassLoader(),
                    new Class<?>[]{DatabaseMetaData.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getDatabaseProductName" -> "MySQL";
                        case "getDatabaseProductVersion" -> "8.4.13";
                        default -> null;
                    }
            );
        }

        private PreparedStatement newPreparedStatementProxy(String sql) {
            return (PreparedStatement) Proxy.newProxyInstance(
                    PreparedStatement.class.getClassLoader(),
                    new Class<?>[]{PreparedStatement.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "executeQuery" -> newResultSetProxy(sql);
                        case "executeUpdate" -> {
                            executeUpdateCalls++;
                            if (failOnExecuteUpdate.get()
                                    || (failOnNthExecuteUpdate > 0 && executeUpdateCalls == failOnNthExecuteUpdate)) {
                                failOnNthExecuteUpdate = -1;
                                throw new SQLException("Simulated SQL failure");
                            }
                            yield forceZeroUpdate ? 0 : 1;
                        }
                        case "getGeneratedKeys" -> newKeysResultSetProxy();
                        case "close" -> null;
                        default -> null;
                    }
            );
        }

        private ResultSet newKeysResultSetProxy() {
            AtomicInteger idx = new AtomicInteger(0);
            return (ResultSet) Proxy.newProxyInstance(
                    ResultSet.class.getClassLoader(),
                    new Class<?>[]{ResultSet.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "next" -> idx.getAndIncrement() == 0;
                        case "getLong" -> generatedKeyValue;
                        case "close" -> null;
                        default -> null;
                    }
            );
        }

        private ResultSet newResultSetProxy(String sql) {
            AtomicInteger idx = new AtomicInteger(0);
            String s = sql == null ? "" : sql;
            boolean isInvLookup = s.contains("FROM team_invitations");
            boolean isProjectLock = s.contains("FROM projects");
            boolean isExistingMemberCheck = s.contains("FROM project_members") && s.contains("student_id = ?");
            boolean isMemberCount = s.contains("FROM project_members") && !isExistingMemberCheck;
            return (ResultSet) Proxy.newProxyInstance(
                    ResultSet.class.getClassLoader(),
                    new Class<?>[]{ResultSet.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "next" -> {
                            boolean first = idx.getAndIncrement() == 0;
                            if (!first) yield false;
                            if (isInvLookup) yield acceptRowPresent;
                            yield acceptRowPresent && (isProjectLock || isExistingMemberCheck || isMemberCount);
                        }
                        case "getLong" -> {
                            String col = args[0] instanceof String name ? name : "";
                            if ("recipient_id".equals(col)) yield acceptRowRecipientId;
                            yield 10L;
                        }
                        case "getInt" -> {
                            String col = args[0] instanceof String name ? name : "";
                            if ("max_team_size".equals(col)) yield 4;
                            if (isExistingMemberCheck) yield 0;
                            if (isMemberCount) yield 1;
                            yield 1;
                        }
                        case "getString" -> {
                            String col = args[0] instanceof String name ? name : "";
                            if ("status".equals(col)) yield isProjectLock ? "OPEN" : "PENDING";
                            if ("proposed_role".equals(col)) yield "Backend";
                            yield "";
                        }
                        case "close" -> null;
                        default -> null;
                    }
            );
        }
    }
}
