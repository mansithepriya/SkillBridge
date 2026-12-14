import { apiClient } from './apiClient';

export const MAX_BATCH_INVITATIONS = 12;

export const INVITATION_STATUS_FILTERS = ['ALL', 'PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED'];

export const INVITATION_STATUS_LABELS = {
  ALL: 'All',
  PENDING: 'Pending',
  ACCEPTED: 'Accepted',
  REJECTED: 'Declined',
  DECLINED: 'Declined',
  CANCELLED: 'Cancelled',
};

export function sendInvitation({ projectId, recipientId, proposedRole, message }) {
  return apiClient.post('/api/invitations', {
    projectId: Number(projectId),
    recipientId: Number(recipientId),
    proposedRole: proposedRole?.trim() || '',
    message: message?.trim() || '',
  });
}

export function sendBatchInvitations({ projectId, recipients }) {
  return apiClient.post('/api/invitations/batch', {
    projectId: Number(projectId),
    recipients: recipients.map((item) => ({
      recipientId: Number(item.recipientId),
      proposedRole: item.proposedRole?.trim() || '',
      message: item.message?.trim() || '',
    })),
  });
}

function buildBoxQuery({ status, search } = {}) {
  const params = new URLSearchParams();
  if (status && status !== 'ALL') {
    params.set('status', status);
  }
  if (search && search.trim()) {
    params.set('search', search.trim());
  }
  const query = params.toString();
  return query ? `?${query}` : '';
}

export function getIncomingInvitations(filters = {}) {
  return apiClient.get(`/api/invitations/incoming${buildBoxQuery(filters)}`);
}

export function getSentInvitations(filters = {}) {
  return apiClient.get(`/api/invitations/sent${buildBoxQuery(filters)}`);
}

export function getProjectInvitations(projectId) {
  return apiClient.get(`/api/projects/${projectId}/invitations`);
}

export function acceptInvitation(invitationId) {
  return apiClient.post(`/api/invitations/${invitationId}/accept`);
}

export function rejectInvitation(invitationId) {
  return apiClient.post(`/api/invitations/${invitationId}/reject`);
}

export function cancelInvitation(invitationId) {
  return apiClient.post(`/api/invitations/${invitationId}/cancel`);
}
