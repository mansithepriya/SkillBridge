package com.skillbridge.database;

import com.skillbridge.service.PasswordHasher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Initializes the SkillBridge MySQL schema and seeds realistic academic demo data if empty.
 */
public class SchemaInitializer {

    private final ConnectionProvider connectionProvider;

    public SchemaInitializer(ConnectionProvider connectionProvider) {
        this.connectionProvider = connectionProvider;
    }

    public void initializeSchemaAndSeed() throws SQLException, IOException {
        ensureSkillBridgeDatabaseExists();
        try (Connection conn = connectionProvider.getConnection()) {
            executeSqlScript(conn, resolveDatabaseScript("schema.sql"));
            executeSqlScript(conn, resolveDatabaseScript("seed.sql"));
            seedDemoUsersAndProjectsIfEmpty(conn);
        }
    }

    private Path resolveDatabaseScript(String filename) {
        Path direct = Paths.get("database", filename);
        if (Files.exists(direct)) {
            return direct;
        }
        Path parent = Paths.get("..", "database", filename);
        return Files.exists(parent) ? parent : direct;
    }

    private void ensureSkillBridgeDatabaseExists() throws SQLException {
        if (!(connectionProvider instanceof DatabaseConnectionManager mgr) || mgr.getConfig() == null) {
            return;
        }
        DatabaseConfig cfg = mgr.getConfig();
        String url = cfg.getUrl();
        if (url == null || url.isBlank() || url.contains("createDatabaseIfNotExist=true")) {
            return;
        }
        String separator = url.contains("?") ? "&" : "?";
        DatabaseConfig bootstrapCfg = new DatabaseConfig(
                url + separator + "createDatabaseIfNotExist=true",
                cfg.getUser(),
                cfg.getPassword()
        );
        try (Connection conn = new DatabaseConnectionManager(bootstrapCfg).getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE DATABASE IF NOT EXISTS skillbridge CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        }
    }

