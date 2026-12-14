import { apiClient } from './apiClient';

/**
 * Fetches the authenticated student's aggregated dashboard summary.
 */
export function getDashboard() {
  return apiClient.get('/api/dashboard');
}
