import { apiClient } from './apiClient';

export function getMyTeams() {
  return apiClient.get('/api/teams/me');
}

export function getProjectMembers(projectId) {
  return apiClient.get(`/api/projects/${projectId}/members`);
}
