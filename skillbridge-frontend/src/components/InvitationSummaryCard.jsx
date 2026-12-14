import { Link } from 'react-router-dom';
import StatusBadge from './StatusBadge';

function statusTone(status) {
  const normalized = (status || '').toUpperCase();
  if (normalized === 'ACCEPTED') return 'success';
  if (normalized === 'PENDING') return 'warning';
  return 'info';
}

export default function InvitationSummaryCard({ invitation }) {
  const score = Number(invitation.matchScoreSnapshot);
  const hasScore = Number.isFinite(score) && score > 0;

  return (
    <article className="sb-item-card">
      <div className="sb-item-header">
        <div className="sb-item-title-group">
          <h3 className="sb-item-title">{invitation.projectTitle}</h3>
          <div className="sb-item-meta">
            <span>From {invitation.senderName}</span>
            {invitation.proposedRole && (
              <>
                <span aria-hidden="true">·</span>
                <span>Role: {invitation.proposedRole}</span>
              </>
            )}
          </div>
        </div>
        <StatusBadge tone={statusTone(invitation.status)}>
          {invitation.status || 'PENDING'}
        </StatusBadge>
      </div>

      {invitation.message && (
        <p className="sb-item-quote">{invitation.message}</p>
      )}

      <div className="sb-item-footer">
        <span className="sb-item-footnote">
          {hasScore ? `Match fit: ${Math.round(score)}%` : 'Team invitation'}
        </span>
        <Link className="sb-inline-link" to="/invitations">
          Review invitation
        </Link>
      </div>
    </article>
  );
}
