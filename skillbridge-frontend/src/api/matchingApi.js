import { apiClient } from './apiClient';

export function rankCandidates(projectId, { includeMembers = true } = {}) {
  const params = new URLSearchParams();
  params.set('includeMembers', includeMembers ? 'true' : 'false');
  return apiClient.get(`/api/projects/${projectId}/matching/candidates?${params.toString()}`);
}

export function getTeamRecommendations(projectId) {
  return apiClient.get(`/api/projects/${projectId}/matching/recommendations`);
}

export function getTeamSkillGaps(projectId) {
  return apiClient.get(`/api/projects/${projectId}/matching/gaps`);
}
