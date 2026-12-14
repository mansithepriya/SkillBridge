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

const CURRENT_USER = {
  id: 1,
  fullName: 'Alice Sharma',
  email: 'alice@skillbridge.edu',
  department: 'Computer Science',
  academicYear: 3,
  availabilityHours: 15,
  preferredRole: 'Backend Engineer',
  bio: 'Java & SQL',
};

const SAMPLE_CATALOG = [
  { id: 1, name: 'Java', category: 'Backend', description: 'Core Java' },
  { id: 2, name: 'React', category: 'Frontend', description: 'React UI' },
  { id: 3, name: 'MySQL', category: 'Database', description: 'Relational DB' },
];

const OWNED_PROJECT = {
  id: 10,
  ownerId: 1,
  ownerName: 'Alice Sharma',
  title: 'SkillBridge Web Portal',
  description: 'Build a collaborative academic platform.',
  category: 'Web Engineering',
  status: 'OPEN',
  maxTeamSize: 4,
  deadlineWeeks: 10,
  openSlots: 3,
  ownedByCurrentUser: true,
  createdAt: '2026-12-01T09:00:00',
  requirements: [
    {
      skillId: 1,
      skillName: 'Java',
      category: 'Backend',
      description: 'Core Java',
      minProficiency: 4,
      weight: 5,
      mandatory: true,
    },
  ],
  members: [
    {
      studentId: 1,
      fullName: 'Alice Sharma',
      department: 'Computer Science',
      projectRole: 'Project Lead',
      joinedAt: '2026-12-01T09:00:00',
    },
  ],
};

const OTHER_PROJECT = {
  id: 20,
  ownerId: 2,
  ownerName: 'Bob Verma',
  title: 'Campus Analytics Dashboard',
  description: 'Explore campus course trends.',
  category: 'Data Science',
  status: 'IN_PROGRESS',
  maxTeamSize: 5,
  deadlineWeeks: 6,
  openSlots: 2,
  ownedByCurrentUser: false,
  createdAt: '2026-12-02T11:00:00',
  requirements: [
    {
      skillId: 2,
      skillName: 'React',
      category: 'Frontend',
      description: 'React UI',
      minProficiency: 3,
      weight: 4,
      mandatory: false,
    },
  ],
  members: [
    {
      studentId: 2,
      fullName: 'Bob Verma',
      department: 'Data Science',
      projectRole: 'Project Lead',
      joinedAt: '2026-12-02T11:00:00',
    },
  ],
};

function renderRoute(initialRoute = '/projects') {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialRoute]}>
        <AppRoutes />
      </MemoryRouter>
    </AuthProvider>
  );
}

