import { apiClient } from './apiClient';

export const PROJECT_STATUSES = ['OPEN', 'IN_PROGRESS', 'COMPLETED', 'CLOSED'];

export const PROJECT_STATUS_LABELS = {
  OPEN: 'Open',
  IN_PROGRESS: 'In Progress',
  COMPLETED: 'Completed',
  CLOSED: 'Closed',
};

export function listProjects({ search, status, mine } = {}) {
  const params = new URLSearchParams();
  if (search && search.trim()) {
    params.set('search', search.trim());
  }
  if (status && PROJECT_STATUSES.includes(status)) {
    params.set('status', status);
  }
  if (mine) {
    params.set('mine', 'true');
  }
  const query = params.toString();
  return apiClient.get(query ? `/api/projects?${query}` : '/api/projects');
}

export function getProject(projectId) {
  return apiClient.get(`/api/projects/${projectId}`);
}

export function createProject({ title, description, category, maxTeamSize, deadlineWeeks }) {
  return apiClient.post('/api/projects', {
    title: title.trim(),
    description: description.trim(),
    category: category?.trim() || '',
    maxTeamSize: Number(maxTeamSize),
    deadlineWeeks: Number(deadlineWeeks),
  });
}

export function updateProject(
  projectId,
  { title, description, category, status, maxTeamSize, deadlineWeeks }
) {
  return apiClient.put(`/api/projects/${projectId}`, {
    title: title.trim(),
    description: description.trim(),
    category: category?.trim() || '',
    status,
    maxTeamSize: Number(maxTeamSize),
    deadlineWeeks: Number(deadlineWeeks),
  });
}

export function deleteProject(projectId) {
  return apiClient.delete(`/api/projects/${projectId}`);
}

export function listProjectRequirements(projectId) {
  return apiClient.get(`/api/projects/${projectId}/requirements`);
}

export function addProjectRequirement(
  projectId,
  { skillName, category, minProficiency, weight, mandatory }
) {
  return apiClient.post(`/api/projects/${projectId}/requirements`, {
    skillName: skillName.trim(),
    category: category?.trim() || '',
    minProficiency: Number(minProficiency),
    weight: Number(weight),
    mandatory: Boolean(mandatory),
  });
}

export function updateProjectRequirement(
  projectId,
  skillId,
  { minProficiency, weight, mandatory }
) {
  return apiClient.put(`/api/projects/${projectId}/requirements/${skillId}`, {
    minProficiency: Number(minProficiency),
    weight: Number(weight),
    mandatory: Boolean(mandatory),
  });
}

export function removeProjectRequirement(projectId, skillId) {
  return apiClient.delete(`/api/projects/${projectId}/requirements/${skillId}`);
}
