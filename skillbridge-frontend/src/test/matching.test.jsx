import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import { ApiError } from '../api/apiClient';
import * as authApi from '../api/authApi';
import * as invitationsApi from '../api/invitationsApi';
import * as matchingApi from '../api/matchingApi';
import * as projectsApi from '../api/projectsApi';
import * as skillsApi from '../api/skillsApi';
import { AuthProvider } from '../context/AuthContext';

vi.mock('../api/authApi', () => ({
  register: vi.fn(),
  login: vi.fn(),
  getCurrentUser: vi.fn(),
  logout: vi.fn(),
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

vi.mock('../api/skillsApi', () => ({
  listSkills: vi.fn(),
}));

vi.mock('../api/matchingApi', () => ({
  rankCandidates: vi.fn(),
  getTeamRecommendations: vi.fn(),
  getTeamSkillGaps: vi.fn(),
}));

vi.mock('../api/invitationsApi', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    ...actual,
    getProjectInvitations: vi.fn(),
    sendInvitation: vi.fn(),
    sendBatchInvitations: vi.fn(),
    cancelInvitation: vi.fn(),
  };
});

const OWNER_USER = {
  id: 1,
  fullName: 'Alice Sharma',
  email: 'alice@skillbridge.edu',
  department: 'Computer Science',
  academicYear: 3,
  availabilityHours: 14,
  preferredRole: 'Backend Lead',
  bio: '',
};

const OWNED_PROJECT = {
  id: 10,
  ownerId: 1,
  ownerName: 'Alice Sharma',
  title: 'SkillBridge Platform',
  description: 'Academic team formation platform.',
  category: 'Web',
  status: 'OPEN',
  maxTeamSize: 4,
  deadlineWeeks: 8,
  openSlots: 2,
  ownedByCurrentUser: true,
  createdAt: '2026-12-01T10:00:00',
  requirements: [
    {
      skillId: 1,
      skillName: 'Java',
      category: 'Backend',
      description: 'Java 21',
      minProficiency: 4,
      weight: 4,
      mandatory: true,
    },
    {
      skillId: 2,
      skillName: 'React',
      category: 'Frontend',
      description: 'React 18',
      minProficiency: 4,
      weight: 4,
      mandatory: true,
    },
    {
      skillId: 3,
      skillName: 'MySQL',
      category: 'Database',
      description: 'SQL',
      minProficiency: 4,
      weight: 2,
      mandatory: false,
    },
  ],
  members: [
    {
      studentId: 1,
      fullName: 'Alice Sharma',
      department: 'Computer Science',
      projectRole: 'Project Lead',
      joinedAt: '2026-12-01T10:00:00',
    },
    {
      studentId: 4,
      fullName: 'Kiran Rao',
      department: 'Data Science',
      projectRole: 'Contributor',
      joinedAt: '2026-12-01T12:00:00',
    },
  ],
};

const NON_OWNER_PROJECT = {
  ...OWNED_PROJECT,
  id: 20,
  ownerId: 2,
  ownerName: 'Bob Verma',
  ownedByCurrentUser: false,
};

const CANDIDATE_RANKINGS = [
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
    weightedScorePercent: 100,
    mandatoryMet: 2,
    mandatoryTotal: 2,
    allMandatoryMet: true,
    explanationSummary: '100.0% weighted fit | Mandatory: 2/2 met | Skills: 3 met, 0 partial, 0 missing',
    matchedSkillsText: 'Java (4/4), React (4/4), MySQL (4/4)',
    missingSkillsText: '',
    details: [
      {
        skillId: 1,
        skillName: 'Java',
        category: 'Backend',
        studentLevel: 4,
        requiredLevel: 4,
        weight: 4,
        mandatory: true,
        satisfactionRatio: 1,
        weightedContribution: 4,
        statusLabel: 'Met',
      },
      {
        skillId: 3,
        skillName: 'MySQL',
        category: 'Database',
        studentLevel: 4,
        requiredLevel: 4,
        weight: 2,
        mandatory: false,
        satisfactionRatio: 1,
        weightedContribution: 2,
        statusLabel: 'Met',
      },
    ],
  },
  {
    candidate: {
      studentId: 4,
      fullName: 'Kiran Rao',
      department: 'Data Science',
      academicYear: 2,
      availabilityHours: 10,
      preferredRole: 'Contributor',
      alreadyMember: true,
    },
    weightedScorePercent: 20,
    mandatoryMet: 0,
    mandatoryTotal: 2,
    allMandatoryMet: false,
    explanationSummary: '20.0% weighted fit | Mandatory: 0/2 met',
    matchedSkillsText: '',
    missingSkillsText: 'React (0/4), MySQL (0/4)',
    details: [
      {
        skillId: 1,
        skillName: 'Java',
        category: 'Backend',
        studentLevel: 2,
        requiredLevel: 4,
        weight: 4,
        mandatory: true,
        satisfactionRatio: 0.5,
        weightedContribution: 2,
        statusLabel: 'Partial',
      },
    ],
  },
];

