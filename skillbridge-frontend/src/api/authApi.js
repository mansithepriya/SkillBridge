import { apiClient } from './apiClient';

/**
 * Registers a new student account. Does not establish an authenticated session automatically.
 */
export function register({
  fullName,
  email,
  password,
  department,
  academicYear,
  availabilityHours,
  preferredRole,
  bio,
}) {
  return apiClient.post(
    '/api/auth/register',
    {
      fullName: fullName.trim(),
      email: email.trim(),
      password,
      department: department.trim(),
      academicYear: Number(academicYear),
      availabilityHours: Number(availabilityHours),
      preferredRole: preferredRole?.trim() || '',
      bio: bio?.trim() || '',
    },
    { skipUnauthorizedEvent: true }
  );
}

/**
 * Authenticates an existing student using server-managed HTTP session cookies.
 */
export function login({ email, password }) {
  return apiClient.post(
    '/api/auth/login',
    {
      email: email.trim(),
      password,
    },
    { skipUnauthorizedEvent: true }
  );
}

/**
 * Restores the current authenticated student from the active HTTP session.
 */
export function getCurrentUser() {
  return apiClient.get('/api/auth/me', { skipUnauthorizedEvent: true });
}

/**
 * Ends the server-side HTTP session and clears the session cookie.
 */
export function logout() {
  return apiClient.post('/api/auth/logout', undefined, { skipUnauthorizedEvent: true });
}
