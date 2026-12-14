import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ApiError } from '../api/apiClient';
import {
  INVITATION_STATUS_FILTERS,
  INVITATION_STATUS_LABELS,
} from '../api/invitationsApi';
import EmptyState from './EmptyState';
import ErrorState from './ErrorState';
import MetricCard from './MetricCard';
import StatusBadge from './StatusBadge';

const MESSAGE_COLLAPSE_LENGTH = 160;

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

function formatDateTime(isoValue) {
  if (!isoValue) return null;
  const parsed = new Date(isoValue);
  if (Number.isNaN(parsed.getTime())) {
    return null;
  }
  return parsed.toLocaleString();
}

export default function InvitationBoxTab({
  mode, // 'incoming' | 'sent'
  summary,
  invitations,
  loading,
  error,
  statusFilter,
  searchInput,
  onSearchInputChange,
  onApplySearch,
  onStatusFilterChange,
  onClearFilters,
  onRetry,
  onAccept,
  onReject,
  onCancel,
}) {
  const isIncoming = mode === 'incoming';
  const [expandedIds, setExpandedIds] = useState(() => new Set());
  const [pendingConfirm, setPendingConfirm] = useState(null); // { id, action: 'accept'|'reject'|'cancel' }
  const [processingId, setProcessingId] = useState(null);
  const [feedback, setFeedback] = useState(null);

  const hasActiveFilters = Boolean(searchInput.trim() || (statusFilter && statusFilter !== 'ALL'));

  function toggleExpand(id) {
    setExpandedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  }

  async function executeAction(invitation, action) {
    setFeedback(null);
    setProcessingId(invitation.id);
    try {
      let response;
      if (action === 'accept') {
        response = await onAccept(invitation.id);
      } else if (action === 'reject') {
        response = await onReject(invitation.id);
      } else {
        response = await onCancel(invitation.id);
      }
      setPendingConfirm(null);
      setFeedback({
        tone: 'success',
        message: response?.message || 'Invitation updated successfully.',
      });
    } catch (err) {
      setFeedback({
        tone: 'error',
        message:
          err instanceof ApiError
            ? err.message
            : 'Unable to update invitation right now. Please try again.',
      });
    } finally {
      setProcessingId(null);
    }
  }

  return (
    <div className="sb-dashboard-stack">
      <div className="sb-metrics-grid" aria-label={`${mode} invitation summary`}>
        <MetricCard label="Total" value={summary?.total ?? 0} helper="All records" />
        <MetricCard label="Pending" value={summary?.pending ?? 0} helper="Awaiting action" accent />
        <MetricCard label="Accepted" value={summary?.accepted ?? 0} helper="Joined teams" />
        <MetricCard label="Declined" value={summary?.declined ?? 0} helper="Declined responses" />
      </div>

      <section className="sb-card sb-filter-bar" aria-label={`${mode} invitation filters`}>
        <form
          className="sb-filter-search-group"
          onSubmit={(e) => {
            e.preventDefault();
            onApplySearch();
          }}
        >
          <label className="sb-sr-only" htmlFor={`${mode}-inv-search`}>
            Search invitations
          </label>
          <input
            id={`${mode}-inv-search`}
            type="search"
            className="sb-input"
            placeholder={
              isIncoming
                ? 'Search by project, sender, role, or message...'
                : 'Search by project, recipient, role, or message...'
            }
            value={searchInput}
            onChange={(e) => onSearchInputChange(e.target.value)}
          />
          <button type="submit" className="sb-btn">
            Search
          </button>
        </form>

        <div className="sb-filter-controls">
          <div className="sb-filter-select-wrap">
            <label className="sb-sr-only" htmlFor={`${mode}-inv-status`}>
              Filter by invitation status
            </label>
            <select
              id={`${mode}-inv-status`}
              className="sb-select"
              value={statusFilter}
              onChange={(e) => onStatusFilterChange(e.target.value)}
            >
              {INVITATION_STATUS_FILTERS.map((st) => (
                <option key={st} value={st}>
                  {INVITATION_STATUS_LABELS[st] || st}
                </option>
              ))}
            </select>
          </div>

          {hasActiveFilters && (
            <button type="button" className="sb-btn sb-btn-sm" onClick={onClearFilters}>
              Clear filters
            </button>
          )}
        </div>
      </section>

      {feedback && (
        <div
          className={`sb-alert ${feedback.tone === 'success' ? 'sb-alert-success' : 'sb-alert-error'}`}
          role={feedback.tone === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      {loading ? (
        <div
          className="sb-item-list"
          role="status"
          aria-busy="true"
          aria-label={`Loading ${mode} invitations`}
        >
          {[0, 1, 2].map((idx) => (
            <div key={idx} className="sb-skeleton sb-skeleton-row" />
          ))}
        </div>
      ) : error ? (
        <ErrorState
          title={`Unable to load ${mode} invitations`}
          message={error}
          onRetry={onRetry}
        />
      ) : invitations.length === 0 ? (
        <div className="sb-card">
          <EmptyState
            title={
              hasActiveFilters
                ? `No ${mode} invitations match your filters`
                : isIncoming
                  ? 'No incoming invitations yet'
                  : 'No sent invitations yet'
            }
            description={
              hasActiveFilters
                ? 'Try resetting your search keyword or status filter.'
                : isIncoming
                  ? 'When project owners invite you to collaborate, their invitations will appear here.'
                  : 'Open one of your owned projects and rank candidates to send team invitations.'
            }
            action={
              hasActiveFilters ? (
                <button type="button" className="sb-btn" onClick={onClearFilters}>
                  Reset Filters
                </button>
              ) : !isIncoming ? (
                <Link className="sb-btn sb-btn-primary" to="/projects">
                  Go to Projects
                </Link>
              ) : null
            }
          />
        </div>
      ) : (
        <div className="sb-item-list" aria-label={`${mode} invitations list`}>
          {invitations.map((inv) => {
            const normalizedStatus = (inv.status || 'PENDING').toUpperCase();
            const isPending = normalizedStatus === 'PENDING';
            const score = Number(inv.matchScoreSnapshot);
            const hasScore = Number.isFinite(score) && score > 0;
            const createdLabel = formatDateTime(inv.createdAt);
            const respondedLabel = formatDateTime(inv.respondedAt);
            const rawMessage = inv.message || '';
            const isLong = rawMessage.length > MESSAGE_COLLAPSE_LENGTH;
            const isExpanded = expandedIds.has(inv.id);
            const displayMessage =
              isLong && !isExpanded
                ? `${rawMessage.slice(0, MESSAGE_COLLAPSE_LENGTH)}...`
                : rawMessage;

            const isConfirmingThis = pendingConfirm?.id === inv.id;
            const isProcessingThis = processingId === inv.id;

            return (
              <article key={inv.id} className="sb-card sb-invitation-card">
                <div className="sb-item-header">
                  <div className="sb-item-title-group">
                    <div className="sb-item-title-row">
                      <h2 className="sb-item-title">
                        <Link className="sb-project-title-link" to={`/projects/${inv.projectId}`}>
                          {inv.projectTitle}
                        </Link>
                      </h2>
                      <StatusBadge tone={statusTone(inv.status)}>
                        {INVITATION_STATUS_LABELS[normalizedStatus] || normalizedStatus}
                      </StatusBadge>
                    </div>

                    <div className="sb-item-meta">
                      <span>
                        {isIncoming ? `From ${inv.senderName}` : `To ${inv.recipientName}`}
                      </span>
                      {inv.proposedRole && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span>Role: {inv.proposedRole}</span>
                        </>
                      )}
                      {hasScore && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span>Match fit: {Math.round(score)}%</span>
                        </>
                      )}
                    </div>
                  </div>

                  {isPending && !isConfirmingThis && (
                    <div className="sb-skill-actions">
                      {isIncoming ? (
                        <>
                          <button
                            type="button"
                            className="sb-btn sb-btn-sm sb-btn-primary"
                            onClick={() => {
                              setFeedback(null);
                              setPendingConfirm({ id: inv.id, action: 'accept' });
                            }}
                            disabled={isProcessingThis}
                            aria-label={`Accept invitation to ${inv.projectTitle}`}
                          >
                            Accept
                          </button>
                          <button
                            type="button"
                            className="sb-btn sb-btn-sm sb-btn-danger-outline"
                            onClick={() => {
                              setFeedback(null);
                              setPendingConfirm({ id: inv.id, action: 'reject' });
                            }}
                            disabled={isProcessingThis}
                            aria-label={`Decline invitation to ${inv.projectTitle}`}
                          >
                            Decline
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          className="sb-btn sb-btn-sm sb-btn-danger-outline"
                          onClick={() => {
                            setFeedback(null);
                            setPendingConfirm({ id: inv.id, action: 'cancel' });
                          }}
                          disabled={isProcessingThis}
                          aria-label={`Cancel invitation to ${inv.recipientName}`}
                        >
                          Cancel Invitation
                        </button>
                      )}
                    </div>
                  )}
                </div>

                {rawMessage && (
                  <div className="sb-invitation-message-box">
                    <p className="sb-item-summary">{displayMessage}</p>
                    {isLong && (
                      <button
                        type="button"
                        className="sb-text-link-btn"
                        onClick={() => toggleExpand(inv.id)}
                      >
                        {isExpanded ? 'Show less' : 'Show more'}
                      </button>
                    )}
                  </div>
                )}

                {isConfirmingThis && (
                  <div
                    className={`sb-confirm-bar ${pendingConfirm.action === 'accept' ? 'sb-confirm-bar-primary' : 'sb-confirm-remove-bar'}`}
                    role="region"
                    aria-label={`Confirm ${pendingConfirm.action} action`}
                  >
                    <span className="sb-confirm-bar-text">
                      {pendingConfirm.action === 'accept' && (
                        <>
                          Accept invitation and join <strong>{inv.projectTitle}</strong>?
                        </>
                      )}
                      {pendingConfirm.action === 'reject' && (
                        <>
                          Decline invitation to <strong>{inv.projectTitle}</strong>?
                        </>
                      )}
                      {pendingConfirm.action === 'cancel' && (
                        <>
                          Cancel pending invitation to <strong>{inv.recipientName}</strong>?
                        </>
                      )}
                    </span>

                    <div className="sb-skill-actions">
                      <button
                        type="button"
                        className={`sb-btn sb-btn-sm ${pendingConfirm.action === 'accept' ? 'sb-btn-primary' : 'sb-btn-danger'}`}
                        onClick={() => executeAction(inv, pendingConfirm.action)}
                        disabled={isProcessingThis}
                      >
                        {isProcessingThis
                          ? 'Processing...'
                          : pendingConfirm.action === 'accept'
                            ? 'Confirm Accept'
                            : pendingConfirm.action === 'reject'
                              ? 'Confirm Decline'
                              : 'Confirm Cancel'}
                      </button>
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm"
                        onClick={() => setPendingConfirm(null)}
                        disabled={isProcessingThis}
                      >
                        Cancel
                      </button>
                    </div>
                  </div>
                )}

                <div className="sb-item-footer">
                  <span className="sb-item-footnote">
                    {createdLabel ? `Sent ${createdLabel}` : 'Invitation'}
                    {respondedLabel ? ` · Responded ${respondedLabel}` : ''}
                  </span>
                  <Link className="sb-inline-link" to={`/projects/${inv.projectId}`}>
                    View project
                  </Link>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
