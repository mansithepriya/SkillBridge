package com.skillbridge.dao;

import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;

import java.util.List;
import java.util.Optional;

public interface StudentDao {
    Student create(Student student);
    void updateProfile(Student student);
    Optional<Student> findById(long id);
    Optional<Student> findByEmail(String email);
    List<Student> findAllWithSkills();
    List<StudentSkill> findSkillsForStudent(long studentId);
    void upsertStudentSkill(long studentId, long skillId, int proficiencyLevel, double yearsExperience);
    void removeStudentSkill(long studentId, long skillId);
}
