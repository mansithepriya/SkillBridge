import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { PROJECT_STATUS_LABELS } from '../api/projectsApi';
import { getMyTeams, getProjectMembers } from '../api/teamsApi';
import EmptyState from '../components/EmptyState';
import ErrorState from '../components/ErrorState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import StatusBadge from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';

function statusTone(status) {
  switch (status) {
    case 'OPEN':
      return 'success';
    case 'CLOSED':
      return 'warning';
    default:
      return 'info';
  }
}

function formatDate(isoDate) {
  if (!isoDate) return null;
  const parsed = new Date(isoDate);
  if (Number.isNaN(parsed.getTime())) {
    return null;
  }
  return parsed.toLocaleDateString();
}

export default function TeamsPage() {
  const { user } = useAuth();
  const [teams, setTeams] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [refreshingProjectId, setRefreshingProjectId] = useState(null);
  const [rosterError, setRosterError] = useState('');

  const loadTeams = useCallback(async () => {
    setLoading(true);
    setError(null);
    setRosterError('');
    try {
      const data = await getMyTeams();
      setTeams(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err?.message || 'Unable to load your project teams right now.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadTeams();
  }, [loadTeams]);

  async function handleRefreshRoster(projectId) {
    setRosterError('');
    setRefreshingProjectId(projectId);
    try {
      const updatedTeam = await getProjectMembers(projectId);
      setTeams((prev) =>
        prev.map((team) => (team.projectId === updatedTeam.projectId ? updatedTeam : team))
      );
    } catch (err) {
      setRosterError(err?.message || 'Unable to refresh team roster right now.');
    } finally {
      setRefreshingProjectId(null);
    }
  }

  if (loading) {
    return (
      <div className="sb-dashboard-stack">
        <div className="sb-page-header">
          <div>
            <h1 className="sb-page-title">My Teams</h1>
            <p className="sb-page-description">
              Loading your project memberships and active team rosters...
            </p>
          </div>
        </div>
        <LoadingSkeleton label="Loading teams" />
      </div>
    );
  }

  if (error) {
    return (
      <div className="sb-dashboard-stack">
        <div className="sb-page-header">
          <div>
            <h1 className="sb-page-title">My Teams</h1>
            <p className="sb-page-description">
              View projects you belong to along with team members, roles, and capacity.
            </p>
          </div>
        </div>
        <ErrorState title="Unable to load teams" message={error} onRetry={loadTeams} />
      </div>
    );
  }

  return (
    <div className="sb-dashboard-stack">
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">My Teams</h1>
          <p className="sb-page-description">
            Projects where you are an owner or team member, along with member roles and capacity.
          </p>
        </div>
        <div className="sb-header-actions">
          <Link className="sb-btn" to="/invitations">
            Invitations
          </Link>
          <Link className="sb-btn sb-btn-primary" to="/projects">
            Browse Projects
          </Link>
        </div>
      </div>

      {rosterError && (
        <div className="sb-alert sb-alert-error" role="alert">
          {rosterError}
        </div>
      )}

      {teams.length === 0 ? (
        <div className="sb-card">
          <EmptyState
            title="You are not part of any project teams yet"
            description="Create a new project or accept a pending team invitation to join a collaboration group."
            action={
              <div className="sb-form-actions">
                <Link className="sb-btn sb-btn-primary" to="/projects">
                  Explore Projects
                </Link>
                <Link className="sb-btn" to="/invitations">
                  Check Invitations
                </Link>
              </div>
            }
          />
        </div>
      ) : (
        <div className="sb-profile-layout" aria-label="My project teams">
          {teams.map((team) => {
            const isOwner = user?.id != null && team.ownerId === user.id;
            const members = Array.isArray(team.members) ? team.members : [];
            const isRefreshingThis = refreshingProjectId === team.projectId;

            return (
              <section key={team.projectId} className="sb-card sb-panel">
                <div className="sb-panel-header">
                  <div>
                    <div className="sb-item-title-row">
                      <h2 className="sb-section-title">
                        <Link
                          className="sb-project-title-link"
                          to={`/projects/${team.projectId}`}
                        >
                          {team.projectTitle}
                        </Link>
                      </h2>
                      <StatusBadge tone={statusTone(team.status)}>
                        {PROJECT_STATUS_LABELS[team.status] || team.status}
                      </StatusBadge>
                      <StatusBadge tone={isOwner ? 'info' : 'success'}>
                        {isOwner ? 'Owner' : 'Member'}
                      </StatusBadge>
                    </div>
                    <p className="sb-section-subtitle">
                      Capacity: {team.currentMemberCount} / {team.maxTeamSize} members ·{' '}
                      {team.openSlots} slot{team.openSlots === 1 ? '' : 's'} open
                    </p>
                  </div>

                  <div className="sb-skill-actions">
                    <button
                      type="button"
                      className="sb-btn sb-btn-sm"
                      onClick={() => handleRefreshRoster(team.projectId)}
                      disabled={isRefreshingThis}
                    >
                      {isRefreshingThis ? 'Refreshing...' : 'Refresh Roster'}
                    </button>
                    <Link className="sb-btn sb-btn-sm" to={`/projects/${team.projectId}`}>
                      View Project
                    </Link>
                  </div>
                </div>

                {members.length === 0 ? (
                  <p className="sb-field-hint">No members listed for this team yet.</p>
                ) : (
                  <div className="sb-team-members-grid" aria-label={`Members of ${team.projectTitle}`}>
                    {members.map((member) => {
                      const isCurrentUser = user?.id != null && member.studentId === user.id;
                      const joinedLabel = formatDate(member.joinedAt);

                      return (
                        <div key={member.studentId} className="sb-team-member-card">
                          <div className="sb-item-title-row">
                            <span className="sb-item-title">{member.fullName}</span>
                            {isCurrentUser && <StatusBadge tone="info">You</StatusBadge>}
                            {member.studentId === team.ownerId && (
                              <StatusBadge tone="warning">Owner</StatusBadge>
                            )}
                          </div>
                          <div className="sb-item-meta">
                            {member.projectRole && <span>{member.projectRole}</span>}
                            {member.department && (
                              <>
                                {member.projectRole && <span aria-hidden="true">·</span>}
                                <span>{member.department}</span>
                              </>
                            )}
                          </div>
                          {joinedLabel && (
                            <span className="sb-item-footnote">Joined {joinedLabel}</span>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </section>
            );
          })}
        </div>
      )}
    </div>
  );
}
