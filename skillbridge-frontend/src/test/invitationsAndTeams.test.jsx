import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import * as authApi from '../api/authApi';
import * as invitationsApi from '../api/invitationsApi';
import * as matchingApi from '../api/matchingApi';
import * as projectsApi from '../api/projectsApi';
import * as skillsApi from '../api/skillsApi';
import * as teamsApi from '../api/teamsApi';
import { AuthProvider } from '../context/AuthContext';

vi.mock('../api/authApi', () => ({
  register: vi.fn(),
  login: vi.fn(),
  getCurrentUser: vi.fn(),
  logout: vi.fn(),
}));

vi.mock('../api/invitationsApi', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    ...actual,
    sendInvitation: vi.fn(),
    sendBatchInvitations: vi.fn(),
    getIncomingInvitations: vi.fn(),
    getSentInvitations: vi.fn(),
    getProjectInvitations: vi.fn(),
    acceptInvitation: vi.fn(),
    rejectInvitation: vi.fn(),
    cancelInvitation: vi.fn(),
  };
});

vi.mock('../api/teamsApi', () => ({
  getMyTeams: vi.fn(),
  getProjectMembers: vi.fn(),
}));

vi.mock('../api/projectsApi', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    ...actual,
    listProjects: vi.fn(),
    getProject: vi.fn(),
  };
});

vi.mock('../api/matchingApi', () => ({
  rankCandidates: vi.fn(),
  getTeamRecommendations: vi.fn(),
  getTeamSkillGaps: vi.fn(),
}));

vi.mock('../api/skillsApi', () => ({
  listSkills: vi.fn(),
}));

const CURRENT_USER = {
  id: 1,
  fullName: 'Alice Sharma',
  email: 'alice@skillbridge.edu',
  department: 'Computer Science',
  academicYear: 3,
  availabilityHours: 15,
  preferredRole: 'Backend Lead',
  bio: '',
};

const OWNED_PROJECT = {
  id: 10,
  ownerId: 1,
  ownerName: 'Alice Sharma',
  title: 'SkillBridge Platform',
  description: 'Collaboration web app.',
  category: 'Web',
  status: 'OPEN',
  maxTeamSize: 4,
  deadlineWeeks: 8,
  openSlots: 2,
  ownedByCurrentUser: true,
  createdAt: '2026-12-01T10:00:00',
  requirements: [],
  members: [
    {
      studentId: 1,
      fullName: 'Alice Sharma',
      department: 'Computer Science',
      projectRole: 'Project Lead',
      joinedAt: '2026-12-01T10:00:00',
    },
  ],
};

const RANKED_CANDIDATES = [
  {
    candidate: {
      studentId: 3,
      fullName: 'Meera Nair',
      department: 'Computer Science',
      academicYear: 3,
      availabilityHours: 12,
      preferredRole: 'Full-Stack',
      alreadyMember: false,
    },
    weightedScorePercent: 95,
    mandatoryMet: 2,
    mandatoryTotal: 2,
    allMandatoryMet: true,
    explanationSummary: '95% weighted fit',
    matchedSkillsText: 'React, Java',
    missingSkillsText: '',
    details: [],
  },
  {
    candidate: {
      studentId: 4,
      fullName: 'Rohan Das',
      department: 'IT',
      academicYear: 4,
      availabilityHours: 14,
      preferredRole: 'API Engineer',
      alreadyMember: false,
    },
    weightedScorePercent: 80,
    mandatoryMet: 1,
    mandatoryTotal: 2,
    allMandatoryMet: false,
    explanationSummary: '80% weighted fit',
    matchedSkillsText: 'Java',
    missingSkillsText: 'React',
    details: [],
  },
  {
    candidate: {
      studentId: 5,
      fullName: 'Kiran Rao',
      department: 'Data Science',
      academicYear: 2,
      availabilityHours: 10,
      preferredRole: 'Contributor',
      alreadyMember: true,
    },
    weightedScorePercent: 40,
    mandatoryMet: 0,
    mandatoryTotal: 2,
    allMandatoryMet: false,
    explanationSummary: 'Already a member',
    matchedSkillsText: '',
    missingSkillsText: '',
    details: [],
  },
];

