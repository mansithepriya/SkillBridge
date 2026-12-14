import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import * as authApi from '../api/authApi';
import * as dashboardApi from '../api/dashboardApi';
import * as projectsApi from '../api/projectsApi';
import * as skillsApi from '../api/skillsApi';
import * as studentApi from '../api/studentApi';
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

vi.mock('../api/projectsApi', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    ...actual,
    listProjects: vi.fn(),
    getProject: vi.fn(),
    createProject: vi.fn(),
    updateProject: vi.fn(),
    deleteProject: vi.fn(),
    listProjectRequirements: vi.fn(),
    addProjectRequirement: vi.fn(),
    updateProjectRequirement: vi.fn(),
    removeProjectRequirement: vi.fn(),
  };
});

vi.mock('../api/studentApi', () => ({
  getMyProfile: vi.fn(),
  updateMyProfile: vi.fn(),
  getMySkills: vi.fn(),
  upsertMySkill: vi.fn(),
  removeMySkill: vi.fn(),
}));

vi.mock('../api/skillsApi', () => ({
  listSkills: vi.fn(),
}));

const AUTHENTICATED_STUDENT = {
  id: 1,
  fullName: 'Alice Sharma',
  email: 'alice@skillbridge.edu',
  department: 'Computer Science',
  academicYear: 3,
  availabilityHours: 15,
  preferredRole: 'Backend Engineer',
  bio: 'Java and Spring Boot',
};

const POPULATED_DASHBOARD = {
  student: {
    id: 1,
    fullName: 'Alice Sharma',
    department: 'Computer Science',
    academicYear: 3,
    availabilityHours: 15,
    preferredRole: 'Backend Engineer',
  },
  skillCount: 4,
  activeProjectCount: 2,
  pendingInvitationCount: 1,
  bestProjectFitPercent: 92.5,
  recommendedOpenProjects: [
    {
      projectId: 11,
      title: 'Backend API Hub',
      category: 'Backend',
      ownerName: 'Bob Verma',
      openSlots: 2,
      maxTeamSize: 4,
      deadlineWeeks: 8,
      weightedScorePercent: 92.5,
      mandatoryMet: 2,
      mandatoryTotal: 2,
      allMandatoryMet: true,
      explanationSummary: 'Strong Java & Spring Boot match covering all mandatory requirements.',
      details: [
        {
          skillId: 1,
          skillName: 'Java',
          category: 'Backend',
          studentLevel: 5,
          requiredLevel: 4,
          weight: 5,
          mandatory: true,
          satisfactionRatio: 1,
          weightedContribution: 50,
          statusLabel: 'Met',
        },
        {
          skillId: 3,
          skillName: 'Spring Boot',
          category: 'Backend',
          studentLevel: 4,
          requiredLevel: 4,
          weight: 4,
          mandatory: false,
          satisfactionRatio: 1,
          weightedContribution: 42.5,
          statusLabel: 'Met',
        },
      ],
    },
  ],
  pendingIncomingInvitations: [
    {
      id: 42,
      projectId: 15,
      projectTitle: 'Campus Study Planner',
      senderId: 2,
      senderName: 'Bob Verma',
      recipientId: 1,
      recipientName: 'Alice Sharma',
      proposedRole: 'API Lead',
      message: 'Would love your help building our Spring Boot services.',
      matchScoreSnapshot: 88.4,
      status: 'PENDING',
      createdAt: '2026-12-10T10:00:00',
      respondedAt: null,
    },
  ],
};

function renderAuthenticatedDashboard(initialRoute = '/dashboard') {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialRoute]}>
        <AppRoutes />
      </MemoryRouter>
    </AuthProvider>
  );
}

