package com.skillbridge.dao;

import com.skillbridge.database.DatabaseConnectionManager;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.service.SkillBridgeException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcInvitationDao implements InvitationDao {

    private final DatabaseConnectionManager connectionManager;

    public JdbcInvitationDao(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public TeamInvitation create(TeamInvitation invitation) {
        String sql = """
                INSERT INTO team_invitations
                (project_id, sender_id, recipient_id, proposed_role, message, match_score_snapshot, status)
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING')
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, invitation.getProjectId());
            ps.setLong(2, invitation.getSenderId());
            ps.setLong(3, invitation.getRecipientId());
            ps.setString(4, invitation.getProposedRole());
            ps.setString(5, invitation.getMessage());
            ps.setDouble(6, invitation.getMatchScoreSnapshot());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    invitation.setId(keys.getLong(1));
                }
            }
            return findById(invitation.getId()).orElse(invitation);
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to send invitation: " + ex.getMessage(), ex);
        }
    }

    @Override
    public Optional<TeamInvitation> findById(long id) {
        String sql = baseSelect() + " WHERE ti.id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapInvitation(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to load invitation: " + ex.getMessage(), ex);
        }
    }

    @Override
    public List<TeamInvitation> findByRecipient(long recipientId) {
        return queryList(baseSelect() + " WHERE ti.recipient_id = ? ORDER BY ti.created_at DESC, ti.id DESC", recipientId);
    }

    @Override
    public List<TeamInvitation> findBySender(long senderId) {
        return queryList(baseSelect() + " WHERE ti.sender_id = ? ORDER BY ti.created_at DESC, ti.id DESC", senderId);
    }

    @Override
    public List<TeamInvitation> findByProject(long projectId) {
        return queryList(baseSelect() + " WHERE ti.project_id = ? ORDER BY ti.created_at DESC, ti.id DESC", projectId);
    }

    @Override
    public boolean hasPendingInvitation(long projectId, long recipientId) {
        String sql = "SELECT COUNT(*) FROM team_invitations WHERE project_id = ? AND recipient_id = ? AND status = 'PENDING'";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, projectId);
            ps.setLong(2, recipientId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to check pending invitations: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void acceptInvitation(long invitationId, long recipientId) {
        String selectSql = "SELECT project_id, proposed_role, status FROM team_invitations WHERE id = ? AND recipient_id = ? FOR UPDATE";
        String updateSql = "UPDATE team_invitations SET status = 'ACCEPTED', responded_at = CURRENT_TIMESTAMP WHERE id = ?";
        String insertMemberSql = "INSERT IGNORE INTO project_members (project_id, student_id, project_role) VALUES (?, ?, ?)";
        String countSql = "SELECT p.max_team_size, COUNT(pm.student_id) AS member_count FROM projects p LEFT JOIN project_members pm ON p.id = pm.project_id WHERE p.id = ? GROUP BY p.id";
        String updateStatusSql = "UPDATE projects SET status = 'IN_PROGRESS' WHERE id = ? AND status = 'OPEN'";

        try (Connection conn = connectionManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                long projectId;
                String role;
                try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                    ps.setLong(1, invitationId);
                    ps.setLong(2, recipientId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new SkillBridgeException("Invitation not found for current student.");
                        }
                        if (!"PENDING".equals(rs.getString("status"))) {
                            throw new SkillBridgeException("Invitation is no longer pending.");
                        }
                        projectId = rs.getLong("project_id");
                        role = rs.getString("proposed_role");
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                    ps.setLong(1, invitationId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(insertMemberSql)) {
                    ps.setLong(1, projectId);
                    ps.setLong(2, recipientId);
                    ps.setString(3, role != null && !role.isBlank() ? role : "Contributor");
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(countSql)) {
                    ps.setLong(1, projectId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next() && rs.getInt("member_count") >= rs.getInt("max_team_size")) {
                            try (PreparedStatement up = conn.prepareStatement(updateStatusSql)) {
                                up.setLong(1, projectId);
                                up.executeUpdate();
                            }
                        }
                    }
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to accept invitation: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void rejectInvitation(long invitationId, long recipientId) {
        String sql = "UPDATE team_invitations SET status = 'REJECTED', responded_at = CURRENT_TIMESTAMP WHERE id = ? AND recipient_id = ? AND status = 'PENDING'";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, invitationId);
            ps.setLong(2, recipientId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to reject invitation: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void cancelInvitation(long invitationId, long senderId) {
        String sql = "UPDATE team_invitations SET status = 'CANCELLED', responded_at = CURRENT_TIMESTAMP WHERE id = ? AND sender_id = ? AND status = 'PENDING'";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, invitationId);
            ps.setLong(2, senderId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to cancel invitation: " + ex.getMessage(), ex);
        }
    }

    private List<TeamInvitation> queryList(String sql, long paramId) {
        List<TeamInvitation> list = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, paramId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapInvitation(rs));
                }
            }
            return list;
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to load invitations: " + ex.getMessage(), ex);
        }
    }

    private String baseSelect() {
        return """
                SELECT ti.*, p.title AS project_title,
                       s1.full_name AS sender_name,
                       s2.full_name AS recipient_name
                FROM team_invitations ti
                JOIN projects p ON ti.project_id = p.id
                JOIN students s1 ON ti.sender_id = s1.id
                JOIN students s2 ON ti.recipient_id = s2.id
                """;
    }

    private TeamInvitation mapInvitation(ResultSet rs) throws SQLException {
        TeamInvitation inv = new TeamInvitation();
        inv.setId(rs.getLong("id"));
        inv.setProjectId(rs.getLong("project_id"));
        inv.setProjectTitle(rs.getString("project_title"));
        inv.setSenderId(rs.getLong("sender_id"));
        inv.setSenderName(rs.getString("sender_name"));
        inv.setRecipientId(rs.getLong("recipient_id"));
        inv.setRecipientName(rs.getString("recipient_name"));
        inv.setProposedRole(rs.getString("proposed_role"));
        inv.setMessage(rs.getString("message"));
        inv.setMatchScoreSnapshot(rs.getDouble("match_score_snapshot"));
        inv.setStatus(TeamInvitation.InvitationStatus.valueOf(rs.getString("status")));
        Timestamp created = rs.getTimestamp("created_at");
        if (created != null) {
            inv.setCreatedAt(created.toLocalDateTime());
        }
        Timestamp responded = rs.getTimestamp("responded_at");
        if (responded != null) {
            inv.setRespondedAt(responded.toLocalDateTime());
        }
        return inv;
    }
}
