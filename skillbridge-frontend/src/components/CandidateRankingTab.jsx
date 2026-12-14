import { useMemo, useState } from 'react';
import { ApiError } from '../api/apiClient';
import { MAX_BATCH_INVITATIONS } from '../api/invitationsApi';
import EmptyState from './EmptyState';
import ErrorState from './ErrorState';
import StatusBadge from './StatusBadge';

function formatPercent(value) {
  const num = Number(value) || 0;
  return Number.isInteger(num) ? `${num}%` : `${num.toFixed(1)}%`;
}

function scoreTone(score, allMandatoryMet) {
  if (allMandatoryMet && score >= 75) return 'success';
  if (score >= 45) return 'info';
  return 'warning';
}

function resolveCandidateInviteState(candidate, openSlots, ownerId, projectInvitations) {
  if (candidate.alreadyMember || candidate.studentId === ownerId) {
    return {
      state: 'JOINED',
      eligible: false,
      label: candidate.studentId === ownerId ? 'Project Owner' : 'Existing Member',
      reason: 'Already on this project team',
    };
  }

  let latest = null;
  for (const inv of projectInvitations || []) {
    if (inv.recipientId !== candidate.studentId) continue;
    if (
      !latest ||
      inv.status === 'ACCEPTED' ||
      (inv.status === 'PENDING' && latest.status !== 'ACCEPTED')
    ) {
      latest = inv;
    }
  }

  if (latest?.status === 'ACCEPTED') {
    return {
      state: 'JOINED',
      eligible: false,
      label: '✓ Joined Team',
      reason: 'Already accepted an invitation',
    };
  }
  if (latest?.status === 'PENDING') {
    return {
      state: 'INVITED',
      eligible: false,
      label: '✓ Invited',
      reason: 'Pending invitation already sent',
    };
  }
  if (openSlots <= 0) {
    return {
      state: 'FULL',
      eligible: false,
      label: 'Team Full',
      reason: 'No open slots remaining on this project',
    };
  }
  if (latest?.status === 'REJECTED') {
    return {
      state: 'DECLINED',
      eligible: true,
      label: 'Declined',
      reason: null,
    };
  }
  return {
    state: 'AVAILABLE',
    eligible: true,
    label: null,
    reason: null,
  };
}

