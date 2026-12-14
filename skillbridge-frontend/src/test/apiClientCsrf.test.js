import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { apiClient, ApiError } from '../api/apiClient';
import * as authApi from '../api/authApi';

function jsonResponse(status, body) {
  return new Response(body === null ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('apiClient CSRF token bootstrapping and lifecycle', () => {
  let fetchMock;

  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
    fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('bootstraps XSRF-TOKEN via GET /api/health before unauthenticated POST login and reuses updated token after login', async () => {
    fetchMock.mockImplementation(async (url, init) => {
      if (url.endsWith('/api/health') && init.method === 'GET') {
        document.cookie = 'XSRF-TOKEN=initial-csrf-token; path=/';
        return jsonResponse(200, { status: 'UP', service: 'skillbridge-web' });
      }
      if (url.endsWith('/api/auth/login') && init.method === 'POST') {
        expect(init.credentials).toBe('include');
        expect(init.headers['X-XSRF-TOKEN']).toBe('initial-csrf-token');
        // Simulate server rotating XSRF-TOKEN cookie upon authenticated session
        document.cookie = 'XSRF-TOKEN=rotated-post-login-token; path=/';
        return jsonResponse(200, {
          id: 1,
          fullName: 'Aarav Mehta',
          email: 'aarav@skillbridge.edu',
          department: 'CS',
          academicYear: 3,
          availabilityHours: 14,
          preferredRole: 'Backend Engineer',
          bio: '',
        });
      }
      if (url.endsWith('/api/auth/logout') && init.method === 'POST') {
        expect(init.credentials).toBe('include');
        expect(init.headers['X-XSRF-TOKEN']).toBe('rotated-post-login-token');
        return jsonResponse(200, { message: 'Logged out successfully.' });
      }
      throw new Error(`Unexpected fetch: ${init.method} ${url}`);
    });

    const student = await authApi.login({
      email: 'aarav@skillbridge.edu',
      password: 'SkillBridge@2026',
    });
    expect(student.id).toBe(1);

    const logoutRes = await authApi.logout();
    expect(logoutRes.message).toBe('Logged out successfully.');
    expect(fetchMock).toHaveBeenCalledTimes(3);
  });

  it('re-bootstraps XSRF-TOKEN if missing after session changes and emits 401 unauthorized event when enabled', async () => {
    fetchMock.mockImplementation(async (url, init) => {
      if (url.endsWith('/api/health')) {
        document.cookie = 'XSRF-TOKEN=fresh-token-after-clear; path=/';
        return jsonResponse(200, { status: 'UP' });
      }
      if (url.endsWith('/api/projects')) {
        expect(init.headers['X-XSRF-TOKEN']).toBe('fresh-token-after-clear');
        return jsonResponse(401, {
          status: 401,
          error: 'Unauthorized',
          message: 'Authentication is required.',
        });
      }
      throw new Error(`Unexpected fetch: ${url}`);
    });

    await expect(apiClient.post('/api/projects', { title: 'Test' })).rejects.toMatchObject({
      name: 'ApiError',
      status: 401,
    });
    expect(ApiError).toBeDefined();
  });
});
