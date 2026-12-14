import { Link } from 'react-router-dom';
import StatusBadge from './StatusBadge';

function formatPercent(value) {
  const num = Number(value) || 0;
  return Number.isInteger(num) ? `${num}%` : `${num.toFixed(1)}%`;
}

function formatFitTone(score) {
  if (score >= 75) return 'success';
  if (score >= 45) return 'info';
  return 'warning';
}

export default function ProjectMatchCard({ match }) {
  const score = Number(match.weightedScorePercent) || 0;
  const details = Array.isArray(match.details) ? match.details : [];
  const topDetails = details.slice(0, 4);
  const openStatusLabel = match.openSlots > 0 ? 'OPEN' : 'FULL';

  return (
    <article className="sb-item-card">
      <div className="sb-item-header">
        <div className="sb-item-title-group">
          <div className="sb-item-title-row">
            <h3 className="sb-item-title">{match.title}</h3>
            <StatusBadge tone={match.openSlots > 0 ? 'success' : 'warning'}>
              {openStatusLabel}
            </StatusBadge>
          </div>
          <div className="sb-item-meta">
            <span>{match.category || 'Project'}</span>
            <span aria-hidden="true">·</span>
            <span>Led by {match.ownerName}</span>
            <span aria-hidden="true">·</span>
            <span>
              {match.openSlots} of {match.maxTeamSize} slots open
            </span>
          </div>
        </div>

        <div className="sb-match-pill-wrap">
          <StatusBadge tone={formatFitTone(score)}>{formatPercent(score)} match</StatusBadge>
        </div>
      </div>

      {match.explanationSummary && (
        <p className="sb-item-summary">{match.explanationSummary}</p>
      )}

      {topDetails.length > 0 && (
        <div className="sb-skill-chip-row" aria-label="Skill match breakdown">
          {topDetails.map((detail) => (
            <span
              key={detail.skillId}
              className={`sb-skill-chip ${detail.studentLevel >= detail.requiredLevel ? 'sb-skill-chip-met' : ''}`}
            >
              {detail.skillName} ({detail.studentLevel}/{detail.requiredLevel})
            </span>
          ))}
        </div>
      )}

      <div className="sb-item-footer">
        <span className="sb-item-footnote">
          Mandatory skills: {match.mandatoryMet}/{match.mandatoryTotal}
          {match.deadlineWeeks > 0 ? ` · ${match.deadlineWeeks}w timeline` : ''}
        </span>
        <Link className="sb-inline-link" to={`/projects/${match.projectId}`}>
          View project
        </Link>
      </div>
    </article>
  );
}
