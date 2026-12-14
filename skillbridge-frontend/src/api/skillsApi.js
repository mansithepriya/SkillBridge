import { apiClient } from './apiClient';

export function listSkills({ search, category } = {}) {
  const params = new URLSearchParams();
  if (search && search.trim()) {
    params.set('search', search.trim());
  }
  if (category && category.trim()) {
    params.set('category', category.trim());
  }
  const query = params.toString();
  return apiClient.get(query ? `/api/skills?${query}` : '/api/skills');
}