const TEAM_RECOMMENDATION = {
  projectId: 10,
  projectTitle: 'SkillBridge Platform',
  openSlots: 2,
  initialTeamCoveragePercent: 40,
  finalTeamCoveragePercent: 100,
  recommendedTeam: [
    {
      stepNumber: 1,
      selectedCandidate: {
        studentId: 3,
        fullName: 'Meera Nair',
        department: 'Computer Science',
        academicYear: 3,
        availabilityHours: 12,
        preferredRole: 'Full-Stack',
        alreadyMember: false,
      },
      individualMatchPercent: 100,
      marginalCoverageGainPercent: 60,
      cumulativeCoveragePercent: 100,
      newlyCoveredSkills: ['React', 'MySQL'],
      rationale: 'Adds +60.0% team skill coverage (individual fit 100.0%) by strengthening: React, MySQL',
    },
  ],
  remainingUncoveredSkills: [],
};

const SKILL_GAP_REPORT = {
  projectId: 10,
  projectTitle: 'SkillBridge Platform',
  scopeTitle: 'Team Coverage Gap: SkillBridge Platform',
  currentCoveragePercent: 40,
  totalRequirements: 3,
  fullyMetCount: 1,
  summary: '40.0% ready (1/3 requirements met). Top priority: React (+40.0% score impact).',
  uncoveredRequirements: [
    {
      skillId: 2,
      skillName: 'React',
      category: 'Frontend',
      currentLevel: 0,
      targetLevel: 4,
      levelGap: 4,
      weight: 4,
      mandatory: true,
      potentialScoreGainPercent: 40,
      priorityLabel: 'CRITICAL',
      recommendation: 'Recruit a teammate with React (Lv 4+)',
    },
    {
      skillId: 3,
      skillName: 'MySQL',
      category: 'Database',
      currentLevel: 0,
      targetLevel: 4,
      levelGap: 4,
      weight: 2,
      mandatory: false,
      potentialScoreGainPercent: 20,
      priorityLabel: 'HIGH',
      recommendation: 'Recruit a teammate with MySQL (Lv 4+)',
    },
  ],
};

function renderProjectDetail(route = '/projects/10') {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[route]}>
        <AppRoutes />
      </MemoryRouter>
    </AuthProvider>
  );
}

