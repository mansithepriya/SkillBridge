package com.skillbridge.dao;

import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;

import java.util.List;
import java.util.Optional;

public interface ProjectDao {
    Project create(Project project);
    void update(Project project);
    Optional<Project> findById(long id);
    List<Project> findAllWithDetails();
    void upsertRequirement(ProjectSkillRequirement requirement);
    void removeRequirement(long projectId, long skillId);
    void addMember(long projectId, long studentId, String role);

    default void deleteById(long projectId) {
        throw new UnsupportedOperationException("deleteById is not implemented by this ProjectDao");
    }
}
