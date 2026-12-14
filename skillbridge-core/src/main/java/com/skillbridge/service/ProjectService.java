package com.skillbridge.service;

import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;

import java.util.List;
import java.util.Optional;

/**
 * Business service for project creation, discovery, and skill requirement management.
 */
public class ProjectService {

    private final ProjectDao projectDao;
    private final SkillDao skillDao;

    public ProjectService(ProjectDao projectDao, SkillDao skillDao) {
        this.projectDao = projectDao;
        this.skillDao = skillDao;
    }

    public List<Project> listAllProjects() {
        return projectDao.findAllWithDetails();
    }

    public Optional<Project> getProject(long projectId) {
        return projectDao.findById(projectId);
    }

    public Project createProject(long ownerId, String title, String description, String category,
                                 int maxTeamSize, int deadlineWeeks) {
        if (title == null || title.isBlank()) {
            throw new ValidationException("Project title is required.");
        }
        if (description == null || description.isBlank()) {
            throw new ValidationException("Project description is required.");
        }
        Project project = new Project();
        project.setOwnerId(ownerId);
        project.setTitle(title.trim());
        project.setDescription(description.trim());
        project.setCategory(category == null || category.isBlank() ? "Software Engineering" : category.trim());
        project.setStatus(Project.ProjectStatus.OPEN);
        project.setMaxTeamSize(Math.max(2, Math.min(12, maxTeamSize)));
        project.setDeadlineWeeks(Math.max(1, Math.min(52, deadlineWeeks)));
        return projectDao.create(project);
    }

    public void updateProject(Project project, long actingStudentId, String title, String description,
                              String category, Project.ProjectStatus status, int maxTeamSize, int deadlineWeeks) {
        if (project == null) {
            throw new ResourceNotFoundException("Project not found.");
        }
        if (project.getOwnerId() != actingStudentId) {
            throw new AuthorizationException("Only the project owner can update project details.");
        }
        if (title == null || title.isBlank()) {
            throw new ValidationException("Project title cannot be blank.");
        }
        int normalizedTeamSize = Math.max(2, Math.min(12, maxTeamSize));
        if (normalizedTeamSize < project.getMembers().size()) {
            throw new ValidationException(
                    "Max team size cannot be less than current team members (" + project.getMembers().size() + ").");
        }
        project.setTitle(title.trim());
        project.setDescription(description == null ? "" : description.trim());
        project.setCategory(category == null || category.isBlank() ? "Software Engineering" : category.trim());
        project.setStatus(status != null ? status : Project.ProjectStatus.OPEN);
        project.setMaxTeamSize(normalizedTeamSize);
        project.setDeadlineWeeks(Math.max(1, Math.min(52, deadlineWeeks)));
        projectDao.update(project);
    }

    public Project addOrUpdateRequirement(Project project, long actingStudentId, String skillName,
                                          String category, int minProficiency, double weight, boolean mandatory) {
        if (project == null) {
            throw new ResourceNotFoundException("Project not found.");
        }
        if (project.getOwnerId() != actingStudentId) {
            throw new AuthorizationException("Only the project owner can modify skill requirements.");
        }
        if (skillName == null || skillName.isBlank()) {
            throw new ValidationException("Skill name is required.");
        }
        if (minProficiency < 1 || minProficiency > 5) {
            throw new ValidationException("Minimum proficiency must be between 1 and 5.");
        }
        if (weight <= 0 || weight > 10.0) {
            throw new ValidationException("Weight must be between 0.5 and 10.0.");
        }
        Skill skill = skillDao.createOrGet(skillName, category, "");
        ProjectSkillRequirement req = new ProjectSkillRequirement(
                project.getId(), skill, minProficiency, weight, mandatory);
        projectDao.upsertRequirement(req);
        return projectDao.findById(project.getId()).orElse(project);
    }

    public Project removeRequirement(Project project, long actingStudentId, long skillId) {
        if (project == null) {
            throw new ResourceNotFoundException("Project not found.");
        }
        if (project.getOwnerId() != actingStudentId) {
            throw new AuthorizationException("Only the project owner can remove skill requirements.");
        }
        projectDao.removeRequirement(project.getId(), skillId);
        return projectDao.findById(project.getId()).orElse(project);
    }

    public void deleteProject(long projectId, long actingStudentId) {
        Project project = projectDao.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found (id=" + projectId + ")."));
        if (project.getOwnerId() != actingStudentId) {
            throw new AuthorizationException("Only the project owner can delete this project.");
        }
        projectDao.deleteById(projectId);
    }
}
