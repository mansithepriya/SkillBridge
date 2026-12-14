import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import { ApiError } from '../api/apiClient';
import * as authApi from '../api/authApi';
import * as skillsApi from '../api/skillsApi';
import * as studentApi from '../api/studentApi';
import { AuthProvider } from '../context/AuthContext';

vi.mock('../api/authApi', () => ({
  register: vi.fn(),
  login: vi.fn(),
  getCurrentUser: vi.fn(),
  logout: vi.fn(),
}));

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

const BASE_PROFILE = {
  id: 1,
  fullName: 'Alice Sharma',
  email: 'alice@skillbridge.edu',
  department: 'Computer Science',
  academicYear: 3,
  availabilityHours: 14,
  preferredRole: 'Backend Engineer',
  bio: 'Building reliable Java services.',
};

const SAMPLE_CATALOG = [
  { id: 1, name: 'Java', category: 'Backend', description: 'Core Java' },
  { id: 2, name: 'React', category: 'Frontend', description: 'SPA UI' },
  { id: 3, name: 'MySQL', category: 'Database', description: 'Relational SQL' },
];

const SAMPLE_SKILLS = [
  {
    skillId: 1,
    skillName: 'Java',
    category: 'Backend',
    description: 'Core Java',
    proficiencyLevel: 4,
    proficiencyLabel: '4 - Advanced',
    yearsExperience: 2.5,
  },
];

function renderProfilePage() {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/profile']}>
        <AppRoutes />
      </MemoryRouter>
    </AuthProvider>
  );
}