const LONG_MESSAGE =
  'We reviewed your portfolio and would love to bring your backend and architectural experience into our multi-sprint capstone project covering API design, security, and testing workflows across semesters.';

function renderAt(route) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[route]}>
        <AppRoutes />
      </MemoryRouter>
    </AuthProvider>
  );
}

describe('Phase 6.7 Invitations and Team Management', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    authApi.getCurrentUser.mockResolvedValue(CURRENT_USER);
    skillsApi.listSkills.mockResolvedValue([]);
    projectsApi.getProject.mockResolvedValue(OWNED_PROJECT);
    matchingApi.rankCandidates.mockResolvedValue(RANKED_CANDIDATES);
    invitationsApi.getProjectInvitations.mockResolvedValue([]);
    invitationsApi.getIncomingInvitations.mockResolvedValue({
      summary: { total: 0, pending: 0, accepted: 0, declined: 0 },
      invitations: [],
    });
    invitationsApi.getSentInvitations.mockResolvedValue({
      summary: { total: 0, pending: 0, accepted: 0, declined: 0 },
      invitations: [],
    });
    teamsApi.getMyTeams.mockResolvedValue([]);
  });

  it('sends an individual invitation from candidate ranking, disables ineligible candidates, and updates invited state', async () => {
    const createdInv = {
      id: 501,
      projectId: 10,
      projectTitle: 'SkillBridge Platform',
      senderId: 1,
      senderName: 'Alice Sharma',
      recipientId: 3,
      recipientName: 'Meera Nair',
      proposedRole: 'Frontend Lead',
      message: 'Join our sprint!',
      matchScoreSnapshot: 95,
      status: 'PENDING',
      createdAt: '2026-12-12T10:00:00',
      respondedAt: null,
    };

    invitationsApi.sendInvitation.mockResolvedValueOnce(createdInv);
    invitationsApi.getProjectInvitations
      .mockResolvedValueOnce([])
      .mockResolvedValueOnce([createdInv]);

    renderAt('/projects/10');

    const matchingPanel = await screen.findByRole('region', {
      name: 'Matching and team recommendations',
    });

    await waitFor(() => {
      expect(within(matchingPanel).getByText('Meera Nair')).toBeInTheDocument();
    });

    // Existing member Kiran Rao is ineligible for invitation & batch selection
    expect(
      within(matchingPanel).getByLabelText('Select Kiran Rao for batch invite')
    ).toBeDisabled();
    expect(
      within(matchingPanel).queryByRole('button', { name: /Invite Kiran Rao/i })
    ).not.toBeInTheDocument();

    // Invite Meera Nair
    fireEvent.click(within(matchingPanel).getByRole('button', { name: 'Invite Meera Nair' }));
    fireEvent.change(within(matchingPanel).getByLabelText('Proposed role'), {
      target: { value: 'Frontend Lead' },
    });
    fireEvent.change(within(matchingPanel).getByLabelText(/Message/i), {
      target: { value: 'Join our sprint!' },
    });
    fireEvent.click(within(matchingPanel).getByRole('button', { name: 'Send Invitation' }));

    await waitFor(() => {
      expect(within(matchingPanel).getByRole('status')).toHaveTextContent(
        'Invitation sent successfully to Meera Nair.'
      );
    });

    expect(invitationsApi.sendInvitation).toHaveBeenCalledWith({
      projectId: 10,
      recipientId: 3,
      proposedRole: 'Frontend Lead',
      message: 'Join our sprint!',
    });

    // After refresh, Meera shows ✓ Invited badge and disabled checkbox
    await waitFor(() => {
      expect(within(matchingPanel).getByText('✓ Invited')).toBeInTheDocument();
    });
    expect(
      within(matchingPanel).getByLabelText('Select Meera Nair for batch invite')
    ).toBeDisabled();
  });

  it('supports batch invitation selection, confirmation review, and separated succeeded/failed results', async () => {
    const batchResult = {
      succeeded: [
        {
          id: 502,
          projectId: 10,
          projectTitle: 'SkillBridge Platform',
          senderId: 1,
          senderName: 'Alice Sharma',
          recipientId: 3,
          recipientName: 'Meera Nair',
          proposedRole: 'Full-Stack',
          message: 'Welcome aboard!',
          matchScoreSnapshot: 95,
          status: 'PENDING',
        },
      ],
      failed: [
        {
          recipientId: 4,
          recipientName: 'Rohan Das',
          reason: 'A pending invitation already exists for Rohan Das.',
        },
      ],
    };

    invitationsApi.sendBatchInvitations.mockResolvedValueOnce(batchResult);
    invitationsApi.getProjectInvitations
      .mockResolvedValueOnce([])
      .mockResolvedValueOnce(batchResult.succeeded);

    renderAt('/projects/10');

    const matchingPanel = await screen.findByRole('region', {
      name: 'Matching and team recommendations',
    });

    await waitFor(() => {
      expect(within(matchingPanel).getByLabelText('Select Meera Nair for batch invite')).toBeEnabled();
    });

    fireEvent.click(within(matchingPanel).getByLabelText('Select Meera Nair for batch invite'));
    fireEvent.click(within(matchingPanel).getByLabelText('Select Rohan Das for batch invite'));

    fireEvent.click(within(matchingPanel).getByRole('button', { name: 'Review & Send (2)' }));
    fireEvent.change(within(matchingPanel).getByLabelText(/Shared invitation message/i), {
      target: { value: 'Welcome aboard!' },
    });
    fireEvent.click(
      within(matchingPanel).getByRole('button', { name: 'Confirm & Send 2 Invitation(s)' })
    );

    const report = await within(matchingPanel).findByRole('status', {
      name: 'Batch invitation results',
    });
    expect(report).toHaveTextContent('1 sent, 1 failed');
    expect(report).toHaveTextContent('Meera Nair');
    expect(report).toHaveTextContent('A pending invitation already exists for Rohan Das.');

    expect(invitationsApi.sendBatchInvitations).toHaveBeenCalledWith({
      projectId: 10,
      recipients: [
        { recipientId: 3, proposedRole: 'Full-Stack', message: 'Welcome aboard!' },
        { recipientId: 4, proposedRole: 'API Engineer', message: 'Welcome aboard!' },
      ],
    });
  });

  it('displays project invitation overview tab and allows cancelling pending invitations', async () => {
    const projectPending = {
      id: 601,
      projectId: 10,
      projectTitle: 'SkillBridge Platform',
      senderId: 1,
      senderName: 'Alice Sharma',
      recipientId: 3,
      recipientName: 'Meera Nair',
      proposedRole: 'Frontend Lead',
      message: 'Join our team',
      matchScoreSnapshot: 95,
      status: 'PENDING',
    };

    invitationsApi.getProjectInvitations
      .mockResolvedValueOnce([projectPending])
      .mockResolvedValueOnce([{ ...projectPending, status: 'CANCELLED' }]);
    invitationsApi.cancelInvitation.mockResolvedValueOnce({ message: 'Invitation cancelled.' });

    renderAt('/projects/10');

    const matchingPanel = await screen.findByRole('region', {
      name: 'Matching and team recommendations',
    });

    fireEvent.click(within(matchingPanel).getByRole('tab', { name: 'Project Invitations' }));

    await waitFor(() => {
      expect(within(matchingPanel).getByText('Meera Nair')).toBeInTheDocument();
    });
    expect(within(matchingPanel).getByText('Role: Frontend Lead')).toBeInTheDocument();

    fireEvent.click(within(matchingPanel).getByRole('button', { name: 'Cancel Invitation' }));
    fireEvent.click(within(matchingPanel).getByRole('button', { name: 'Confirm Cancel' }));

    await waitFor(() => {
      expect(within(matchingPanel).getByRole('status')).toHaveTextContent(
        'Cancelled invitation to Meera Nair.'
      );
    });
    expect(invitationsApi.cancelInvitation).toHaveBeenCalledWith(601);
  });

  it('renders incoming invitations, expands long messages, accepts and rejects with confirmation', async () => {
    const pendingIncoming = {
      id: 701,
      projectId: 20,
      projectTitle: 'Campus Analytics',
      senderId: 2,
      senderName: 'Bob Verma',
      recipientId: 1,
      recipientName: 'Alice Sharma',
      proposedRole: 'Backend Architect',
      message: LONG_MESSAGE,
      matchScoreSnapshot: 91,
      status: 'PENDING',
      createdAt: '2026-12-10T09:00:00',
      respondedAt: null,
    };

    const acceptedIncoming = {
      ...pendingIncoming,
      status: 'ACCEPTED',
      respondedAt: '2026-12-12T12:00:00',
    };

    const secondPending = {
      ...pendingIncoming,
      id: 702,
      projectId: 21,
      projectTitle: 'Robotics Lab',
      message: 'Short invite',
    };

    invitationsApi.getIncomingInvitations
      .mockResolvedValueOnce({
        summary: { total: 2, pending: 2, accepted: 0, declined: 0 },
        invitations: [pendingIncoming, secondPending],
      })
      .mockResolvedValueOnce({
        summary: { total: 2, pending: 1, accepted: 1, declined: 0 },
        invitations: [secondPending, acceptedIncoming],
      })
      .mockResolvedValueOnce({
        summary: { total: 2, pending: 0, accepted: 1, declined: 1 },
        invitations: [acceptedIncoming, { ...secondPending, status: 'REJECTED' }],
      });

    invitationsApi.acceptInvitation.mockResolvedValueOnce({
      message: 'Invitation accepted. You have joined the project team.',
    });
    invitationsApi.rejectInvitation.mockResolvedValueOnce({
      message: 'Invitation declined.',
    });

    renderAt('/invitations');

    await waitFor(() => {
      expect(screen.getByText('Campus Analytics')).toBeInTheDocument();
    });

    // Long message truncation & Show more toggle
    expect(screen.getByRole('button', { name: 'Show more' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Show more' }));
    expect(screen.getByRole('button', { name: 'Show less' })).toBeInTheDocument();

    // Accept pending invitation
    fireEvent.click(screen.getByRole('button', { name: 'Accept invitation to Campus Analytics' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm Accept' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent(
        'Invitation accepted. You have joined the project team.'
      );
    });
    expect(invitationsApi.acceptInvitation).toHaveBeenCalledWith(701);

    // Reject second pending invitation
    fireEvent.click(screen.getByRole('button', { name: 'Decline invitation to Robotics Lab' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm Decline' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('Invitation declined.');
    });
    expect(invitationsApi.rejectInvitation).toHaveBeenCalledWith(702);
  });

  it('switches to Sent Invitations, filters, cancels pending invitations, and navigates to project details', async () => {
    const sentPending = {
      id: 801,
      projectId: 10,
      projectTitle: 'SkillBridge Platform',
      senderId: 1,
      senderName: 'Alice Sharma',
      recipientId: 3,
      recipientName: 'Meera Nair',
      proposedRole: 'Full-Stack',
      message: 'Please join!',
      matchScoreSnapshot: 95,
      status: 'PENDING',
      createdAt: '2026-12-10T09:00:00',
    };

    invitationsApi.getSentInvitations
      .mockResolvedValueOnce({
        summary: { total: 1, pending: 1, accepted: 0, declined: 0 },
        invitations: [sentPending],
      })
      .mockResolvedValueOnce({
        summary: { total: 1, pending: 0, accepted: 0, declined: 0 },
        invitations: [{ ...sentPending, status: 'CANCELLED' }],
      });
    invitationsApi.cancelInvitation.mockResolvedValueOnce({ message: 'Invitation cancelled.' });

    renderAt('/invitations');

    await waitFor(() => {
      expect(screen.getByRole('tab', { name: /Sent Invitations/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('tab', { name: /Sent Invitations/i }));

    await waitFor(() => {
      expect(screen.getByText('To Meera Nair')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Cancel invitation to Meera Nair' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirm Cancel' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('Invitation cancelled.');
    });
    expect(invitationsApi.cancelInvitation).toHaveBeenCalledWith(801);

    // Non-pending invitation has no Cancel button
    expect(
      screen.queryByRole('button', { name: 'Cancel invitation to Meera Nair' })
    ).not.toBeInTheDocument();

    // Navigate from invitation card to Project Detail
    fireEvent.click(screen.getByRole('link', { name: 'View project' }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'SkillBridge Platform' })).toBeInTheDocument();
    });
  });

  it('renders TeamsPage rosters, handles empty state, error retry, and roster refresh without member removal', async () => {
    const sampleTeam = {
      projectId: 10,
      projectTitle: 'SkillBridge Platform',
      ownerId: 1,
      status: 'OPEN',
      maxTeamSize: 4,
      currentMemberCount: 2,
      openSlots: 2,
      members: [
        {
          studentId: 1,
          fullName: 'Alice Sharma',
          department: 'Computer Science',
          projectRole: 'Project Lead',
          joinedAt: '2026-12-01T10:00:00',
        },
        {
          studentId: 3,
          fullName: 'Meera Nair',
          department: 'Computer Science',
          projectRole: 'Full-Stack',
          joinedAt: '2026-12-12T10:00:00',
        },
      ],
    };

    teamsApi.getMyTeams
      .mockRejectedValueOnce(new Error('Teams endpoint error'))
      .mockResolvedValueOnce([sampleTeam])
      .mockResolvedValueOnce([]);
    teamsApi.getProjectMembers.mockResolvedValueOnce({
      ...sampleTeam,
      openSlots: 1,
      currentMemberCount: 3,
    });

    const { unmount } = renderAt('/teams');

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Teams endpoint error');
    });

    fireEvent.click(screen.getByRole('button', { name: 'Try Again' }));

    await waitFor(() => {
      expect(screen.getByText('SkillBridge Platform')).toBeInTheDocument();
    });
    expect(screen.getByText('You')).toBeInTheDocument();
    expect(screen.getByText('Meera Nair')).toBeInTheDocument();
    expect(screen.getByText(/Capacity: 2 \/ 4 members/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Remove/i })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Refresh Roster' }));
    await waitFor(() => {
      expect(teamsApi.getProjectMembers).toHaveBeenCalledWith(10);
    });
    expect(screen.getByText(/Capacity: 3 \/ 4 members/i)).toBeInTheDocument();

    unmount();

    // Empty teams state
    renderAt('/teams');
    await waitFor(() => {
      expect(
        screen.getByText('You are not part of any project teams yet')
      ).toBeInTheDocument();
    });
    expect(screen.getByRole('link', { name: 'Explore Projects' })).toHaveAttribute(
      'href',
      '/projects'
    );
    expect(screen.getByRole('link', { name: 'Check Invitations' })).toHaveAttribute(
      'href',
      '/invitations'
    );
  });

  it('isolates tab feedback and pending confirmations when switching between Incoming and Sent invitations', async () => {
    const pendingIncoming = {
      id: 711,
      projectId: 20,
      projectTitle: 'Campus Analytics',
      senderId: 2,
      senderName: 'Bob Verma',
      recipientId: 1,
      recipientName: 'Alice Sharma',
      proposedRole: 'Backend Lead',
      message: 'Join us!',
      matchScoreSnapshot: 90,
      status: 'PENDING',
    };

    invitationsApi.getIncomingInvitations.mockResolvedValue({
      summary: { total: 1, pending: 1, accepted: 0, declined: 0 },
      invitations: [pendingIncoming],
    });

    renderAt('/invitations');

    await waitFor(() => {
      expect(screen.getByText('Campus Analytics')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Accept invitation to Campus Analytics' }));
    expect(screen.getByRole('button', { name: 'Confirm Accept' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Sent Invitations/i }));
    await waitFor(() => {
      expect(screen.getByText('No sent invitations yet')).toBeInTheDocument();
    });
    expect(screen.queryByRole('button', { name: 'Confirm Accept' })).not.toBeInTheDocument();
  });
});
