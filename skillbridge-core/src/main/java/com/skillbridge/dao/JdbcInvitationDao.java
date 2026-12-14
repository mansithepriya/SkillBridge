package com.skillbridge.dao;

import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.model.TeamInvitation;
import com.skillbridge.service.AuthorizationException;
import com.skillbridge.service.ResourceNotFoundException;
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
import java.util.List;
import java.util.Optional;

public class JdbcInvitationDao implements InvitationDao {

    private final ConnectionProvider connectionProvider;

    public JdbcInvitationDao(ConnectionProvider connectionProvider) {
        this.connectionProvider = connectionProvider;
    }

    @Override
    public TeamInvitation create(TeamInvitation invitation) {
        String lockProjectSql = "SELECT owner_id, max_team_size FROM projects WHERE id = ? FOR UPDATE";
        String checkMemberSql = "SELECT COUNT(*) FROM project_members WHERE project_id = ? AND student_id = ? FOR UPDATE";
        String countMembersSql = "SELECT COUNT(*) FROM project_members WHERE project_id = ? FOR UPDATE";
        String checkPendingSql = "SELECT id FROM team_invitations WHERE project_id = ? AND recipient_id = ? AND status = 'PENDING' FOR UPDATE";
        String insertSql = """
                INSERT INTO team_invitations
                (project_id, sender_id, recipient_id, proposed_role, message, match_score_snapshot, status)
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING')
                """;
        try (Connection conn = connectionProvider.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int maxTeamSize;
                try (PreparedStatement ps = conn.prepareStatement(lockProjectSql)) {
                    ps.setLong(1, invitation.getProjectId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ResourceNotFoundException("Target project was not found.");
                        }
                        if (rs.getLong("owner_id") != invitation.getSenderId()) {
                            throw new AuthorizationException("Only the project owner can send team invitations.");
                        }
                        maxTeamSize = rs.getInt("max_team_size");
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(checkMemberSql)) {
                    ps.setLong(1, invitation.getProjectId());
                    ps.setLong(2, invitation.getRecipientId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next() && rs.getInt(1) > 0) {
                            throw new ValidationException("This student is already a member of this project.");
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(countMembersSql)) {
                    ps.setLong(1, invitation.getProjectId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next() && rs.getInt(1) >= maxTeamSize) {
                            throw new ValidationException("This project team has already reached its maximum size.");
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(checkPendingSql)) {
                    ps.setLong(1, invitation.getProjectId());
                    ps.setLong(2, invitation.getRecipientId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            throw new ValidationException("A pending invitation already exists for this candidate and project.");
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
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
                }
                conn.commit();
            } catch (SQLIntegrityConstraintViolationException ex) {
                conn.rollback();
                if (isDuplicatePendingInvitationViolation(ex)) {
                    throw new ValidationException("A pending invitation already exists for this candidate and project.");
                }
                throw new SkillBridgeException("Failed to send invitation due to database constraint.", ex);
            } catch (SQLException | RuntimeException ex) {
                conn.rollback();
                if (ex instanceof SQLException sqlEx && isDuplicatePendingInvitationViolation(sqlEx)) {
                    throw new ValidationException("A pending invitation already exists for this candidate and project.");
                }
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
            return findById(invitation.getId()).orElse(invitation);
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to send invitation: " + ex.getMessage(), ex);
        }
    }

    private static boolean isDuplicatePendingInvitationViolation(SQLException ex) {
        boolean integrityError = ex instanceof SQLIntegrityConstraintViolationException
                || "23000".equals(ex.getSQLState())
                || ex.getErrorCode() == 1062;
        if (!integrityError) {
            return false;
        }
        String message = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase();
        boolean duplicateEntry = ex.getErrorCode() == 1062
                || message.contains("duplicate entry")
                || message.contains("uq_pending_invitation");
        return duplicateEntry && !message.contains("for key 'team_invitations.primary'");
    }

    @Override
    public Optional<TeamInvitation> findById(long id) {
        String sql = baseSelect() + " WHERE ti.id = ?";
        try (Connection conn = connectionProvider.getConnection();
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
        try (Connection conn = connectionProvider.getConnection();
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
        String lookupProjectSql = "SELECT project_id FROM team_invitations WHERE id = ?";
        // Canonical lock order: projects -> team_invitations -> project_members (prevents deadlocks)
        String lockProjectSql = "SELECT max_team_size, status FROM projects WHERE id = ? FOR UPDATE";
        String lockInvitationSql = "SELECT project_id, recipient_id, proposed_role, status FROM team_invitations WHERE id = ? FOR UPDATE";
        String checkExistingMemberSql = "SELECT COUNT(*) FROM project_members WHERE project_id = ? AND student_id = ? FOR UPDATE";
        String countMembersSql = "SELECT COUNT(*) FROM project_members WHERE project_id = ? FOR UPDATE";
        String updateInvitationSql = "UPDATE team_invitations SET status = 'ACCEPTED', responded_at = CURRENT_TIMESTAMP WHERE id = ? AND status = 'PENDING'";
        String insertMemberSql = "INSERT INTO project_members (project_id, student_id, project_role) VALUES (?, ?, ?)";
        String updateProjectStatusSql = "UPDATE projects SET status = 'IN_PROGRESS' WHERE id = ? AND status = 'OPEN'";

        try (Connection conn = connectionProvider.getConnection()) {
            conn.setAutoCommit(false);
            try {
                long projectId;
                try (PreparedStatement ps = conn.prepareStatement(lookupProjectSql)) {
                    ps.setLong(1, invitationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ResourceNotFoundException("Invitation not found (id=" + invitationId + ").");
                        }
                        projectId = rs.getLong("project_id");
                    }
                }

                int maxTeamSize;
                String projectStatus;
                try (PreparedStatement ps = conn.prepareStatement(lockProjectSql)) {
                    ps.setLong(1, projectId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ResourceNotFoundException("Project not found (id=" + projectId + ").");
                        }
                        maxTeamSize = rs.getInt("max_team_size");
                        projectStatus = rs.getString("status");
                    }
                }

                String role;
                try (PreparedStatement ps = conn.prepareStatement(lockInvitationSql)) {
                    ps.setLong(1, invitationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ResourceNotFoundException("Invitation not found (id=" + invitationId + ").");
                        }
                        if (rs.getLong("recipient_id") != recipientId) {
                            throw new AuthorizationException("Only the invited recipient can accept this invitation.");
                        }
                        if (!"PENDING".equals(rs.getString("status"))) {
                            throw new ValidationException("Invitation is no longer pending.");
                        }
                        role = rs.getString("proposed_role");
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(checkExistingMemberSql)) {
                    ps.setLong(1, projectId);
                    ps.setLong(2, recipientId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next() && rs.getInt(1) > 0) {
                            throw new ValidationException("You are already a member of this project.");
                        }
                    }
                }

                int currentMembers;
                try (PreparedStatement ps = conn.prepareStatement(countMembersSql)) {
                    ps.setLong(1, projectId);
                    try (ResultSet rs = ps.executeQuery()) {
                        currentMembers = rs.next() ? rs.getInt(1) : 0;
                    }
                }
                if (currentMembers >= maxTeamSize) {
                    throw new ValidationException("This project team has already reached its maximum size (" + maxTeamSize + ").");
                }

                try (PreparedStatement ps = conn.prepareStatement(updateInvitationSql)) {
                    ps.setLong(1, invitationId);
                    if (ps.executeUpdate() == 0) {
                        throw new ValidationException("Invitation is no longer pending.");
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(insertMemberSql)) {
                    ps.setLong(1, projectId);
                    ps.setLong(2, recipientId);
                    ps.setString(3, role != null && !role.isBlank() ? role : "Contributor");
                    ps.executeUpdate();
                }
                if (currentMembers + 1 >= maxTeamSize && "OPEN".equals(projectStatus)) {
                    try (PreparedStatement up = conn.prepareStatement(updateProjectStatusSql)) {
                        up.setLong(1, projectId);
                        up.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException | RuntimeException ex) {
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
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, invitationId);
            ps.setLong(2, recipientId);
            if (ps.executeUpdate() == 0) {
                throwAuthorizedOrStateError(invitationId, recipientId, true);
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to reject invitation: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void cancelInvitation(long invitationId, long senderId) {
        String sql = "UPDATE team_invitations SET status = 'CANCELLED', responded_at = CURRENT_TIMESTAMP WHERE id = ? AND sender_id = ? AND status = 'PENDING'";
        try (Connection conn = connectionProvider.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, invitationId);
            ps.setLong(2, senderId);
            if (ps.executeUpdate() == 0) {
                throwAuthorizedOrStateError(invitationId, senderId, false);
            }
        } catch (SQLException ex) {
            throw new SkillBridgeException("Failed to cancel invitation: " + ex.getMessage(), ex);
        }
    }

    private void throwAuthorizedOrStateError(long invitationId, long actorId, boolean recipientAction) {
        TeamInvitation existing = findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found (id=" + invitationId + ")."));
        long expectedOwner = recipientAction ? existing.getRecipientId() : existing.getSenderId();
        if (expectedOwner != actorId) {
            throw new AuthorizationException(recipientAction
                    ? "Only the invited recipient can decline this invitation."
                    : "Only the invitation sender can cancel this invitation.");
        }
        throw new ValidationException("Invitation is no longer pending.");
    }

    private List<TeamInvitation> queryList(String sql, long paramId) {
        List<TeamInvitation> list = new ArrayList<>();
        try (Connection conn = connectionProvider.getConnection();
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