describe('Phase 6.4 Profile and Skills Management', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    authApi.getCurrentUser.mockResolvedValue(BASE_PROFILE);
    studentApi.getMyProfile.mockResolvedValue(BASE_PROFILE);
    studentApi.getMySkills.mockResolvedValue(SAMPLE_SKILLS);
    skillsApi.listSkills.mockResolvedValue(SAMPLE_CATALOG);
  });

  it('loads and displays profile details and existing skills accurately', async () => {
    renderProfilePage();

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Personal & Academic Profile' })).toBeInTheDocument();
    });

    const profileSection = screen.getByRole('region', { name: 'Profile details' });
    expect(within(profileSection).getByText('Alice Sharma')).toBeInTheDocument();
    expect(within(profileSection).getByText('alice@skillbridge.edu')).toBeInTheDocument();
    expect(within(profileSection).getByText('Computer Science')).toBeInTheDocument();
    expect(within(profileSection).getByText('Year 3')).toBeInTheDocument();
    expect(within(profileSection).getByText('14 hrs / week')).toBeInTheDocument();
    expect(within(profileSection).getByText('Backend Engineer')).toBeInTheDocument();
    expect(within(profileSection).getByText('Building reliable Java services.')).toBeInTheDocument();

    const skillsSection = screen.getByRole('region', { name: 'Skills management' });
    expect(within(skillsSection).getByText('Java')).toBeInTheDocument();
    expect(within(skillsSection).getByText('Backend')).toBeInTheDocument();
    expect(within(skillsSection).getByText('4 - Advanced', { selector: 'span' })).toBeInTheDocument();
    expect(within(skillsSection).getByText('2.5 yrs experience')).toBeInTheDocument();
  });

  it('edits and saves profile without exposing student ID or editable email', async () => {
    const updatedProfile = {
      ...BASE_PROFILE,
      fullName: 'Alice S. Sharma',
      department: 'Software Engineering',
      academicYear: 4,
      availabilityHours: 20,
      preferredRole: 'Systems Architect',
      bio: 'Distributed systems & APIs',
    };
    studentApi.updateMyProfile.mockResolvedValueOnce(updatedProfile);

    renderProfilePage();

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Edit Profile' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Edit Profile' }));

    const emailInput = screen.getByLabelText(/Email address/i);
    expect(emailInput).toBeDisabled();
    expect(emailInput).toHaveAttribute('readonly');

    fireEvent.change(screen.getByLabelText(/Full name/i), {
      target: { value: 'Alice S. Sharma' },
    });
    fireEvent.change(screen.getByLabelText(/Department/i), {
      target: { value: 'Software Engineering' },
    });
    fireEvent.change(screen.getByLabelText(/Academic year/i), { target: { value: '4' } });
    fireEvent.change(screen.getByLabelText(/Hours \/ week/i), { target: { value: '20' } });
    fireEvent.change(screen.getByLabelText(/Preferred role/i), {
      target: { value: 'Systems Architect' },
    });
    fireEvent.change(screen.getByLabelText(/Bio/i), {
      target: { value: 'Distributed systems & APIs' },
    });

    fireEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('Profile updated successfully.');
    });

    expect(studentApi.updateMyProfile).toHaveBeenCalledWith({
      fullName: 'Alice S. Sharma',
      department: 'Software Engineering',
      academicYear: 4,
      availabilityHours: 20,
      preferredRole: 'Systems Architect',
      bio: 'Distributed systems & APIs',
    });

    // Header reflects updated student identity
    expect(screen.getByRole('link', { name: 'Open profile for Alice S. Sharma' })).toBeInTheDocument();
  });

  it('validates profile fields client-side and surfaces server validation errors', async () => {
    renderProfilePage();

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Edit Profile' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Edit Profile' }));

    // Client-side validation catches blank fullName
    fireEvent.change(screen.getByLabelText(/Full name/i), { target: { value: '   ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    expect(screen.getByText('Full name cannot be empty.')).toBeInTheDocument();
    expect(studentApi.updateMyProfile).not.toHaveBeenCalled();

    // Valid client values -> simulate backend 400 API failure
    fireEvent.change(screen.getByLabelText(/Full name/i), { target: { value: 'Alice Sharma' } });
    studentApi.updateMyProfile.mockRejectedValueOnce(
      new ApiError({
        status: 400,
        error: 'Bad Request',
        message: 'Validation failed.',
        fieldErrors: { availabilityHours: 'Availability hours must be between 1 and 60.' },
      })
    );

    fireEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Validation failed.');
    });
    expect(screen.getByText('Availability hours must be between 1 and 60.')).toBeInTheDocument();
  });

  it('prevents duplicate skill selection and adds a catalog skill with proficiency', async () => {
    const addedReact = {
      skillId: 2,
      skillName: 'React',
      category: 'Frontend',
      description: 'SPA UI',
      proficiencyLevel: 3,
      proficiencyLabel: '3 - Intermediate',
      yearsExperience: 1.5,
    };
    studentApi.upsertMySkill.mockResolvedValueOnce(addedReact);

    renderProfilePage();

    await waitFor(() => {
      expect(screen.getByLabelText('Skill')).toBeInTheDocument();
    });

    const skillSelect = screen.getByLabelText('Skill');
    const optionLabels = Array.from(skillSelect.options).map((o) => o.textContent);
    // Owned skill Java must be excluded from the Add dropdown to prevent duplicates
    expect(optionLabels).not.toContain('Java (Backend)');
    expect(optionLabels).toContain('React (Frontend)');

    fireEvent.change(skillSelect, { target: { value: '2' } });
    fireEvent.change(screen.getByLabelText('Proficiency'), { target: { value: '3' } });
    fireEvent.change(screen.getByLabelText('Experience (yrs)'), { target: { value: '1.5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Add Skill' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('React added to your skills.');
    });

    expect(studentApi.upsertMySkill).toHaveBeenCalledWith({
      skillName: 'React',
      category: 'Frontend',
      proficiencyLevel: 3,
      yearsExperience: 1.5,
    });
    expect(screen.getByText('React')).toBeInTheDocument();
  });

  it('updates an existing skill proficiency inline', async () => {
    const updatedJava = {
      ...SAMPLE_SKILLS[0],
      proficiencyLevel: 5,
      proficiencyLabel: '5 - Expert',
      yearsExperience: 4,
    };
    studentApi.upsertMySkill.mockResolvedValueOnce(updatedJava);

    renderProfilePage();

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Edit Java' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Edit Java' }));
    fireEvent.change(screen.getByLabelText('Proficiency level'), { target: { value: '5' } });
    fireEvent.change(screen.getByLabelText('Experience (yrs)', { selector: '#edit-years-1' }), {
      target: { value: '4' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('Updated Java proficiency.');
    });
    expect(screen.getByText('5 - Expert', { selector: 'span' })).toBeInTheDocument();
    expect(screen.getByText('4 yrs experience')).toBeInTheDocument();
  });

  it('requires explicit confirmation before removing a skill', async () => {
    studentApi.removeMySkill.mockResolvedValueOnce({ message: 'Skill removed successfully.' });

    renderProfilePage();

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Remove Java' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Remove Java' }));

    expect(studentApi.removeMySkill).not.toHaveBeenCalled();
    expect(screen.getByRole('region', { name: 'Confirm removal of Java' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Confirm Remove' }));

    await waitFor(() => {
      expect(screen.getByRole('status')).toHaveTextContent('Java removed from your skills.');
    });
    expect(studentApi.removeMySkill).toHaveBeenCalledWith(1);
    expect(screen.getByText('No skills added yet')).toBeInTheDocument();
  });

  it('renders empty skills state and supports catalog loading, error, and retry', async () => {
    studentApi.getMySkills.mockResolvedValueOnce([]);

    let rejectCatalog;
    skillsApi.listSkills.mockReturnValueOnce(
      new Promise((_, reject) => {
        rejectCatalog = reject;
      })
    );

    renderProfilePage();

    await waitFor(() => {
      expect(screen.getByText('Loading skills catalog...')).toBeInTheDocument();
    });

    expect(screen.getByText('No skills added yet')).toBeInTheDocument();

    rejectCatalog(new Error('Catalog service unavailable'));

    await waitFor(() => {
      expect(screen.getByText('Catalog service unavailable')).toBeInTheDocument();
    });

    skillsApi.listSkills.mockResolvedValueOnce(SAMPLE_CATALOG);
    fireEvent.click(screen.getByRole('button', { name: 'Retry Catalog' }));

    await waitFor(() => {
      expect(screen.getByLabelText('Skill')).toBeInTheDocument();
    });
    expect(skillsApi.listSkills).toHaveBeenCalledTimes(2);
  });
});