describe('Phase 6.5 Projects and Requirements Management', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    authApi.getCurrentUser.mockResolvedValue(CURRENT_USER);
    skillsApi.listSkills.mockResolvedValue(SAMPLE_CATALOG);
    projectsApi.listProjects.mockResolvedValue([OWNED_PROJECT, OTHER_PROJECT]);
    matchingApi.rankCandidates.mockResolvedValue([]);
    invitationsApi.getProjectInvitations.mockResolvedValue([]);
    matchingApi.getTeamRecommendations.mockResolvedValue({
      projectId: 10,
      projectTitle: 'SkillBridge Web Portal',
      openSlots: 3,
      initialTeamCoveragePercent: 40,
      finalTeamCoveragePercent: 40,
      recommendedTeam: [],
      remainingUncoveredSkills: [],
    });
    matchingApi.getTeamSkillGaps.mockResolvedValue({
      projectId: 10,
      projectTitle: 'SkillBridge Web Portal',
      scopeTitle: 'Team Coverage Gap: SkillBridge Web Portal',
      currentCoveragePercent: 100,
      totalRequirements: 1,
      fullyMetCount: 1,
      uncoveredRequirements: [],
      summary: '100% ready',
    });
  });

  it('shows loading skeleton then renders projects directory with search and filters', async () => {
    let resolveList;
    projectsApi.listProjects.mockReturnValueOnce(
      new Promise((resolve) => {
        resolveList = resolve;
      })
    );

    renderRoute('/projects');

    await waitFor(() => {
      expect(screen.getByRole('status', { name: /Loading projects directory/i })).toBeInTheDocument();
    });

    resolveList([OWNED_PROJECT, OTHER_PROJECT]);

    await waitFor(() => {
      expect(screen.getByText('SkillBridge Web Portal')).toBeInTheDocument();
    });
    expect(screen.getByText('Campus Analytics Dashboard')).toBeInTheDocument();

    // Filter by status & mine & search
    projectsApi.listProjects.mockResolvedValue([OWNED_PROJECT]);

    fireEvent.change(screen.getByLabelText('Filter by status'), { target: { value: 'OPEN' } });
    await waitFor(() => {
      expect(projectsApi.listProjects).toHaveBeenLastCalledWith({
        search: '',
        status: 'OPEN',
        mine: false,
      });
    });

    fireEvent.click(screen.getByLabelText('My Projects'));
    await waitFor(() => {
      expect(projectsApi.listProjects).toHaveBeenLastCalledWith({
        search: '',
        status: 'OPEN',
        mine: true,
      });
    });

    fireEvent.change(screen.getByLabelText('Search projects'), { target: { value: 'Web' } });
    fireEvent.submit(screen.getByRole('button', { name: 'Search' }).closest('form'));
    await waitFor(() => {
      expect(projectsApi.listProjects).toHaveBeenLastCalledWith({
        search: 'Web',
        status: 'OPEN',
        mine: true,
      });
    });

    fireEvent.click(screen.getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => {
      expect(projectsApi.listProjects).toHaveBeenLastCalledWith({
        search: '',
        status: '',
        mine: false,
      });
    });
  });

  it('renders empty state and supports error recovery with Retry', async () => {
    projectsApi.listProjects
      .mockRejectedValueOnce(new Error('Projects endpoint unreachable'))
      .mockResolvedValueOnce([]);

    renderRoute('/projects');

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Projects endpoint unreachable');
    });

    fireEvent.click(screen.getByRole('button', { name: 'Try Again' }));

    await waitFor(() => {
      expect(screen.getByText('No projects yet')).toBeInTheDocument();
    });
  });

  it('creates a project with client validation and API error handling', async () => {
    const createdProject = {
      ...OWNED_PROJECT,
      id: 33,
      title: 'AI Study Buddy',
      description: 'Smart peer tutor platform',
      category: 'AI / Education',
    };

    renderRoute('/projects');

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Create Project' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Create Project' }));

    // Client validation rejects empty required fields
    fireEvent.click(screen.getByRole('button', { name: 'Create Project', selector: 'button[type="submit"]' }));
    expect(screen.getByText('Project title is required.')).toBeInTheDocument();
    expect(screen.getByText('Project description is required.')).toBeInTheDocument();
    expect(projectsApi.createProject).not.toHaveBeenCalled();

    // Fill fields and test backend 400 error first
    fireEvent.change(screen.getByLabelText(/Project title/i), {
      target: { value: 'AI Study Buddy' },
    });
    fireEvent.change(screen.getByLabelText(/Category/i), {
      target: { value: 'AI / Education' },
    });
    fireEvent.change(screen.getByLabelText(/Description/i), {
      target: { value: 'Smart peer tutor platform' },
    });
    fireEvent.change(screen.getByLabelText(/Max team size/i), { target: { value: '5' } });
    fireEvent.change(screen.getByLabelText(/Deadline/i), { target: { value: '12' } });

    projectsApi.createProject.mockRejectedValueOnce(
      new ApiError({
        status: 400,
        error: 'Bad Request',
        message: 'Validation failed.',
        fieldErrors: { title: 'Title already taken.' },
      })
    );

    fireEvent.click(screen.getByRole('button', { name: 'Create Project', selector: 'button[type="submit"]' }));

    await waitFor(() => {
      expect(screen.getByText('Title already taken.')).toBeInTheDocument();
    });

    // Now succeed
    projectsApi.createProject.mockResolvedValueOnce(createdProject);
    fireEvent.change(screen.getByLabelText(/Project title/i), {
      target: { value: 'AI Study Buddy' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Create Project', selector: 'button[type="submit"]' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent(/Created project AI Study Buddy/i);
    });
    expect(projectsApi.createProject).toHaveBeenLastCalledWith({
      title: 'AI Study Buddy',
      description: 'Smart peer tutor platform',
      category: 'AI / Education',
      maxTeamSize: 5,
      deadlineWeeks: 12,
    });
  });

  it('renders project details read-only for non-owners without edit, delete, or requirement actions', async () => {
    projectsApi.getProject.mockResolvedValueOnce(OTHER_PROJECT);

    renderRoute('/projects/20');

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Campus Analytics Dashboard' })).toBeInTheDocument();
    });

    expect(screen.getByText('Explore campus course trends.')).toBeInTheDocument();
    expect(screen.getByText('React')).toBeInTheDocument();
    expect(screen.getByText('1 / 5 members (2 slots open)')).toBeInTheDocument();

    expect(screen.queryByRole('button', { name: 'Edit Project' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Delete Project' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Add Requirement' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Edit React requirement/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Remove React requirement/i })).not.toBeInTheDocument();
    expect(skillsApi.listSkills).not.toHaveBeenCalled();
  });

  it('allows project owner to edit and delete a project after confirmation', async () => {
    projectsApi.getProject.mockResolvedValueOnce(OWNED_PROJECT);
    const updated = {
      ...OWNED_PROJECT,
      title: 'SkillBridge Web Platform',
      status: 'IN_PROGRESS',
      maxTeamSize: 6,
    };
    projectsApi.updateProject.mockResolvedValueOnce(updated);
    projectsApi.deleteProject.mockResolvedValueOnce({ message: 'Project deleted successfully.' });

    renderRoute('/projects/10');

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Edit Project' })).toBeInTheDocument();
    });

    // Edit project
    fireEvent.click(screen.getByRole('button', { name: 'Edit Project' }));
    fireEvent.change(screen.getByLabelText(/Project title/i), {
      target: { value: 'SkillBridge Web Platform' },
    });
    fireEvent.change(screen.getByLabelText(/Max team size/i), { target: { value: '6' } });
    fireEvent.change(screen.getByLabelText(/Status/i), { target: { value: 'IN_PROGRESS' } });

    fireEvent.click(screen.getByRole('button', { name: 'Save Project' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'SkillBridge Web Platform' })).toBeInTheDocument();
    });
    expect(projectsApi.updateProject).toHaveBeenCalledWith(10, {
      title: 'SkillBridge Web Platform',
      description: 'Build a collaborative academic platform.',
      category: 'Web Engineering',
      status: 'IN_PROGRESS',
      maxTeamSize: 6,
      deadlineWeeks: 10,
    });

    // Delete with confirmation
    fireEvent.click(screen.getByRole('button', { name: 'Delete Project' }));
    expect(projectsApi.deleteProject).not.toHaveBeenCalled();
    expect(screen.getByRole('region', { name: 'Confirm project deletion' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Confirm Delete' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Projects' })).toBeInTheDocument();
    });
    expect(projectsApi.deleteProject).toHaveBeenCalledWith(10);
    expect(screen.getByRole('status')).toHaveTextContent(/Deleted project/i);
  });

  it('allows project owner to add, edit, and remove skill requirements while preventing duplicates', async () => {
    projectsApi.getProject.mockResolvedValueOnce(OWNED_PROJECT);

    const addedReactReq = {
      skillId: 2,
      skillName: 'React',
      category: 'Frontend',
      description: 'React UI',
      minProficiency: 4,
      weight: 6.5,
      mandatory: true,
    };
    const updatedReactReq = {
      ...addedReactReq,
      minProficiency: 5,
      weight: 8,
      mandatory: false,
    };

    projectsApi.addProjectRequirement.mockResolvedValueOnce(addedReactReq);
    projectsApi.listProjectRequirements
      .mockResolvedValueOnce([...OWNED_PROJECT.requirements, addedReactReq])
      .mockResolvedValueOnce([...OWNED_PROJECT.requirements, updatedReactReq])
      .mockResolvedValueOnce(OWNED_PROJECT.requirements);
    projectsApi.updateProjectRequirement.mockResolvedValueOnce(updatedReactReq);
    projectsApi.removeProjectRequirement.mockResolvedValueOnce({
      message: 'Project requirement removed successfully.',
    });

    renderRoute('/projects/10');

    await waitFor(() => {
      expect(screen.getByLabelText('Skill')).toBeInTheDocument();
    });

    // Owned requirement Java must be excluded from Add selector
    const skillSelect = screen.getByLabelText('Skill');
    const optionTexts = Array.from(skillSelect.options).map((o) => o.textContent);
    expect(optionTexts).not.toContain('Java (Backend)');
    expect(optionTexts).toContain('React (Frontend)');

    // Add React requirement
    fireEvent.change(skillSelect, { target: { value: '2' } });
    fireEvent.change(screen.getByLabelText('Min proficiency'), { target: { value: '4' } });
    fireEvent.change(screen.getByLabelText('Weight (0.5–10)'), { target: { value: '6.5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Add Requirement' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('React requirement added.');
    });
    expect(projectsApi.addProjectRequirement).toHaveBeenCalledWith(10, {
      skillName: 'React',
      category: 'Frontend',
      minProficiency: 4,
      weight: 6.5,
      mandatory: true,
    });

    // Edit React requirement
    fireEvent.click(screen.getByRole('button', { name: 'Edit React requirement' }));
    fireEvent.change(screen.getByLabelText('Min proficiency', { selector: '#edit-req-prof-2' }), {
      target: { value: '5' },
    });
    fireEvent.change(screen.getByLabelText('Weight (0.5–10)', { selector: '#edit-req-weight-2' }), {
      target: { value: '8' },
    });
    fireEvent.click(
      screen.getByLabelText('Mandatory', { selector: '#edit-req-mandatory-2' })
    );
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('Updated React requirement.');
    });
    expect(projectsApi.updateProjectRequirement).toHaveBeenCalledWith(10, 2, {
      minProficiency: 5,
      weight: 8,
      mandatory: false,
    });

    // Remove React requirement after confirmation
    fireEvent.click(screen.getByRole('button', { name: 'Remove React requirement' }));
    expect(projectsApi.removeProjectRequirement).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Confirm Remove' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('React requirement removed.');
    });
    expect(projectsApi.removeProjectRequirement).toHaveBeenCalledWith(10, 2);
  });

  it('prevents shrinking maxTeamSize below current member count when editing', async () => {
    projectsApi.getProject.mockResolvedValueOnce({
      ...OWNED_PROJECT,
      maxTeamSize: 4,
      members: [
        ...OWNED_PROJECT.members,
        { studentId: 2, fullName: 'Bob Verma', department: 'IT', projectRole: 'Frontend' },
        { studentId: 3, fullName: 'Meera Nair', department: 'CS', projectRole: 'Backend' },
      ],
    });

    renderRoute('/projects/10');

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Edit Project' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Edit Project' }));
    fireEvent.change(screen.getByLabelText(/Max team size/i), { target: { value: '2' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save Project' }));

    expect(
      screen.getByText('Max team size cannot be less than current team members (3).')
    ).toBeInTheDocument();
    expect(projectsApi.updateProject).not.toHaveBeenCalled();
  });
});
