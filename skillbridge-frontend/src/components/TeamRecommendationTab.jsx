import EmptyState from './EmptyState';
import ErrorState from './ErrorState';
import MetricCard from './MetricCard';
import StatusBadge from './StatusBadge';

function formatPercent(value) {
  const num = Number(value) || 0;
  return Number.isInteger(num) ? `${num}%` : `${num.toFixed(1)}%`;
}

export default function TeamRecommendationTab({
  recommendation,
  existingMembers,
  loading,
  error,
  onRefresh,
}) {
  if (loading) {
    return (
      <div className="sb-item-list" role="status" aria-busy="true" aria-label="Loading team recommendations">
        {[0, 1, 2].map((idx) => (
          <div key={idx} className="sb-skeleton sb-skeleton-row" />
        ))}
      </div>
    );
  }

  if (error) {
    return (
      <ErrorState
        title="Unable to generate team recommendation"
        message={error}
        onRetry={onRefresh}
      />
    );
  }

  if (!recommendation) {
    return (
      <EmptyState
        title="No recommendation available"
        description="Run team optimization to view recommended additions for open slots."
        action={
          <button type="button" className="sb-btn sb-btn-primary" onClick={onRefresh}>
            Generate Recommendation
          </button>
        }
      />
    );
  }

  const steps = Array.isArray(recommendation.recommendedTeam)
    ? recommendation.recommendedTeam
    : [];
  const uncovered = Array.isArray(recommendation.remainingUncoveredSkills)
    ? recommendation.remainingUncoveredSkills
    : [];
  const members = Array.isArray(existingMembers) ? existingMembers : [];

  return (
    <div className="sb-matching-tab-body">
      <div className="sb-matching-toolbar">
        <p className="sb-field-hint">
          Greedy team optimization selects non-member candidates that maximize marginal skill coverage across open slots. Analysis only — no invitations are sent automatically.
        </p>
        <button type="button" className="sb-btn sb-btn-sm" onClick={onRefresh}>
          Regenerate
        </button>
      </div>

      <div className="sb-rec-metrics-grid">
        <MetricCard
          label="Open Slots"
          value={recommendation.openSlots ?? 0}
          helper={recommendation.openSlots > 0 ? 'Available for new picks' : 'Team at max capacity'}
        />
        <MetricCard
          label="Current Coverage"
          value={formatPercent(recommendation.initialTeamCoveragePercent)}
          helper={`${members.length} existing team member${members.length === 1 ? '' : 's'}`}
        />
        <MetricCard
          label="Projected Coverage"
          value={formatPercent(recommendation.finalTeamCoveragePercent)}
          helper={`After ${steps.length} recommended addition${steps.length === 1 ? '' : 's'}`}
          accent
        />
      </div>

      <div className="sb-rec-section">
        <h3 className="sb-subsection-title">Existing Project Members (Baseline Coverage)</h3>
        {members.length === 0 ? (
          <p className="sb-field-hint">No baseline project members recorded.</p>
        ) : (
          <div className="sb-skill-chip-row">
            {members.map((member) => (
              <span key={member.studentId} className="sb-skill-chip">
                {member.fullName}
                {member.projectRole ? ` · ${member.projectRole}` : ''} (Existing Member · Not eligible for re-pick)
              </span>
            ))}
          </div>
        )}
      </div>

      <div className="sb-rec-section">
        <h3 className="sb-subsection-title">Recommended Candidate Additions</h3>
        {steps.length === 0 ? (
          <EmptyState
            title="No additional candidates recommended"
            description={
              recommendation.openSlots === 0
                ? 'All team slots are already filled. Existing members and owners are excluded from new recommendations.'
                : 'No remaining eligible non-member candidates provide additional weighted skill coverage.'
            }
          />
        ) : (
          <div className="sb-item-list" aria-label="Recommended team picks">
            {steps.map((step) => {
              const candidate = step.selectedCandidate || {};
              const newlyCovered = Array.isArray(step.newlyCoveredSkills)
                ? step.newlyCoveredSkills
                : [];
              return (
                <article key={step.stepNumber} className="sb-item-card">
                  <div className="sb-item-header">
                    <div className="sb-item-title-group">
                      <div className="sb-item-title-row">
                        <span className="sb-rank-pill">Step #{step.stepNumber}</span>
                        <h4 className="sb-item-title">{candidate.fullName}</h4>
                        <StatusBadge tone="success">Recommended Addition</StatusBadge>
                      </div>
                      <div className="sb-item-meta">
                        {candidate.department && <span>{candidate.department}</span>}
                        {candidate.preferredRole && (
                          <>
                            <span aria-hidden="true">·</span>
                            <span>{candidate.preferredRole}</span>
                          </>
                        )}
                        {candidate.availabilityHours > 0 && (
                          <>
                            <span aria-hidden="true">·</span>
                            <span>{candidate.availabilityHours} hrs/wk</span>
                          </>
                        )}
                      </div>
                    </div>

                    <div className="sb-matching-score-badges">
                      <StatusBadge tone="info">
                        Individual fit: {formatPercent(step.individualMatchPercent)}
                      </StatusBadge>
                      <StatusBadge tone="success">
                        +{formatPercent(step.marginalCoverageGainPercent)} gain →{' '}
                        {formatPercent(step.cumulativeCoveragePercent)}
                      </StatusBadge>
                    </div>
                  </div>

                  {step.rationale && <p className="sb-item-summary">{step.rationale}</p>}

                  {newlyCovered.length > 0 && (
                    <div className="sb-skill-chip-row" aria-label="Skills strengthened">
                      {newlyCovered.map((skillName) => (
                        <span key={skillName} className="sb-skill-chip sb-skill-chip-met">
                          {skillName}
                        </span>
                      ))}
                    </div>
                  )}
                </article>
              );
            })}
          </div>
        )}
      </div>

      <div className="sb-rec-section">
        <h3 className="sb-subsection-title">Remaining Skill Gaps After Recommendation</h3>
        {uncovered.length === 0 ? (
          <div className="sb-alert sb-alert-success" role="status">
            All weighted skill requirements are fully covered by the baseline members and recommended additions.
          </div>
        ) : (
          <ul className="sb-gap-summary-list">
            {uncovered.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}
