import { apiClient } from './apiClient';

export function getMyProfile() {
  return apiClient.get('/api/students/me');
}

export function updateMyProfile({
  fullName,
  department,
  academicYear,
  availabilityHours,
  preferredRole,
  bio,
}) {
  return apiClient.put('/api/students/me', {
    fullName: fullName.trim(),
    department: department.trim(),
    academicYear: Number(academicYear),
    availabilityHours: Number(availabilityHours),
    preferredRole: preferredRole?.trim() || '',
    bio: bio?.trim() || '',
  });
}

export function getMySkills() {
  return apiClient.get('/api/students/me/skills');
}

export function upsertMySkill({ skillName, category, proficiencyLevel, yearsExperience }) {
  return apiClient.post('/api/students/me/skills', {
    skillName: skillName.trim(),
    category: category?.trim() || '',
    proficiencyLevel: Number(proficiencyLevel),
    yearsExperience: Number(yearsExperience),
  });
}

export function removeMySkill(skillId) {
  return apiClient.delete(`/api/students/me/skills/${skillId}`);
}