    private void executeSqlScript(Connection conn, Path scriptPath) throws IOException, SQLException {
        if (!Files.exists(scriptPath)) {
            return;
        }
        String raw = Files.readString(scriptPath);
        StringBuilder cleaned = new StringBuilder();
        for (String line : raw.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("--") && !trimmed.isEmpty()) {
                cleaned.append(line).append('\n');
            }
        }
        try (Statement stmt = conn.createStatement()) {
            for (String statement : cleaned.toString().split(";")) {
                String sql = statement.trim();
                if (!sql.isEmpty()) {
                    stmt.execute(sql);
                }
            }
        }
    }

    private void seedDemoUsersAndProjectsIfEmpty(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM students")) {
            if (rs.next() && rs.getInt(1) > 0) {
                return;
            }
        }

        conn.setAutoCommit(false);
        try {
            String demoHash = PasswordHasher.hash("SkillBridge@2026");

            long aaravId = insertStudent(conn, "Aarav Sharma", "aarav@skillbridge.edu", demoHash,
                    "Computer Science", 3, 15, "Backend Architect",
                    "Focused on Java 21, distributed backends, and relational database modeling.");
            long priyaId = insertStudent(conn, "Priya Nair", "priya@skillbridge.edu", demoHash,
                    "Computer Science", 4, 14, "Frontend & UX Lead",
                    "Builds accessible JavaFX and React interfaces with strong design systems.");
            long rohanId = insertStudent(conn, "Rohan Verma", "rohan@skillbridge.edu", demoHash,
                    "Data Science", 3, 18, "ML Engineer",
                    "Works on Python predictive pipelines, NLP, and model evaluation.");
            long meeraId = insertStudent(conn, "Meera Iyer", "meera@skillbridge.edu", demoHash,
                    "Software Engineering", 4, 12, "Full-Stack & QA Engineer",
                    "Passionate about REST APIs, JUnit test automation, and Docker workflows.");
            long kabirId = insertStudent(conn, "Kabir Patel", "kabir@skillbridge.edu", demoHash,
                    "Information Technology", 2, 20, "DevOps & Systems Developer",
                    "Automates builds, database migrations, and containerized deployments.");

            // Map skills by name
            long java = skillId(conn, "Java");
            long javafx = skillId(conn, "JavaFX");
            long mysql = skillId(conn, "MySQL");
            long python = skillId(conn, "Python");
            long ml = skillId(conn, "Machine Learning");
            long react = skillId(conn, "React");
            long rest = skillId(conn, "REST APIs");
            long docker = skillId(conn, "Docker");
            long ux = skillId(conn, "UI/UX Design");
            long git = skillId(conn, "Git");
            long dsa = skillId(conn, "Data Structures & Algorithms");
            long junit = skillId(conn, "Unit Testing (JUnit)");

            // Aarav: Java(5), MySQL(4), REST(4), DSA(4), Git(4), JUnit(3)
            addStudentSkill(conn, aaravId, java, 5, 2.5);
            addStudentSkill(conn, aaravId, mysql, 4, 2.0);
            addStudentSkill(conn, aaravId, rest, 4, 1.5);
            addStudentSkill(conn, aaravId, dsa, 4, 2.0);
            addStudentSkill(conn, aaravId, git, 4, 2.0);
            addStudentSkill(conn, aaravId, junit, 3, 1.0);

            // Priya: JavaFX(5), UI/UX(5), React(4), Java(3), Git(4)
            addStudentSkill(conn, priyaId, javafx, 5, 2.0);
            addStudentSkill(conn, priyaId, ux, 5, 2.5);
            addStudentSkill(conn, priyaId, react, 4, 2.0);
            addStudentSkill(conn, priyaId, java, 3, 1.5);
            addStudentSkill(conn, priyaId, git, 4, 2.0);

            // Rohan: Python(5), ML(5), MySQL(3), DSA(4), Docker(2)
            addStudentSkill(conn, rohanId, python, 5, 3.0);
            addStudentSkill(conn, rohanId, ml, 5, 2.5);
            addStudentSkill(conn, rohanId, mysql, 3, 1.5);
            addStudentSkill(conn, rohanId, dsa, 4, 2.0);
            addStudentSkill(conn, rohanId, docker, 2, 1.0);

            // Meera: Java(4), JUnit(5), REST(4), MySQL(4), Docker(3), Git(4)
            addStudentSkill(conn, meeraId, java, 4, 2.0);
            addStudentSkill(conn, meeraId, junit, 5, 2.5);
            addStudentSkill(conn, meeraId, rest, 4, 2.0);
            addStudentSkill(conn, meeraId, mysql, 4, 2.0);
            addStudentSkill(conn, meeraId, docker, 3, 1.5);
            addStudentSkill(conn, meeraId, git, 4, 2.0);

            // Kabir: Docker(5), Git(5), Python(3), REST(3), MySQL(3)
            addStudentSkill(conn, kabirId, docker, 5, 2.0);
            addStudentSkill(conn, kabirId, git, 5, 2.5);
            addStudentSkill(conn, kabirId, python, 3, 1.5);
            addStudentSkill(conn, kabirId, rest, 3, 1.0);
            addStudentSkill(conn, kabirId, mysql, 3, 1.0);

            // Projects
            long p1 = insertProject(conn, aaravId,
                    "Campus AI Study Planner",
                    "Desktop & API platform that schedules adaptive study sessions using student deadlines and spaced-repetition analytics.",
                    "EdTech & AI", "OPEN", 4, 10);
            addMember(conn, p1, aaravId, "Project Lead & Backend");
            addReq(conn, p1, java, 4, 4.0, true);
            addReq(conn, p1, javafx, 4, 3.5, true);
            addReq(conn, p1, mysql, 3, 3.0, false);
            addReq(conn, p1, ml, 3, 3.0, false);
            addReq(conn, p1, ux, 3, 2.0, false);

            long p2 = insertProject(conn, rohanId,
                    "Smart Energy Anomaly Monitor",
                    "Real-time campus power telemetry dashboard detecting anomalous consumption spikes with Python ML and REST services.",
                    "Sustainability / Data", "OPEN", 4, 8);
            addMember(conn, p2, rohanId, "ML Lead");
            addReq(conn, p2, python, 4, 4.5, true);
            addReq(conn, p2, ml, 4, 4.0, true);
            addReq(conn, p2, react, 3, 3.0, false);
            addReq(conn, p2, docker, 3, 2.5, false);
            addReq(conn, p2, mysql, 3, 2.0, false);

            long p3 = insertProject(conn, priyaId,
                    "Peer Code Review Studio",
                    "Interactive code review and rubric grading desktop workspace built with JavaFX, Git integration, and automated JUnit checks.",
                    "Developer Tools", "OPEN", 3, 6);
            addMember(conn, p3, priyaId, "UI/UX & JavaFX Lead");
            addReq(conn, p3, java, 4, 4.0, true);
            addReq(conn, p3, junit, 4, 3.5, true);
            addReq(conn, p3, git, 4, 3.0, false);
            addReq(conn, p3, rest, 3, 2.5, false);

            // Seed one pending invitation for Aarav and one for Priya so Invitations tab is immediately rich
            insertInvitation(conn, p2, rohanId, aaravId, "Backend & Database Engineer",
                    "Your MySQL and REST API background would round out our telemetry ingestion pipeline.", 78.5);
            insertInvitation(conn, p1, aaravId, priyaId, "JavaFX & UI Lead",
                    "Would love your JavaFX and UI/UX expertise to design the interactive study planner views.", 91.2);

            conn.commit();
        } catch (SQLException ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private long insertStudent(Connection conn, String name, String email, String hash, String dept,
                               int year, int hours, String role, String bio) throws SQLException {
        String sql = "INSERT INTO students (full_name, email, password_hash, department, academic_year, availability_hours, preferred_role, bio) VALUES (?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, email);
            ps.setString(3, hash);
            ps.setString(4, dept);
            ps.setInt(5, year);
            ps.setInt(6, hours);
            ps.setString(7, role);
            ps.setString(8, bio);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private long skillId(Connection conn, String name) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM skills WHERE name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        }
        throw new SQLException("Expected seed skill missing: " + name);
    }

    private void addStudentSkill(Connection conn, long studentId, long skillId, int level, double years) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO student_skills (student_id, skill_id, proficiency_level, years_experience) VALUES (?,?,?,?)")) {
            ps.setLong(1, studentId);
            ps.setLong(2, skillId);
            ps.setInt(3, level);
            ps.setDouble(4, years);
            ps.executeUpdate();
        }
    }

    private long insertProject(Connection conn, long ownerId, String title, String desc, String cat,
                               String status, int maxTeamSize, int deadlineWeeks) throws SQLException {
        String sql = "INSERT INTO projects (owner_id, title, description, category, status, max_team_size, deadline_weeks) VALUES (?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, ownerId);
            ps.setString(2, title);
            ps.setString(3, desc);
            ps.setString(4, cat);
            ps.setString(5, status);
            ps.setInt(6, maxTeamSize);
            ps.setInt(7, deadlineWeeks);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private void addMember(Connection conn, long projectId, long studentId, String role) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO project_members (project_id, student_id, project_role) VALUES (?,?,?)")) {
            ps.setLong(1, projectId);
            ps.setLong(2, studentId);
            ps.setString(3, role);
            ps.executeUpdate();
        }
    }

    private void addReq(Connection conn, long projectId, long skillId, int minLevel, double weight, boolean mandatory) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO project_skill_requirements (project_id, skill_id, min_proficiency, weight, mandatory) VALUES (?,?,?,?,?)")) {
            ps.setLong(1, projectId);
            ps.setLong(2, skillId);
            ps.setInt(3, minLevel);
            ps.setDouble(4, weight);
            ps.setBoolean(5, mandatory);
            ps.executeUpdate();
        }
    }

    private void insertInvitation(Connection conn, long projectId, long senderId, long recipientId,
                                  String role, String msg, double score) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO team_invitations (project_id, sender_id, recipient_id, proposed_role, message, match_score_snapshot, status) VALUES (?,?,?,?,?,?, 'PENDING')")) {
            ps.setLong(1, projectId);
            ps.setLong(2, senderId);
            ps.setLong(3, recipientId);
            ps.setString(4, role);
            ps.setString(5, msg);
            ps.setDouble(6, score);
            ps.executeUpdate();
        }
    }
}