describe('Phase 6.6 Matching, Recommendations and Skill-Gap Analysis', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    authApi.getCurrentUser.mockResolvedValue(OWNER_USER);
    skillsApi.listSkills.mockResolvedValue([]);
    projectsApi.getProject.mockResolvedValue(OWNED_PROJECT);
    invitationsApi.getProjectInvitations.mockResolvedValue([]);
  });

  it('hides matching controls and skips matching API calls for non-owners', async () => {
    projectsApi.getProject.mockResolvedValueOnce(NON_OWNER_PROJECT);

    renderProjectDetail('/projects/20');

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'SkillBridge Platform' })).toBeInTheDocument();
    });

    expect(
      screen.queryByRole('region', { name: 'Matching and team recommendations' })
    ).not.toBeInTheDocument();
    expect(matchingApi.rankCandidates).not.toHaveBeenCalled();
    expect(matchingApi.getTeamRecommendations).not.toHaveBeenCalled();
    expect(matchingApi.getTeamSkillGaps).not.toHaveBeenCalled();
  });

  it('renders candidate rankings, skill-by-skill breakdown, mandatory/optional indicators, and includeMembers toggle', async () => {
    matchingApi.rankCandidates.mockResolvedValue(CANDIDATE_RANKINGS);

    renderProjectDetail('/projects/10');

    const matchingPanel = await screen.findByRole('region', {
      name: 'Matching and team recommendations',
    });

    await waitFor(() => {
      expect(within(matchingPanel).getByText('Meera Nair')).toBeInTheDocument();
    });

    expect(within(matchingPanel).getByText('#1')).toBeInTheDocument();
    expect(within(matchingPanel).getByText('Eligible Candidate')).toBeInTheDocument();
    expect(within(matchingPanel).getByText('100% fit')).toBeInTheDocument();
    expect(within(matchingPanel).getByText('2/2 mandatory met')).toBeInTheDocument();
    expect(within(matchingPanel).getByText(/100\.0% weighted fit/i)).toBeInTheDocument();
    expect(within(matchingPanel).getByText('Existing Member')).toBeInTheDocument();

    // Skill-by-skill breakdown with mandatory vs optional
    const breakdown = within(matchingPanel).getByLabelText('Skill breakdown for Meera Nair');
    expect(
      within(breakdown).getAllByText('Student Lv 4 / Req Lv 4', { exact: false })
    ).toHaveLength(2);
    expect(within(breakdown).getAllByText('Mandatory').length).toBeGreaterThan(0);
    expect(within(breakdown).getAllByText('Optional').length).toBeGreaterThan(0);

    // Toggle includeMembers triggers fresh backend call
    fireEvent.click(within(matchingPanel).getByLabelText('Include current members'));
    await waitFor(() => {
      expect(matchingApi.rankCandidates).toHaveBeenLastCalledWith(10, {
        includeMembers: false,
      });
    });
  });

  it('handles candidate empty state, API error, and Retry', async () => {
    matchingApi.rankCandidates
      .mockRejectedValueOnce(new ApiError({ status: 403, error: 'Forbidden', message: 'Access denied.' }))
      .mockResolvedValueOnce([]);

    renderProjectDetail('/projects/10');

    const matchingPanel = await screen.findByRole('region', {
      name: 'Matching and team recommendations',
    });

    await waitFor(() => {
      expect(within(matchingPanel).getByRole('alert')).toHaveTextContent('Access denied.');
    });

    fireEvent.click(within(matchingPanel).getByRole('button', { name: 'Try Again' }));

    await waitFor(() => {
      expect(within(matchingPanel).getByText('No candidates available')).toBeInTheDocument();
    });
  });

  it('renders greedy team recommendations, baseline members, and empty/error states without inviting', async () => {
    matchingApi.rankCandidates.mockResolvedValue([]);
    matchingApi.getTeamRecommendations
      .mockRejectedValueOnce(new Error('Recommender failed'))
      .mockResolvedValueOnce(TEAM_RECOMMENDATION)
      .mockResolvedValueOnce({
        projectId: 10,
        projectTitle: 'SkillBridge Platform',
        openSlots: 0,
        initialTeamCoveragePercent: 40,
        finalTeamCoveragePercent: 40,
        recommendedTeam: [],
        remainingUncoveredSkills: ['React (best Lv 0 / need Lv 4)'],
      });

    renderProjectDetail('/projects/10');

    const matchingPanel = await screen.findByRole('region', {
      name: 'Matching and team recommendations',
    });

    fireEvent.click(within(matchingPanel).getByRole('tab', { name: 'Team Recommendations' }));

    await waitFor(() => {
      expect(within(matchingPanel).getByRole('alert')).toHaveTextContent('Recommender failed');
    });

    fireEvent.click(within(matchingPanel).getByRole('button', { name: 'Try Again' }));

    await waitFor(() => {
      expect(within(matchingPanel).getByText('Meera Nair')).toBeInTheDocument();
    });
    expect(within(matchingPanel).getByText('Recommended Addition')).toBeInTheDocument();
    expect(within(matchingPanel).getByText('Individual fit: 100%')).toBeInTheDocument();
    expect(within(matchingPanel).getByText(/Adds \+60\.0% team skill coverage/i)).toBeInTheDocument();
    expect(
      within(matchingPanel).getByText(/Alice Sharma.*Existing Member/i)
    ).toBeInTheDocument();
    expect(within(matchingPanel).queryByRole('button', { name: /Invite/i })).not.toBeInTheDocument();

    // Regenerate returns empty team recommendations cleanly
    fireEvent.click(within(matchingPanel).getByRole('button', { name: 'Regenerate' }));
    await waitFor(() => {
      expect(within(matchingPanel).getByText('No additional candidates recommended')).toBeInTheDocument();
    });
    expect(within(matchingPanel).getByText('React (best Lv 0 / need Lv 4)')).toBeInTheDocument();
  });

  it('renders team skill-gap analysis with uncovered gaps, mandatory/optional status, and satisfied requirements', async () => {
    matchingApi.rankCandidates.mockResolvedValue([]);
    matchingApi.getTeamSkillGaps.mockResolvedValueOnce(SKILL_GAP_REPORT);

    renderProjectDetail('/projects/10');

    const matchingPanel = await screen.findByRole('region', {
      name: 'Matching and team recommendations',
    });

    fireEvent.click(within(matchingPanel).getByRole('tab', { name: 'Skill-Gap Analysis' }));

    await waitFor(() => {
      expect(within(matchingPanel).getByText('40%')).toBeInTheDocument();
    });

    expect(within(matchingPanel).getByText('1 / 3')).toBeInTheDocument();
    expect(within(matchingPanel).getByText('CRITICAL')).toBeInTheDocument();
    expect(within(matchingPanel).getByText('HIGH')).toBeInTheDocument();
    expect(within(matchingPanel).getAllByText('Gap: 4 level(s)')).toHaveLength(2);
    expect(
      within(matchingPanel).getByText('Recruit a teammate with React (Lv 4+)')
    ).toBeInTheDocument();

    const satisfiedSection = within(matchingPanel).getByLabelText('Satisfied requirements');
    expect(within(satisfiedSection).getByText(/Java \(Req Lv 4 · Mandatory · Satisfied\)/i)).toBeInTheDocument();
  });
});