describe('Phase 6.3 Application Shell & Dashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    authApi.getCurrentUser.mockResolvedValue(AUTHENTICATED_STUDENT);
    studentApi.getMyProfile.mockResolvedValue(AUTHENTICATED_STUDENT);
    studentApi.getMySkills.mockResolvedValue([]);
    skillsApi.listSkills.mockResolvedValue([]);
    projectsApi.getProject.mockResolvedValue({
      id: 11,
      ownerId: 2,
      ownerName: 'Bob Verma',
      title: 'Backend API Hub',
      description: 'Java backend project',
      category: 'Backend',
      status: 'OPEN',
      maxTeamSize: 4,
      deadlineWeeks: 8,
      openSlots: 2,
      ownedByCurrentUser: false,
      requirements: [],
      members: [],
    });
  });

  it('shows a loading skeleton while dashboard data is being fetched', async () => {
    let resolveDashboard;
    dashboardApi.getDashboard.mockReturnValue(
      new Promise((resolve) => {
        resolveDashboard = resolve;
      })
    );

    renderAuthenticatedDashboard();

    await waitFor(() => {
      expect(screen.getByRole('status', { name: /Loading dashboard summary/i })).toBeInTheDocument();
    });

    resolveDashboard(POPULATED_DASHBOARD);

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Welcome back, Alice Sharma/i })).toBeInTheDocument();
    });
  });

  it('renders backend metrics, recommended open projects, and pending invitations without inventing fields', async () => {
    dashboardApi.getDashboard.mockResolvedValueOnce(POPULATED_DASHBOARD);

    renderAuthenticatedDashboard();

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /Welcome back, Alice Sharma/i })).toBeInTheDocument();
    });

    // Summary metrics
    const metricsRegion = screen.getByRole('region', { name: 'Workspace metrics' });
    expect(within(metricsRegion).getByText('My Skills')).toBeInTheDocument();
    expect(within(metricsRegion).getByText('4')).toBeInTheDocument();
    expect(within(metricsRegion).getByText('Active Projects')).toBeInTheDocument();
    expect(within(metricsRegion).getByText('2')).toBeInTheDocument();
    expect(within(metricsRegion).getByText('Pending Invitations')).toBeInTheDocument();
    expect(within(metricsRegion).getByText('1')).toBeInTheDocument();
    expect(within(metricsRegion).getByText('Best Project Match')).toBeInTheDocument();
    expect(within(metricsRegion).getByText('92.5%')).toBeInTheDocument();

    // Recommended open project
    const recRegion = screen.getByRole('region', { name: 'Recommended open projects' });
    expect(within(recRegion).getByText('Backend API Hub')).toBeInTheDocument();
    expect(within(recRegion).getByText('92.5% match')).toBeInTheDocument();
    expect(within(recRegion).getByText(/Strong Java & Spring Boot match/i)).toBeInTheDocument();
    expect(within(recRegion).getByText('Java (5/4)')).toBeInTheDocument();
    expect(within(recRegion).getByRole('link', { name: /View project/i })).toHaveAttribute(
      'href',
      '/projects/11'
    );

    // Pending invitation summary (read-only link to /invitations, no accept/reject actions)
    const invRegion = screen.getByRole('region', { name: 'Pending invitations' });
    expect(within(invRegion).getByText('Campus Study Planner')).toBeInTheDocument();
    expect(within(invRegion).getByText(/From Bob Verma/i)).toBeInTheDocument();
    expect(within(invRegion).getByText(/Role: API Lead/i)).toBeInTheDocument();
    expect(within(invRegion).getByText('PENDING')).toBeInTheDocument();
    expect(within(invRegion).getByRole('link', { name: /Review invitation/i })).toHaveAttribute(
      'href',
      '/invitations'
    );
    expect(within(invRegion).queryByRole('button', { name: /Accept/i })).not.toBeInTheDocument();
    expect(within(invRegion).queryByRole('button', { name: /Decline/i })).not.toBeInTheDocument();
  });

  it('renders onboarding and empty states when the student has no skills, matches, or invitations', async () => {
    dashboardApi.getDashboard.mockResolvedValueOnce({
      student: {
        id: 2,
        fullName: 'Neha Rao',
        department: 'Software Engineering',
        academicYear: 2,
        availabilityHours: 10,
        preferredRole: 'Full-Stack Developer',
      },
      skillCount: 0,
      activeProjectCount: 0,
      pendingInvitationCount: 0,
      bestProjectFitPercent: 0,
      recommendedOpenProjects: [],
      pendingIncomingInvitations: [],
    });

    renderAuthenticatedDashboard();

    await waitFor(() => {
      expect(screen.getByRole('region', { name: 'Getting started' })).toBeInTheDocument();
    });

    expect(screen.getByText('Set up your collaboration profile')).toBeInTheDocument();
    expect(screen.getByText('No recommended open projects yet')).toBeInTheDocument();
    expect(screen.getByText('No pending invitations')).toBeInTheDocument();
    expect(screen.getByText('0%')).toBeInTheDocument();
  });

  it('shows error state on fetch failure and reloads cleanly when Retry is clicked', async () => {
    dashboardApi.getDashboard
      .mockRejectedValueOnce(new Error('Database temporarily unavailable'))
      .mockResolvedValueOnce(POPULATED_DASHBOARD);

    renderAuthenticatedDashboard();

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Database temporarily unavailable');
    });

    fireEvent.click(screen.getByRole('button', { name: /Try Again/i }));

    await waitFor(() => {
      expect(screen.getByText('Backend API Hub')).toBeInTheDocument();
    });
    expect(dashboardApi.getDashboard).toHaveBeenCalledTimes(2);
  });

  it('supports sidebar, header profile, and dashboard item navigation cleanly', async () => {
    dashboardApi.getDashboard.mockResolvedValue(POPULATED_DASHBOARD);

    renderAuthenticatedDashboard();

    await waitFor(() => {
      expect(screen.getByText('Backend API Hub')).toBeInTheDocument();
    });

    // Sidebar has all 5 primary navigation items + mobile menu toggles
    const sidebar = screen.getByLabelText('Primary navigation');
    expect(within(sidebar).getByRole('link', { name: 'Dashboard' })).toHaveAttribute('href', '/dashboard');
    expect(within(sidebar).getByRole('link', { name: 'My Profile' })).toHaveAttribute('href', '/profile');
    expect(within(sidebar).getByRole('link', { name: 'Projects' })).toHaveAttribute('href', '/projects');
    expect(within(sidebar).getByRole('link', { name: 'Invitations' })).toHaveAttribute('href', '/invitations');
    expect(within(sidebar).getByRole('link', { name: 'My Teams' })).toHaveAttribute('href', '/teams');

    // Navigate via project detail card link
    fireEvent.click(screen.getByRole('link', { name: /View project/i }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Backend API Hub' })).toBeInTheDocument();
    });

    // Navigate via header profile link
    fireEvent.click(screen.getByRole('link', { name: 'Open profile for Alice Sharma' }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'My Profile' })).toBeInTheDocument();
    });

    // Navigate via sidebar back to Dashboard
    fireEvent.click(within(sidebar).getByRole('link', { name: 'Dashboard' }));
    await waitFor(() => {
      expect(screen.getByText('Campus Study Planner')).toBeInTheDocument();
    });
  });
});