export default function CandidateRankingTab({
  candidates,
  project,
  projectInvitations = [],
  loading,
  error,
  includeMembers,
  onToggleIncludeMembers,
  onRefresh,
  onSendInvitation,
  onSendBatchInvitations,
}) {
  const [composerStudentId, setComposerStudentId] = useState(null);
  const [proposedRole, setProposedRole] = useState('');
  const [inviteMessage, setInviteMessage] = useState('');
  const [sendingStudentId, setSendingStudentId] = useState(null);

  const [selectedIds, setSelectedIds] = useState([]);
  const [reviewingBatch, setReviewingBatch] = useState(false);
  const [batchMessage, setBatchMessage] = useState('');
  const [sendingBatch, setSendingBatch] = useState(false);
  const [batchReport, setBatchReport] = useState(null);

  const [inviteFeedback, setInviteFeedback] = useState(null);

  const openSlots = project?.openSlots ?? 0;
  const ownerId = project?.ownerId ?? 0;

  const candidateStates = useMemo(() => {
    const map = new Map();
    for (const entry of candidates || []) {
      const c = entry.candidate || {};
      map.set(
        c.studentId,
        resolveCandidateInviteState(c, openSlots, ownerId, projectInvitations)
      );
    }
    return map;
  }, [candidates, openSlots, ownerId, projectInvitations]);

  const selectedCandidates = useMemo(() => {
    const selectedSet = new Set(selectedIds);
    return (candidates || [])
      .map((entry) => entry.candidate)
      .filter(
        (c) => c && selectedSet.has(c.studentId) && candidateStates.get(c.studentId)?.eligible
      );
  }, [candidates, selectedIds, candidateStates]);

  function openComposer(candidate) {
    setInviteFeedback(null);
    setReviewingBatch(false);
    setComposerStudentId(candidate.studentId);
    setProposedRole(candidate.preferredRole || '');
    setInviteMessage('');
  }

  async function handleSendSingle(event, candidate) {
    event.preventDefault();
    if (!onSendInvitation) return;
    setInviteFeedback(null);
    setSendingStudentId(candidate.studentId);
    try {
      await onSendInvitation({
        recipientId: candidate.studentId,
        proposedRole,
        message: inviteMessage,
      });
      setComposerStudentId(null);
      setSelectedIds((prev) => prev.filter((id) => id !== candidate.studentId));
      setInviteFeedback({
        tone: 'success',
        message: `Invitation sent successfully to ${candidate.fullName}.`,
      });
    } catch (err) {
      setInviteFeedback({
        tone: 'error',
        message:
          err instanceof ApiError
            ? err.message
            : `Unable to invite ${candidate.fullName} right now.`,
      });
    } finally {
      setSendingStudentId(null);
    }
  }

  function toggleSelection(studentId) {
    setInviteFeedback(null);
    setBatchReport(null);
    setSelectedIds((prev) => {
      if (prev.includes(studentId)) {
        return prev.filter((id) => id !== studentId);
      }
      if (prev.length >= MAX_BATCH_INVITATIONS) {
        return prev;
      }
      return [...prev, studentId];
    });
  }

  async function handleConfirmBatchSend() {
    if (!onSendBatchInvitations || selectedCandidates.length === 0) return;
    setInviteFeedback(null);
    setBatchReport(null);
    setSendingBatch(true);
    try {
      const recipients = selectedCandidates.map((c) => ({
        recipientId: c.studentId,
        proposedRole: c.preferredRole || '',
        message: batchMessage.trim(),
      }));
      const result = await onSendBatchInvitations(recipients);
      setBatchReport(result);
      setReviewingBatch(false);
      setSelectedIds([]);
      setBatchMessage('');
    } catch (err) {
      setInviteFeedback({
        tone: 'error',
        message:
          err instanceof ApiError
            ? err.message
            : 'Unable to send batch invitations right now.',
      });
    } finally {
      setSendingBatch(false);
    }
  }

  return (
    <div className="sb-matching-tab-body">
      <div className="sb-matching-toolbar">
        <p className="sb-field-hint">
          Ranked by mandatory requirements met, weighted skill score, proficiency surplus, and availability.
        </p>

        <div className="sb-matching-toolbar-actions">
          <label className="sb-checkbox-label sb-filter-toggle" htmlFor="matching-include-members">
            <input
              id="matching-include-members"
              type="checkbox"
              checked={includeMembers}
              onChange={(e) => onToggleIncludeMembers(e.target.checked)}
              disabled={loading}
            />
            <span>Include current members</span>
          </label>
          <button type="button" className="sb-btn sb-btn-sm" onClick={onRefresh} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh'}
          </button>
        </div>
      </div>

      {onSendInvitation && openSlots <= 0 && !loading && (
        <div className="sb-alert sb-alert-info" role="status">
          This project has no open slots remaining; new invitations are disabled.
        </div>
      )}

      {inviteFeedback && (
        <div
          className={`sb-alert ${inviteFeedback.tone === 'success' ? 'sb-alert-success' : 'sb-alert-error'}`}
          role={inviteFeedback.tone === 'error' ? 'alert' : 'status'}
        >
          {inviteFeedback.message}
        </div>
      )}

      {batchReport && (
        <div className="sb-card sb-batch-report" role="status" aria-label="Batch invitation results">
          <div className="sb-batch-report-header">
            <strong>Batch Invitation Summary:</strong>{' '}
            <span>{batchReport.succeeded?.length ?? 0} sent</span>,{' '}
            <span>{batchReport.failed?.length ?? 0} failed</span>
          </div>
          {batchReport.succeeded?.length > 0 && (
            <div className="sb-batch-result-list">
              Sent to:{' '}
              {batchReport.succeeded.map((inv) => inv.recipientName).join(', ')}
            </div>
          )}
          {batchReport.failed?.length > 0 && (
            <ul className="sb-gap-summary-list">
              {batchReport.failed.map((fail) => (
                <li key={fail.recipientId}>
                  <strong>{fail.recipientName}:</strong> {fail.reason}
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      {onSendBatchInvitations && selectedCandidates.length > 0 && (
        <div className="sb-card sb-batch-bar" role="region" aria-label="Batch invitation selection">
          <div className="sb-batch-bar-summary">
            <span>
              <strong>{selectedCandidates.length}</strong> / {MAX_BATCH_INVITATIONS} eligible candidate(s) selected
            </span>
            <div className="sb-skill-actions">
              {!reviewingBatch && (
                <button
                  type="button"
                  className="sb-btn sb-btn-sm sb-btn-primary"
                  onClick={() => setReviewingBatch(true)}
                  disabled={sendingBatch}
                >
                  Review & Send ({selectedCandidates.length})
                </button>
              )}
              <button
                type="button"
                className="sb-btn sb-btn-sm"
                onClick={() => {
                  setSelectedIds([]);
                  setReviewingBatch(false);
                }}
                disabled={sendingBatch}
              >
                Clear Selection
              </button>
            </div>
          </div>

          {reviewingBatch && (
            <div className="sb-batch-review-panel">
              <p className="sb-field-hint">
                Recipients: {selectedCandidates.map((c) => `${c.fullName}${c.preferredRole ? ` (${c.preferredRole})` : ''}`).join(', ')}
              </p>
              <div className="sb-field">
                <label className="sb-label" htmlFor="batch-invite-message">
                  Shared invitation message <span className="sb-label-optional">(optional)</span>
                </label>
                <input
                  id="batch-invite-message"
                  type="text"
                  className="sb-input"
                  value={batchMessage}
                  onChange={(e) => setBatchMessage(e.target.value)}
                  placeholder="We would love to collaborate with you on this project."
                  disabled={sendingBatch}
                />
              </div>
              <div className="sb-form-actions">
                <button
                  type="button"
                  className="sb-btn sb-btn-sm sb-btn-primary"
                  onClick={handleConfirmBatchSend}
                  disabled={sendingBatch}
                >
                  {sendingBatch ? 'Sending Batch...' : `Confirm & Send ${selectedCandidates.length} Invitation(s)`}
                </button>
                <button
                  type="button"
                  className="sb-btn sb-btn-sm"
                  onClick={() => setReviewingBatch(false)}
                  disabled={sendingBatch}
                >
                  Cancel
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      {loading ? (
        <div className="sb-item-list" role="status" aria-busy="true" aria-label="Loading candidate rankings">
          {[0, 1, 2].map((idx) => (
            <div key={idx} className="sb-skeleton sb-skeleton-row" />
          ))}
        </div>
      ) : error ? (
        <ErrorState title="Unable to rank candidates" message={error} onRetry={onRefresh} />
      ) : !candidates || candidates.length === 0 ? (
        <EmptyState
          title="No candidates available"
          description="No eligible student candidates matched the current filter criteria."
        />
      ) : (
        <div className="sb-item-list" aria-label="Ranked candidates">
          {candidates.map((entry, index) => {
            const candidate = entry.candidate || {};
            const details = Array.isArray(entry.details) ? entry.details : [];
            const mandatoryText =
              entry.mandatoryTotal > 0
                ? `${entry.mandatoryMet}/${entry.mandatoryTotal} mandatory met`
                : 'No mandatory skills';

            const invState = candidateStates.get(candidate.studentId) || {
              state: candidate.alreadyMember ? 'JOINED' : 'AVAILABLE',
              eligible: !candidate.alreadyMember && openSlots > 0,
              label: candidate.alreadyMember ? 'Existing Member' : null,
              reason: null,
            };

            const isChecked = selectedIds.includes(candidate.studentId);
            const batchLimitReached = !isChecked && selectedIds.length >= MAX_BATCH_INVITATIONS;
            const isComposing = composerStudentId === candidate.studentId;
            const isSendingThis = sendingStudentId === candidate.studentId;

            return (
              <article key={candidate.studentId ?? index} className="sb-item-card">
                <div className="sb-item-header">
                  <div className="sb-item-title-group">
                    <div className="sb-item-title-row">
                      {onSendBatchInvitations && (
                        <input
                          type="checkbox"
                          checked={isChecked}
                          disabled={!invState.eligible || batchLimitReached || sendingBatch}
                          onChange={() => toggleSelection(candidate.studentId)}
                          aria-label={`Select ${candidate.fullName} for batch invite`}
                          title={invState.reason || 'Select for batch invitation'}
                        />
                      )}
                      <span className="sb-rank-pill">#{index + 1}</span>
                      <h3 className="sb-item-title">{candidate.fullName}</h3>
                      <StatusBadge tone={candidate.alreadyMember ? 'info' : 'success'}>
                        {candidate.alreadyMember ? 'Existing Member' : 'Eligible Candidate'}
                      </StatusBadge>
                      {invState.label && !candidate.alreadyMember && (
                        <StatusBadge
                          tone={
                            invState.state === 'INVITED' || invState.state === 'JOINED'
                              ? 'success'
                              : 'warning'
                          }
                        >
                          {invState.label}
                        </StatusBadge>
                      )}
                    </div>

                    <div className="sb-item-meta">
                      {candidate.department && <span>{candidate.department}</span>}
                      {candidate.academicYear > 0 && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span>Year {candidate.academicYear}</span>
                        </>
                      )}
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

                  <div className="sb-candidate-right-col">
                    <div className="sb-matching-score-badges">
                      <StatusBadge tone={scoreTone(entry.weightedScorePercent, entry.allMandatoryMet)}>
                        {formatPercent(entry.weightedScorePercent)} fit
                      </StatusBadge>
                      <StatusBadge tone={entry.allMandatoryMet ? 'success' : 'warning'}>
                        {mandatoryText}
                      </StatusBadge>
                    </div>

                    {onSendInvitation && invState.eligible && !isComposing && (
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm sb-btn-primary"
                        onClick={() => openComposer(candidate)}
                        disabled={isSendingThis || sendingBatch}
                      >
                        {invState.state === 'DECLINED'
                          ? `Re-invite ${candidate.fullName}`
                          : `Invite ${candidate.fullName}`}
                      </button>
                    )}
                  </div>
                </div>

                {onSendInvitation && !invState.eligible && invState.reason && (
                  <p className="sb-field-hint">Not invitable: {invState.reason}</p>
                )}

                {isComposing && (
                  <form
                    className="sb-invite-composer"
                    onSubmit={(e) => handleSendSingle(e, candidate)}
                    noValidate
                  >
                    <div className="sb-form-grid">
                      <div className="sb-field">
                        <label
                          className="sb-label"
                          htmlFor={`invite-role-${candidate.studentId}`}
                        >
                          Proposed role
                        </label>
                        <input
                          id={`invite-role-${candidate.studentId}`}
                          type="text"
                          maxLength={80}
                          className="sb-input"
                          value={proposedRole}
                          onChange={(e) => setProposedRole(e.target.value)}
                          placeholder="Backend Developer"
                          disabled={isSendingThis}
                        />
                      </div>
                      <div className="sb-field">
                        <label
                          className="sb-label"
                          htmlFor={`invite-msg-${candidate.studentId}`}
                        >
                          Message <span className="sb-label-optional">(optional)</span>
                        </label>
                        <input
                          id={`invite-msg-${candidate.studentId}`}
                          type="text"
                          maxLength={2000}
                          className="sb-input"
                          value={inviteMessage}
                          onChange={(e) => setInviteMessage(e.target.value)}
                          placeholder="Join our project team!"
                          disabled={isSendingThis}
                        />
                      </div>
                    </div>
                    <div className="sb-form-actions">
                      <button
                        type="submit"
                        className="sb-btn sb-btn-sm sb-btn-primary"
                        disabled={isSendingThis}
                      >
                        {isSendingThis ? 'Sending...' : 'Send Invitation'}
                      </button>
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm"
                        onClick={() => setComposerStudentId(null)}
                        disabled={isSendingThis}
                      >
                        Cancel
                      </button>
                    </div>
                  </form>
                )}

                {entry.explanationSummary && (
                  <p className="sb-item-summary">{entry.explanationSummary}</p>
                )}

                {(entry.matchedSkillsText || entry.missingSkillsText) && (
                  <div className="sb-match-text-grid">
                    {entry.matchedSkillsText && (
                      <div className="sb-match-text-box">
                        <span className="sb-match-text-label">Matched:</span>{' '}
                        <span>{entry.matchedSkillsText}</span>
                      </div>
                    )}
                    {entry.missingSkillsText && (
                      <div className="sb-match-text-box">
                        <span className="sb-match-text-label">Gaps:</span>{' '}
                        <span>{entry.missingSkillsText}</span>
                      </div>
                    )}
                  </div>
                )}

                {details.length > 0 && (
                  <div className="sb-breakdown-list" aria-label={`Skill breakdown for ${candidate.fullName}`}>
                    {details.map((detail) => {
                      const isMet = detail.studentLevel >= detail.requiredLevel;
                      return (
                        <div key={detail.skillId} className="sb-breakdown-row">
                          <div className="sb-breakdown-skill">
                            <span className="sb-breakdown-skill-name">{detail.skillName}</span>
                            <StatusBadge tone={detail.mandatory ? 'warning' : 'info'}>
                              {detail.mandatory ? 'Mandatory' : 'Optional'}
                            </StatusBadge>
                          </div>
                          <div className="sb-breakdown-stats">
                            <span>
                              Student Lv {detail.studentLevel} / Req Lv {detail.requiredLevel}
                            </span>
                            <span aria-hidden="true">·</span>
                            <span>Weight {detail.weight}</span>
                            <span aria-hidden="true">·</span>
                            <span className={isMet ? 'sb-status-met-text' : 'sb-status-gap-text'}>
                              {detail.statusLabel || (isMet ? 'Met' : 'Gap')}
                            </span>
                          </div>
                        </div>
                      );
                    })}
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
