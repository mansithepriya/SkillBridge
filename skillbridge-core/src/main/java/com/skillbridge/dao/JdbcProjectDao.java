package com.skillbridge.dao;

import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectMember;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.service.ResourceNotFoundException;
import com.skillbridge.service.SkillBridgeException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class JdbcProjectDao implements ProjectDao {

    private final ConnectionProvider connectionProvider;
    private final StudentDao studentDao;

    public JdbcProjectDao(ConnectionProvider connectionProvider, StudentDao studentDao) {
        this.connectionProvider = connectionProvider;
        this.studentDao = studentDao;
    }

    @Override
    public Project create(Project project) {
        String insertProjectSql = """
                INSERT INTO projects (owner_id, title, description, category, status, max_team_size, deadline_weeks)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        String insertLeaderSql = "INSERT INTO project_members (project_id, student_id, project_role) VALUES (?, ?, 'Project Lead')";
        try (Connection conn = connectionProvider.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(insertProjectSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, project.getOwnerId());
                    ps.setString(2, project.getTitle());
                    ps.setString(3, project.getDescription());
                    ps.setString(4, project.getCategory());
                    ps.setString(5, project.getStatus().name());
                    ps.setInt(6, project.getMaxTeamSize());
                    ps.setInt(7, project.getDeadlineWeeks());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) {
                            project.setId(keys.getLong(1));
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(insertLeaderSql)) {
                    ps.setLong(1, project.getId());
                    ps.setLong(2, project.getOwnerId());
                    ps.executeUpdate();
                }
                conn.commit();
                return findById(project.getId()).orElse(project);
            } catch (SQLException | RuntimeException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to create project: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void update(Project project) {
        String sql = """
                UPDATE projects
                SET title = ?, description = ?, category = ?, status = ?, max_team_size = ?, deadline_weeks = ?
                WHERE id = ?
                """;
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, project.getTitle());
            ps.setString(2, project.getDescription());
            ps.setString(3, project.getCategory());
            ps.setString(4, project.getStatus().name());
            ps.setInt(5, project.getMaxTeamSize());
            ps.setInt(6, project.getDeadlineWeeks());
            ps.setLong(7, project.getId());
            if (ps.executeUpdate() == 0) {
                throw new ResourceNotFoundException("Project not found (id=" + project.getId() + ").");
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to update project: " + ex.getMessage(), ex);
        }
    }

    @Override
    public Optional<Project> findById(long id) {
        return findAllWithDetails().stream()
                .filter(p -> p.getId() == id)
                .findFirst();
    }

    @Override
    public List<Project> findAllWithDetails() {
        String projectsSql = """
                SELECT p.*, s.full_name AS owner_name
                FROM projects p
                JOIN students s ON p.owner_id = s.id
                ORDER BY p.created_at DESC, p.id DESC
                """;
        String reqsSql = """
                SELECT psr.project_id, psr.min_proficiency, psr.weight, psr.mandatory,
                       sk.id AS skill_id, sk.name, sk.category, sk.description
                FROM project_skill_requirements psr
                JOIN skills sk ON psr.skill_id = sk.id
                ORDER BY psr.mandatory DESC, psr.weight DESC, sk.name
                """;
        String membersSql = "SELECT project_id, student_id, project_role, joined_at FROM project_members ORDER BY joined_at";

        Map<Long, Student> studentsById = new HashMap<>();
        for (Student st : studentDao.findAllWithSkills()) {
            studentsById.put(st.getId(), st);
        }

        List<Project> projects = new ArrayList<>();
        Map<Long, Project> projectById = new HashMap<>();

        try (Connection conn = connectionProvider.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(projectsSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Project p = mapProject(rs);
                    projects.add(p);
                    projectById.put(p.getId(), p);
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(reqsSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Project p = projectById.get(rs.getLong("project_id"));
                    if (p != null) {
                        Skill sk = new Skill(
                                rs.getLong("skill_id"),
                                rs.getString("name"),
                                rs.getString("category"),
                                rs.getString("description")
                        );
                        p.getRequirements().add(new ProjectSkillRequirement(
                                p.getId(),
                                sk,
                                rs.getInt("min_proficiency"),
                                rs.getDouble("weight"),
                                rs.getBoolean("mandatory")
                        ));
                    }
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(membersSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Project p = projectById.get(rs.getLong("project_id"));
                    Student memberStudent = studentsById.get(rs.getLong("student_id"));
                    if (p != null && memberStudent != null) {
                        Timestamp joinedTs = rs.getTimestamp("joined_at");
                        p.getMembers().add(new ProjectMember(
                                p.getId(),
                                memberStudent,
                                rs.getString("project_role"),
                                joinedTs != null ? joinedTs.toLocalDateTime() : null
                        ));
                    }
                }
            }
            return projects;
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to load projects: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void upsertRequirement(ProjectSkillRequirement req) {
        String sql = """
                INSERT INTO project_skill_requirements (project_id, skill_id, min_proficiency, weight, mandatory)
                VALUES (?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE min_proficiency = VALUES(min_proficiency),
                                        weight = VALUES(weight),
                                        mandatory = VALUES(mandatory)
                """;
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, req.getProjectId());
            ps.setLong(2, req.getSkill().getId());
            ps.setInt(3, req.getMinProficiency());
            ps.setDouble(4, req.getWeight());
            ps.setBoolean(5, req.isMandatory());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to save project requirement: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void removeRequirement(long projectId, long skillId) {
        String sql = "DELETE FROM project_skill_requirements WHERE project_id = ? AND skill_id = ?";
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, projectId);
            ps.setLong(2, skillId);
            if (ps.executeUpdate() == 0) {
                throw new ResourceNotFoundException(
                        "Project skill requirement not found (projectId=" + projectId + ", skillId=" + skillId + ").");
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to remove project requirement: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void addMember(long projectId, long studentId, String role) {
        String sql = "INSERT IGNORE INTO project_members (project_id, student_id, project_role) VALUES (?, ?, ?)";
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, projectId);
            ps.setLong(2, studentId);
            ps.setString(3, role == null || role.isBlank() ? "Contributor" : role);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to add project member: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void deleteById(long projectId) {
        String sql = "DELETE FROM projects WHERE id = ?";
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, projectId);
            if (ps.executeUpdate() == 0) {
                throw new ResourceNotFoundException("Project not found (id=" + projectId + ").");
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to delete project: " + ex.getMessage(), ex);
        }
    }

    private Project mapProject(ResultSet rs) throws SQLException {
        Project p = new Project();
        p.setId(rs.getLong("id"));
        p.setOwnerId(rs.getLong("owner_id"));
        p.setOwnerName(rs.getString("owner_name"));
        p.setTitle(rs.getString("title"));
        p.setDescription(rs.getString("description"));
        p.setCategory(rs.getString("category"));
        p.setStatus(Project.ProjectStatus.valueOf(rs.getString("status")));
        p.setMaxTeamSize(rs.getInt("max_team_size"));
        p.setDeadlineWeeks(rs.getInt("deadline_weeks"));
        Timestamp ts = rs.getTimestamp("created_at");
        if (ts != null) {
            p.setCreatedAt(ts.toLocalDateTime());
        }
        return p;
    }
}
