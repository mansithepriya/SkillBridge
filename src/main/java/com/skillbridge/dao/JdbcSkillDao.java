package com.skillbridge.dao;

import com.skillbridge.database.DatabaseConnectionManager;
import com.skillbridge.model.Skill;
import com.skillbridge.service.SkillBridgeException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcSkillDao implements SkillDao {

    private final DatabaseConnectionManager connectionManager;

    public JdbcSkillDao(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public List<Skill> findAll() {
        String sql = "SELECT id, name, category, description FROM skills ORDER BY category, name";
        List<Skill> skills = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                skills.add(mapSkill(rs));
            }
            return skills;
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to load skills catalog: " + ex.getMessage(), ex);
        }
    }

    @Override
    public Optional<Skill> findByName(String name) {
        String sql = "SELECT id, name, category, description FROM skills WHERE LOWER(name) = LOWER(?)";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapSkill(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to look up skill: " + ex.getMessage(), ex);
        }
    }

    @Override
    public Skill createOrGet(String name, String category, String description) {
        Optional<Skill> existing = findByName(name);
        if (existing.isPresent()) {
            return existing.get();
        }
        String sql = "INSERT INTO skills (name, category, description) VALUES (?, ?, ?)";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name.trim());
            ps.setString(2, category == null || category.isBlank() ? "General" : category.trim());
            ps.setString(3, description == null ? "" : description.trim());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return new Skill(keys.getLong(1), name.trim(),
                        category == null || category.isBlank() ? "General" : category.trim(),
                        description == null ? "" : description.trim());
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to create skill: " + ex.getMessage(), ex);
        }
    }

    private Skill mapSkill(ResultSet rs) throws SQLException {
        return new Skill(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("category"),
                rs.getString("description")
        );
    }
}
