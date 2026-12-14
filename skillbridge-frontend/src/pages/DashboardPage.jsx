import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getDashboard } from '../api/dashboardApi';
import EmptyState from '../components/EmptyState';
import ErrorState from '../components/ErrorState';
import InvitationSummaryCard from '../components/InvitationSummaryCard';
import LoadingSkeleton from '../components/LoadingSkeleton';
import MetricCard from '../components/MetricCard';
import ProjectMatchCard from '../components/ProjectMatchCard';

function formatMatchPercent(value) {
  const num = Number(value) || 0;
  return Number.isInteger(num) ? `${num}%` : `${num.toFixed(1)}%`;
}

export default function DashboardPage() {
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await getDashboard();
      setDashboard(data);
    } catch (err) {
      setError(err?.message || 'Unable to load your dashboard right now.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  if (loading) {
    return (
      <div className="sb-dashboard-stack">
        <div className="sb-page-header">
          <div>
            <h1 className="sb-page-title">Dashboard</h1>
            <p className="sb-page-description">
              Loading your skills, matched open projects, and pending invitations...
            </p>
          </div>
        </div>
        <LoadingSkeleton label="Loading dashboard summary" />
      </div>
    );
  }

  if (error) {
    return (
      <div className="sb-dashboard-stack">
        <div className="sb-page-header">
          <div>
            <h1 className="sb-page-title">Dashboard</h1>
            <p className="sb-page-description">
              Overview of your skills, project matches, and team invitations.
            </p>
          </div>
        </div>
        <ErrorState
          title="Unable to load dashboard"
          message={error}
          onRetry={loadDashboard}
        />
      </div>
    );
  }

  const recommendations = Array.isArray(dashboard?.recommendedOpenProjects)
    ? dashboard.recommendedOpenProjects
    : [];
  const pendingInvitations = Array.isArray(dashboard?.pendingIncomingInvitations)
    ? dashboard.pendingIncomingInvitations
    : [];

  const skillCount = dashboard?.skillCount ?? 0;
  const activeProjectCount = dashboard?.activeProjectCount ?? 0;
  const pendingInvitationCount = dashboard?.pendingInvitationCount ?? 0;
  const bestProjectFitPercent = dashboard?.bestProjectFitPercent ?? 0;
  const studentName = dashboard?.student?.fullName;

  const isBrandNewWorkspace =
    skillCount === 0 &&
    activeProjectCount === 0 &&
    pendingInvitationCount === 0 &&
    recommendations.length === 0;

  return (
    <div className="sb-dashboard-stack">
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">
            {studentName ? `Welcome back, ${studentName}` : 'Dashboard'}
          </h1>
          <p className="sb-page-description">
            Track your skill coverage, strongest open project matches, and incoming invitations.
          </p>
        </div>

        <div className="sb-header-actions">
          <Link className="sb-btn" to="/profile">
            Manage Skills
          </Link>
          <Link className="sb-btn sb-btn-primary" to="/projects">
            Browse Projects
          </Link>
        </div>
      </div>

      {isBrandNewWorkspace && (
        <section className="sb-card sb-onboarding-card" aria-label="Getting started">
          <div>
            <h2 className="sb-section-title">Set up your collaboration profile</h2>
            <p className="sb-section-subtitle">
              Add your technical skills to unlock weighted project matching scores and become visible to project leads.
            </p>
          </div>
          <div className="sb-onboarding-actions">
            <Link className="sb-btn sb-btn-primary" to="/profile">
              Add Your First Skills
            </Link>
            <Link className="sb-btn" to="/projects">
              Explore Open Projects
            </Link>
          </div>
        </section>
      )}

      <section className="sb-metrics-grid" aria-label="Workspace metrics">
        <MetricCard
          label="My Skills"
          value={skillCount}
          helper={skillCount === 0 ? 'Add skills to enable matching' : 'Verified profile skills'}
        />
        <MetricCard
          label="Active Projects"
          value={activeProjectCount}
          helper="Current team memberships"
        />
        <MetricCard
          label="Pending Invitations"
          value={pendingInvitationCount}
          helper={pendingInvitationCount === 1 ? '1 awaiting your response' : 'Awaiting your response'}
        />
        <MetricCard
          label="Best Project Match"
          value={formatMatchPercent(bestProjectFitPercent)}
          helper={recommendations.length > 0 ? 'Top open project fit' : 'No open matches yet'}
          accent
        />
      </section>

      <div className="sb-dashboard-columns">
        <section className="sb-card sb-panel" aria-label="Recommended open projects">
          <div className="sb-panel-header">
            <div>
              <h2 className="sb-section-title">Recommended Open Projects</h2>
              <p className="sb-section-subtitle">
                Ranked against your current skills and project requirements.
              </p>
            </div>
            <Link className="sb-inline-link" to="/projects">
              All projects
            </Link>
          </div>

          {recommendations.length === 0 ? (
            <EmptyState
              title="No recommended open projects yet"
              description={
                skillCount === 0
                  ? 'Add skills in My Profile so SkillBridge can score open projects for you.'
                  : 'Open projects matching your skills will appear here automatically.'
              }
              action={
                <Link className="sb-btn" to={skillCount === 0 ? '/profile' : '/projects'}>
                  {skillCount === 0 ? 'Add Skills' : 'Explore Projects'}
                </Link>
              }
            />
          ) : (
            <div className="sb-item-list">
              {recommendations.map((match) => (
                <ProjectMatchCard key={match.projectId} match={match} />
              ))}
            </div>
          )}
        </section>

        <section className="sb-card sb-panel" aria-label="Pending invitations">
          <div className="sb-panel-header">
            <div>
              <h2 className="sb-section-title">Pending Invitations</h2>
              <p className="sb-section-subtitle">
                Incoming team requests awaiting review.
              </p>
            </div>
            <Link className="sb-inline-link" to="/invitations">
              Manage invitations
            </Link>
          </div>

          {pendingInvitations.length === 0 ? (
            <EmptyState
              title="No pending invitations"
              description="When a project owner invites you to collaborate, it will appear here."
              action={
                <Link className="sb-btn" to="/invitations">
                  Open Invitations
                </Link>
              }
            />
          ) : (
            <div className="sb-item-list">
              {pendingInvitations.map((invitation) => (
                <InvitationSummaryCard key={invitation.id} invitation={invitation} />
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
