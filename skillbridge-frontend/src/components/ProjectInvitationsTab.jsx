import { useState } from 'react';
import { ApiError } from '../api/apiClient';
import { INVITATION_STATUS_LABELS } from '../api/invitationsApi';
import EmptyState from './EmptyState';
import ErrorState from './ErrorState';
import StatusBadge from './StatusBadge';

function statusTone(status) {
  switch ((status || '').toUpperCase()) {
    case 'ACCEPTED':
      return 'success';
    case 'PENDING':
      return 'warning';
    default:
      return 'info';
  }
}

export default function ProjectInvitationsTab({
  invitations,
  loading,
  error,
  onRefresh,
  onCancelInvitation,
}) {
  const [confirmCancelId, setConfirmCancelId] = useState(null);
  const [cancellingId, setCancellingId] = useState(null);
  const [feedback, setFeedback] = useState(null);

  async function handleConfirmCancel(invitation) {
    setFeedback(null);
    setCancellingId(invitation.id);
    try {
      await onCancelInvitation(invitation.id);
      setConfirmCancelId(null);
      setFeedback({
        tone: 'success',
        message: `Cancelled invitation to ${invitation.recipientName}.`,
      });
    } catch (err) {
      setFeedback({
        tone: 'error',
        message: err instanceof ApiError ? err.message : 'Unable to cancel invitation right now.',
      });
    } finally {
      setCancellingId(null);
    }
  }

  return (
    <div className="sb-matching-tab-body">
      <div className="sb-matching-toolbar">
        <p className="sb-field-hint">
          Track invitations sent for this project and cancel pending invitations when needed.
        </p>
        <button type="button" className="sb-btn sb-btn-sm" onClick={onRefresh} disabled={loading}>
          {loading ? 'Refreshing...' : 'Refresh'}
        </button>
      </div>

      {feedback && (
        <div
          className={`sb-alert ${feedback.tone === 'success' ? 'sb-alert-success' : 'sb-alert-error'}`}
          role={feedback.tone === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      {loading ? (
        <div className="sb-item-list" role="status" aria-busy="true" aria-label="Loading project invitations">
          {[0, 1].map((idx) => (
            <div key={idx} className="sb-skeleton sb-skeleton-row" />
          ))}
        </div>
      ) : error ? (
        <ErrorState
          title="Unable to load project invitations"
          message={error}
          onRetry={onRefresh}
        />
      ) : !invitations || invitations.length === 0 ? (
        <EmptyState
          title="No invitations sent for this project yet"
          description="Use Candidate Ranking to invite eligible students to your team."
        />
      ) : (
        <div className="sb-item-list" aria-label="Project invitations">
          {invitations.map((inv) => {
            const isPending = (inv.status || '').toUpperCase() === 'PENDING';
            const isConfirming = confirmCancelId === inv.id;
            const score = Number(inv.matchScoreSnapshot);

            return (
              <article key={inv.id} className="sb-item-card">
                <div className="sb-item-header">
                  <div className="sb-item-title-group">
                    <div className="sb-item-title-row">
                      <h3 className="sb-item-title">{inv.recipientName}</h3>
                      <StatusBadge tone={statusTone(inv.status)}>
                        {INVITATION_STATUS_LABELS[inv.status] || inv.status}
                      </StatusBadge>
                    </div>
                    <div className="sb-item-meta">
                      {inv.proposedRole && <span>Role: {inv.proposedRole}</span>}
                      {Number.isFinite(score) && score > 0 && (
                        <>
                          {inv.proposedRole && <span aria-hidden="true">·</span>}
                          <span>Match fit: {Math.round(score)}%</span>
                        </>
                      )}
                    </div>
                  </div>

                  {isPending && !isConfirming && (
                    <button
                      type="button"
                      className="sb-btn sb-btn-sm sb-btn-danger-outline"
                      onClick={() => {
                        setFeedback(null);
                        setConfirmCancelId(inv.id);
                      }}
                    >
                      Cancel Invitation
                    </button>
                  )}
                </div>

                {inv.message && <p className="sb-item-quote">{inv.message}</p>}

                {isPending && isConfirming && (
                  <div className="sb-confirm-remove-bar" role="region" aria-label={`Cancel invitation to ${inv.recipientName}`}>
                    <span className="sb-confirm-remove-text">
                      Cancel pending invitation to <strong>{inv.recipientName}</strong>?
                    </span>
                    <div className="sb-skill-actions">
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm sb-btn-danger"
                        onClick={() => handleConfirmCancel(inv)}
                        disabled={cancellingId === inv.id}
                      >
                        {cancellingId === inv.id ? 'Cancelling...' : 'Confirm Cancel'}
                      </button>
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm"
                        onClick={() => setConfirmCancelId(null)}
                        disabled={cancellingId === inv.id}
                      >
                        Keep
                      </button>
                    </div>
                  </div>
                )}
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
