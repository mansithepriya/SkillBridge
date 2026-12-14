import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import { apiClient } from '../api/apiClient';
import * as authApi from '../api/authApi';
import * as dashboardApi from '../api/dashboardApi';
import { AuthProvider } from '../context/AuthContext';

vi.mock('../api/authApi', () => ({
  register: vi.fn(),
  login: vi.fn(),
  getCurrentUser: vi.fn(),
  logout: vi.fn(),
}));

vi.mock('../api/dashboardApi', () => ({
  getDashboard: vi.fn(),
}));

const SAMPLE_STUDENT = {
  id: 1,
  fullName: 'Aarav Mehta',
  email: 'aarav@skillbridge.edu',
  department: 'Computer Science',
  academicYear: 3,
  availabilityHours: 14,
  preferredRole: 'Backend Engineer',
  bio: 'Java & SQL',
};

function renderWithRoute(initialEntries = ['/dashboard']) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={initialEntries}>
        <AppRoutes />
      </MemoryRouter>
    </AuthProvider>
  );
}

describe('Phase 6.2 Authentication UI & Session Integration', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    dashboardApi.getDashboard.mockResolvedValue({
      student: SAMPLE_STUDENT,
      skillCount: 2,
      activeProjectCount: 1,
      pendingInvitationCount: 0,
      bestProjectFitPercent: 85,
      recommendedOpenProjects: [],
      pendingIncomingInvitations: [],
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('redirects unauthenticated visitors on protected routes to /login after loading state', async () => {
    authApi.getCurrentUser.mockRejectedValueOnce(new Error('Unauthorized'));

    renderWithRoute(['/projects']);

    expect(screen.getByText(/Restoring your SkillBridge session/i)).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Sign in/i })).toBeInTheDocument();
    });
    expect(authApi.getCurrentUser).toHaveBeenCalledTimes(1);
  });

  it('restores authenticated session on startup/refresh and redirects /login and /register to /dashboard', async () => {
    const storageSpy = vi.spyOn(Storage.prototype, 'setItem');
    authApi.getCurrentUser.mockResolvedValueOnce(SAMPLE_STUDENT);

    renderWithRoute(['/login']);

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    });
    expect(screen.getByText('Aarav Mehta')).toBeInTheDocument();
    expect(storageSpy).not.toHaveBeenCalled();
  });

  it('validates registration fields client-side, handles duplicate email 409, and redirects to /login on success without auto-login', async () => {
    authApi.getCurrentUser.mockRejectedValueOnce(new Error('Unauthorized'));
    const { ApiError } = await import('../api/apiClient');

    renderWithRoute(['/register']);

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Create your student account/i })).toBeInTheDocument();
    });

    // Submit empty invalid form -> inline client validation errors, API not called
    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }));
    expect(screen.getByText('Full name is required.')).toBeInTheDocument();
    expect(screen.getByText('Email is required.')).toBeInTheDocument();
    expect(screen.getByText('Password is required.')).toBeInTheDocument();
    expect(screen.getByText('Department is required.')).toBeInTheDocument();
    expect(authApi.register).not.toHaveBeenCalled();

    // Fill valid fields -> simulate 409 duplicate email
    fireEvent.change(screen.getByLabelText(/Full name/i), { target: { value: 'Neha Rao' } });
    fireEvent.change(screen.getByLabelText(/Email address/i), { target: { value: 'neha@university.edu' } });
    fireEvent.change(screen.getByLabelText(/^Password/i), { target: { value: 'StrongPass1!' } });
    fireEvent.change(screen.getByLabelText(/Confirm password/i), { target: { value: 'StrongPass1!' } });
    fireEvent.change(screen.getByLabelText(/Department/i), { target: { value: 'Software Engineering' } });

    authApi.register.mockRejectedValueOnce(
      new ApiError({
        status: 409,
        error: 'Conflict',
        message: 'An account with this email already exists.',
      })
    );

    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('An account with this email already exists.');
    });

    // Now succeed -> redirects to /login with pre-filled email and remains unauthenticated
    authApi.register.mockResolvedValueOnce({
      id: 101,
      fullName: 'Neha Rao',
      email: 'neha@university.edu',
      department: 'Software Engineering',
      academicYear: 3,
      availabilityHours: 10,
      preferredRole: 'Full-Stack Developer',
      bio: '',
    });

    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Sign in/i })).toBeInTheDocument();
    });
    expect(screen.getByRole('status')).toHaveTextContent(/Account created for Neha Rao/i);
    expect(screen.getByLabelText(/Email address/i)).toHaveValue('neha@university.edu');
  });

  it('shows generic error on invalid login credentials and navigates to /dashboard on login success', async () => {
    const { ApiError } = await import('../api/apiClient');
    authApi.getCurrentUser.mockRejectedValueOnce(
      new ApiError({ status: 401, error: 'Unauthorized', message: 'Authentication is required.' })
    );

    renderWithRoute(['/login']);

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Sign in/i })).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Email address/i), {
      target: { value: 'aarav@skillbridge.edu' },
    });
    fireEvent.change(screen.getByLabelText(/^Password/i), {
      target: { value: 'WrongPassword!' },
    });

    authApi.login.mockRejectedValueOnce(
      new ApiError({
        status: 401,
        error: 'Unauthorized',
        message: 'Invalid email or password.',
      })
    );

    fireEvent.click(screen.getByRole('button', { name: /Sign In/i }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Invalid email or password.');
    });

    fireEvent.change(screen.getByLabelText(/^Password/i), {
      target: { value: 'SkillBridge@2026' },
    });
    authApi.login.mockResolvedValueOnce(SAMPLE_STUDENT);

    fireEvent.click(screen.getByRole('button', { name: /Sign In/i }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    });
    expect(screen.getByText('Aarav Mehta')).toBeInTheDocument();
  });

  it('logs out cleanly from AppShell and handles an already-expired 401 session gracefully', async () => {
    const { ApiError } = await import('../api/apiClient');

    // Standard logout
    authApi.getCurrentUser.mockResolvedValueOnce(SAMPLE_STUDENT);
    authApi.logout.mockResolvedValueOnce({ message: 'Logged out successfully.' });

    const { unmount } = renderWithRoute(['/dashboard']);
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Sign Out/i }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Sign in/i })).toBeInTheDocument();
    });
    expect(authApi.logout).toHaveBeenCalledTimes(1);
    unmount();

    // Expired session on logout (backend returns 401)
    authApi.getCurrentUser.mockResolvedValueOnce(SAMPLE_STUDENT);
    authApi.logout.mockRejectedValueOnce(
      new ApiError({ status: 401, error: 'Unauthorized', message: 'Authentication is required.' })
    );

    renderWithRoute(['/dashboard']);
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Sign Out/i }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Sign in/i })).toBeInTheDocument();
    });
    expect(screen.getByRole('status')).toHaveTextContent(/already expired/i);
  });

  it('clears session and redirects to /login if a protected API call fails with 401 mid-session', async () => {
    authApi.getCurrentUser.mockResolvedValueOnce(SAMPLE_STUDENT);
    const fetchMock = vi.fn().mockResolvedValueOnce(
      new Response(JSON.stringify({ status: 401, error: 'Unauthorized', message: 'Expired' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' },
      })
    );
    vi.stubGlobal('fetch', fetchMock);

    renderWithRoute(['/dashboard']);
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    });

    await act(async () => {
      await expect(apiClient.get('/api/projects')).rejects.toMatchObject({ status: 401 });
    });

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Sign in/i })).toBeInTheDocument();
    });
    expect(screen.getByRole('status')).toHaveTextContent(/session has expired/i);

    vi.unstubAllGlobals();
  });

  it('displays server-side 400 field validation errors returned by registration endpoint', async () => {
    const { ApiError } = await import('../api/apiClient');
    authApi.getCurrentUser.mockRejectedValueOnce(new Error('Unauthorized'));

    renderWithRoute(['/register']);

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Create your student account/i })).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Full name/i), { target: { value: 'Neha Rao' } });
    fireEvent.change(screen.getByLabelText(/Email address/i), { target: { value: 'neha@university.edu' } });
    fireEvent.change(screen.getByLabelText(/^Password/i), { target: { value: 'StrongPass1!' } });
    fireEvent.change(screen.getByLabelText(/Confirm password/i), { target: { value: 'StrongPass1!' } });
    fireEvent.change(screen.getByLabelText(/Department/i), { target: { value: 'CS' } });

    authApi.register.mockRejectedValueOnce(
      new ApiError({
        status: 400,
        error: 'Bad Request',
        message: 'Validation failed.',
        fieldErrors: {
          academicYear: 'Academic year must be between 1 and 6.',
          password: 'Password must be between 6 and 128 characters.',
        },
      })
    );

    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }));

    await waitFor(() => {
      expect(screen.getByText('Academic year must be between 1 and 6.')).toBeInTheDocument();
      expect(screen.getByText('Password must be between 6 and 128 characters.')).toBeInTheDocument();
    });
  });
});
