import EmptyState from './EmptyState';
import ErrorState from './ErrorState';
import MetricCard from './MetricCard';
import StatusBadge from './StatusBadge';

function formatPercent(value) {
  const num = Number(value) || 0;
  return Number.isInteger(num) ? `${num}%` : `${num.toFixed(1)}%`;
}

function priorityTone(priorityLabel) {
  switch ((priorityLabel || '').toUpperCase()) {
    case 'CRITICAL':
      return 'warning';
    case 'HIGH':
      return 'warning';
    default:
      return 'info';
  }
}

export default function SkillGapTab({
  gapReport,
  projectRequirements,
  loading,
  error,
  onRefresh,
}) {
  if (loading) {
    return (
      <div className="sb-item-list" role="status" aria-busy="true" aria-label="Loading skill-gap analysis">
        {[0, 1, 2].map((idx) => (
          <div key={idx} className="sb-skeleton sb-skeleton-row" />
        ))}
      </div>
    );
  }

  if (error) {
    return (
      <ErrorState
        title="Unable to analyze team skill gaps"
        message={error}
        onRetry={onRefresh}
      />
    );
  }

  if (!gapReport) {
    return (
      <EmptyState
        title="Skill-gap analysis unavailable"
        description="Analyze the current team's coverage against defined project requirements."
        action={
          <button type="button" className="sb-btn sb-btn-primary" onClick={onRefresh}>
            Run Gap Analysis
          </button>
        }
      />
    );
  }

  const uncovered = Array.isArray(gapReport.uncoveredRequirements)
    ? gapReport.uncoveredRequirements
    : [];
  const uncoveredSkillIds = new Set(uncovered.map((item) => item.skillId));
  const satisfiedRequirements = Array.isArray(projectRequirements)
    ? projectRequirements.filter((req) => !uncoveredSkillIds.has(req.skillId))
    : [];

  return (
    <div className="sb-matching-tab-body">
      <div className="sb-matching-toolbar">
        <p className="sb-field-hint">
          Evaluates current project members against project skill requirements.
        </p>
        <button type="button" className="sb-btn sb-btn-sm" onClick={onRefresh}>
          Refresh
        </button>
      </div>

      <div className="sb-rec-metrics-grid">
        <MetricCard
          label="Team Readiness"
          value={formatPercent(gapReport.currentCoveragePercent)}
          helper={gapReport.scopeTitle || 'Current team coverage'}
          accent
        />
        <MetricCard
          label="Requirements Satisfied"
          value={`${gapReport.fullyMetCount} / ${gapReport.totalRequirements}`}
          helper="Fully covered by current members"
        />
        <MetricCard
          label="Open Skill Gaps"
          value={uncovered.length}
          helper={uncovered.length === 0 ? 'All requirements met' : 'Prioritized by impact'}
        />
      </div>

      {gapReport.summary && (
        <div
          className={`sb-alert ${uncovered.length === 0 ? 'sb-alert-success' : 'sb-alert-info'}`}
          role="status"
        >
          {gapReport.summary}
        </div>
      )}

      {uncovered.length === 0 ? (
        <EmptyState
          title="No remaining team skill gaps"
          description="Your current project team satisfies every defined skill requirement."
        />
      ) : (
        <div className="sb-item-list" aria-label="Uncovered project requirements">
          {uncovered.map((item) => (
            <article key={item.skillId} className="sb-item-card">
              <div className="sb-item-header">
                <div className="sb-item-title-group">
                  <div className="sb-item-title-row">
                    <h3 className="sb-item-title">{item.skillName}</h3>
                    {item.category && <StatusBadge tone="info">{item.category}</StatusBadge>}
                    <StatusBadge tone={item.mandatory ? 'warning' : 'success'}>
                      {item.mandatory ? 'Mandatory' : 'Optional'}
                    </StatusBadge>
                    {item.priorityLabel && (
                      <StatusBadge tone={priorityTone(item.priorityLabel)}>
                        {item.priorityLabel}
                      </StatusBadge>
                    )}
                  </div>
                  <div className="sb-item-meta">
                    <span>Current team Lv {item.currentLevel}</span>
                    <span aria-hidden="true">·</span>
                    <span>Required Lv {item.targetLevel}</span>
                    <span aria-hidden="true">·</span>
                    <span className="sb-status-gap-text">Gap: {item.levelGap} level(s)</span>
                    <span aria-hidden="true">·</span>
                    <span>Weight: {item.weight}</span>
                  </div>
                </div>

                <StatusBadge tone="info">
                  +{formatPercent(item.potentialScoreGainPercent)} potential readiness
                </StatusBadge>
              </div>

              {item.recommendation && (
                <p className="sb-item-summary">{item.recommendation}</p>
              )}
            </article>
          ))}
        </div>
      )}

      {satisfiedRequirements.length > 0 && (
        <div className="sb-rec-section">
          <h3 className="sb-subsection-title">Satisfied Requirements</h3>
          <div className="sb-skill-chip-row" aria-label="Satisfied requirements">
            {satisfiedRequirements.map((req) => (
              <span key={req.skillId} className="sb-skill-chip sb-skill-chip-met">
                {req.skillName} (Req Lv {req.minProficiency} · {req.mandatory ? 'Mandatory' : 'Optional'} · Satisfied)
              </span>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
