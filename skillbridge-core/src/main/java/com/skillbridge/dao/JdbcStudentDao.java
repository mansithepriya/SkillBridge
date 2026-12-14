package com.skillbridge.dao;

import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.service.SkillBridgeException;
import com.skillbridge.service.ValidationException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class JdbcStudentDao implements StudentDao {

    private final ConnectionProvider connectionProvider;

    public JdbcStudentDao(ConnectionProvider connectionProvider) {
        this.connectionProvider = connectionProvider;
    }

    @Override
    public Student create(Student student) {
        String sql = """
                INSERT INTO students (full_name, email, password_hash, department, academic_year,
                                      availability_hours, preferred_role, bio)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, student.getFullName());
            ps.setString(2, student.getEmail().toLowerCase());
            ps.setString(3, student.getPasswordHash());
            ps.setString(4, student.getDepartment());
            ps.setInt(5, student.getAcademicYear());
            ps.setInt(6, student.getAvailabilityHours());
            ps.setString(7, student.getPreferredRole());
            ps.setString(8, student.getBio());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    student.setId(keys.getLong(1));
                }
            }
            return student;
        } catch (SQLException ex) {
            if (isDuplicateEmailViolation(ex)) {
                throw new ValidationException("An account with this email already exists.");
            }
            throw new SkillBridgeException("Failed to register student: " + ex.getMessage(), ex);
        }
    }

    private static boolean isDuplicateEmailViolation(SQLException ex) {
        boolean integrityError = ex instanceof SQLIntegrityConstraintViolationException
                || "23000".equals(ex.getSQLState())
                || ex.getErrorCode() == 1062;
        if (!integrityError) {
            return false;
        }
        String message = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase();
        boolean duplicateEntry = ex.getErrorCode() == 1062
                || message.contains("duplicate entry")
                || message.contains("unique");
        return duplicateEntry && message.contains("email");
    }

    @Override
    public void updateProfile(Student student) {
        String sql = """
                UPDATE students
                SET full_name = ?, department = ?, academic_year = ?,
                    availability_hours = ?, preferred_role = ?, bio = ?
                WHERE id = ?
                """;
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, student.getFullName());
            ps.setString(2, student.getDepartment());
            ps.setInt(3, student.getAcademicYear());
            ps.setInt(4, student.getAvailabilityHours());
            ps.setString(5, student.getPreferredRole());
            ps.setString(6, student.getBio());
            ps.setLong(7, student.getId());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to update student profile: " + ex.getMessage(), ex);
        }
    }

    @Override
    public Optional<Student> findById(long id) {
        String sql = "SELECT * FROM students WHERE id = ?";
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                Student s = mapStudent(rs);
                s.setSkills(loadSkillsForStudent(conn, s.getId()));
                return Optional.of(s);
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to load student: " + ex.getMessage(), ex);
        }
    }

    @Override
    public Optional<Student> findByEmail(String email) {
        String sql = "SELECT * FROM students WHERE LOWER(email) = LOWER(?)";
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                Student s = mapStudent(rs);
                s.setSkills(loadSkillsForStudent(conn, s.getId()));
                return Optional.of(s);
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to find student by email: " + ex.getMessage(), ex);
        }
    }

    @Override
    public List<Student> findAllWithSkills() {
        String studentsSql = "SELECT * FROM students ORDER BY full_name";
        String skillsSql = """
                SELECT ss.student_id, ss.proficiency_level, ss.years_experience,
                       sk.id AS skill_id, sk.name, sk.category, sk.description
                FROM student_skills ss
                JOIN skills sk ON ss.skill_id = sk.id
                ORDER BY ss.proficiency_level DESC, sk.name
                """;
        List<Student> students = new ArrayList<>();
        Map<Long, Student> byId = new HashMap<>();

        try (Connection conn = connectionProvider.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(studentsSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Student s = mapStudent(rs);
                    students.add(s);
                    byId.put(s.getId(), s);
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(skillsSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long studentId = rs.getLong("student_id");
                    Student s = byId.get(studentId);
                    if (s != null) {
                        Skill sk = new Skill(
                                rs.getLong("skill_id"),
                                rs.getString("name"),
                                rs.getString("category"),
                                rs.getString("description")
                        );
                        s.getSkills().add(new StudentSkill(
                                studentId, sk, rs.getInt("proficiency_level"), rs.getDouble("years_experience")));
                    }
                }
            }
            return students;
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to load students with skills: " + ex.getMessage(), ex);
        }
    }

    @Override
    public List<StudentSkill> findSkillsForStudent(long studentId) {
        try (Connection conn = connectionProvider.getConnection()) {
            return loadSkillsForStudent(conn, studentId);
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to load student skills: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void upsertStudentSkill(long studentId, long skillId, int proficiencyLevel, double yearsExperience) {
        String sql = """
                INSERT INTO student_skills (student_id, skill_id, proficiency_level, years_experience)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE proficiency_level = VALUES(proficiency_level),
                                        years_experience = VALUES(years_experience)
                """;
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, studentId);
            ps.setLong(2, skillId);
            ps.setInt(3, proficiencyLevel);
            ps.setDouble(4, yearsExperience);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to save student skill: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void removeStudentSkill(long studentId, long skillId) {
        String sql = "DELETE FROM student_skills WHERE student_id = ? AND skill_id = ?";
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, studentId);
            ps.setLong(2, skillId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to remove student skill: " + ex.getMessage(), ex);
        }
    }

    private List<StudentSkill> loadSkillsForStudent(Connection conn, long studentId) throws SQLException {
        String sql = """
                SELECT ss.proficiency_level, ss.years_experience,
                       sk.id AS skill_id, sk.name, sk.category, sk.description
                FROM student_skills ss
                JOIN skills sk ON ss.skill_id = sk.id
                WHERE ss.student_id = ?
                ORDER BY ss.proficiency_level DESC, sk.name
                """;
        List<StudentSkill> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Skill skill = new Skill(
                            rs.getLong("skill_id"),
                            rs.getString("name"),
                            rs.getString("category"),
                            rs.getString("description")
                    );
                    result.add(new StudentSkill(
                            studentId,
                            skill,
                            rs.getInt("proficiency_level"),
                            rs.getDouble("years_experience")
                    ));
                }
            }
        }
        return result;
    }

    private Student mapStudent(ResultSet rs) throws SQLException {
        Student s = new Student();
        s.setId(rs.getLong("id"));
        s.setFullName(rs.getString("full_name"));
        s.setEmail(rs.getString("email"));
        s.setPasswordHash(rs.getString("password_hash"));
        s.setDepartment(rs.getString("department"));
        s.setAcademicYear(rs.getInt("academic_year"));
        s.setAvailabilityHours(rs.getInt("availability_hours"));
        s.setPreferredRole(rs.getString("preferred_role"));
        s.setBio(rs.getString("bio"));
        Timestamp ts = rs.getTimestamp("created_at");
        if (ts != null) {
            s.setCreatedAt(ts.toLocalDateTime());
        }
        return s;
    }
}
