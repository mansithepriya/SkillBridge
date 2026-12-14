import { useCallback, useEffect, useState } from 'react';
import {
  acceptInvitation,
  cancelInvitation,
  getIncomingInvitations,
  getSentInvitations,
  rejectInvitation,
} from '../api/invitationsApi';
import InvitationBoxTab from '../components/InvitationBoxTab';

export default function InvitationsPage() {
  const [activeTab, setActiveTab] = useState('incoming');

  // Incoming state
  const [incomingData, setIncomingData] = useState({ summary: null, invitations: [] });
  const [incomingLoading, setIncomingLoading] = useState(true);
  const [incomingError, setIncomingError] = useState(null);
  const [incomingSearchInput, setIncomingSearchInput] = useState('');
  const [incomingSearch, setIncomingSearch] = useState('');
  const [incomingStatus, setIncomingStatus] = useState('ALL');

  // Sent state
  const [sentData, setSentData] = useState({ summary: null, invitations: [] });
  const [sentLoading, setSentLoading] = useState(true);
  const [sentError, setSentError] = useState(null);
  const [sentSearchInput, setSentSearchInput] = useState('');
  const [sentSearch, setSentSearch] = useState('');
  const [sentStatus, setSentStatus] = useState('ALL');

  const loadIncoming = useCallback(async (filters) => {
    setIncomingLoading(true);
    setIncomingError(null);
    try {
      const box = await getIncomingInvitations(filters);
      setIncomingData({
        summary: box?.summary || { total: 0, pending: 0, accepted: 0, declined: 0 },
        invitations: Array.isArray(box?.invitations) ? box.invitations : [],
      });
    } catch (err) {
      setIncomingError(err?.message || 'Unable to load incoming invitations.');
    } finally {
      setIncomingLoading(false);
    }
  }, []);

  const loadSent = useCallback(async (filters) => {
    setSentLoading(true);
    setSentError(null);
    try {
      const box = await getSentInvitations(filters);
      setSentData({
        summary: box?.summary || { total: 0, pending: 0, accepted: 0, declined: 0 },
        invitations: Array.isArray(box?.invitations) ? box.invitations : [],
      });
    } catch (err) {
      setSentError(err?.message || 'Unable to load sent invitations.');
    } finally {
      setSentLoading(false);
    }
  }, []);

  useEffect(() => {
    loadIncoming({ status: incomingStatus, search: incomingSearch });
  }, [loadIncoming, incomingStatus, incomingSearch]);

  useEffect(() => {
    loadSent({ status: sentStatus, search: sentSearch });
  }, [loadSent, sentStatus, sentSearch]);

  async function handleAccept(invitationId) {
    const response = await acceptInvitation(invitationId);
    await loadIncoming({ status: incomingStatus, search: incomingSearch });
    return response;
  }

  async function handleReject(invitationId) {
    const response = await rejectInvitation(invitationId);
    await loadIncoming({ status: incomingStatus, search: incomingSearch });
    return response;
  }

  async function handleCancel(invitationId) {
    const response = await cancelInvitation(invitationId);
    await loadSent({ status: sentStatus, search: sentSearch });
    return response;
  }

  return (
    <div className="sb-dashboard-stack">
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Invitations</h1>
          <p className="sb-page-description">
            Review incoming team invitations and manage invitations you have sent to candidates.
          </p>
        </div>
      </div>

      <div className="sb-tablist" role="tablist" aria-label="Invitation boxes">
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'incoming'}
          className={`sb-tab-btn ${activeTab === 'incoming' ? 'sb-tab-btn-active' : ''}`}
          onClick={() => setActiveTab('incoming')}
        >
          Incoming Invitations
          {incomingData.summary ? ` (${incomingData.summary.pending})` : ''}
        </button>

        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'sent'}
          className={`sb-tab-btn ${activeTab === 'sent' ? 'sb-tab-btn-active' : ''}`}
          onClick={() => setActiveTab('sent')}
        >
          Sent Invitations
          {sentData.summary ? ` (${sentData.summary.pending})` : ''}
        </button>
      </div>

      {activeTab === 'incoming' ? (
        <InvitationBoxTab
          key="incoming"
          mode="incoming"
          summary={incomingData.summary}
          invitations={incomingData.invitations}
          loading={incomingLoading}
          error={incomingError}
          statusFilter={incomingStatus}
          searchInput={incomingSearchInput}
          onSearchInputChange={setIncomingSearchInput}
          onApplySearch={() => setIncomingSearch(incomingSearchInput.trim())}
          onStatusFilterChange={setIncomingStatus}
          onClearFilters={() => {
            setIncomingSearchInput('');
            setIncomingSearch('');
            setIncomingStatus('ALL');
          }}
          onRetry={() => loadIncoming({ status: incomingStatus, search: incomingSearch })}
          onAccept={handleAccept}
          onReject={handleReject}
        />
      ) : (
        <InvitationBoxTab
          key="sent"
          mode="sent"
          summary={sentData.summary}
          invitations={sentData.invitations}
          loading={sentLoading}
          error={sentError}
          statusFilter={sentStatus}
          searchInput={sentSearchInput}
          onSearchInputChange={setSentSearchInput}
          onApplySearch={() => setSentSearch(sentSearchInput.trim())}
          onStatusFilterChange={setSentStatus}
          onClearFilters={() => {
            setSentSearchInput('');
            setSentSearch('');
            setSentStatus('ALL');
          }}
          onRetry={() => loadSent({ status: sentStatus, search: sentSearch })}
          onCancel={handleCancel}
        />
      )}
    </div>
  );
}
