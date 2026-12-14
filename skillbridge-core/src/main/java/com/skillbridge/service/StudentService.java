package com.skillbridge.service;

import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;

import java.util.List;

/**
 * Business service for managing student profiles and skill portfolios.
 */
public class StudentService {

    private final StudentDao studentDao;
    private final SkillDao skillDao;

    public StudentService(StudentDao studentDao, SkillDao skillDao) {
        this.studentDao = studentDao;
        this.skillDao = skillDao;
    }

    public List<Skill> listAllSkills() {
        return skillDao.findAll();
    }

    public List<Student> listAllStudents() {
        return studentDao.findAllWithSkills();
    }

    public Student reloadStudent(long studentId) {
        return studentDao.findById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student record not found (id=" + studentId + ")"));
    }

    public Student updateProfile(Student student, String fullName, String department,
                                 int academicYear, int availabilityHours,
                                 String preferredRole, String bio) {
        if (fullName == null || fullName.isBlank()) {
            throw new ValidationException("Full name cannot be empty.");
        }
        if (department == null || department.isBlank()) {
            throw new ValidationException("Department cannot be empty.");
        }
        student.setFullName(fullName.trim());
        student.setDepartment(department.trim());
        student.setAcademicYear(Math.max(1, Math.min(6, academicYear)));
        student.setAvailabilityHours(Math.max(1, Math.min(60, availabilityHours)));
        student.setPreferredRole(preferredRole == null || preferredRole.isBlank()
                ? "Contributor" : preferredRole.trim());
        student.setBio(bio == null ? "" : bio.trim());
        studentDao.updateProfile(student);
        return reloadStudent(student.getId());
    }

    public Student addOrUpdateSkill(long studentId, String skillName, String category,
                                    int proficiencyLevel, double yearsExperience) {
        if (skillName == null || skillName.isBlank()) {
            throw new ValidationException("Skill name is required.");
        }
        if (proficiencyLevel < 1 || proficiencyLevel > 5) {
            throw new ValidationException("Proficiency level must be between 1 and 5.");
        }
        Skill skill = skillDao.createOrGet(skillName, category, "");
        studentDao.upsertStudentSkill(studentId, skill.getId(), proficiencyLevel, Math.max(0.0, yearsExperience));
        return reloadStudent(studentId);
    }

    public Student removeSkill(long studentId, long skillId) {
        studentDao.removeStudentSkill(studentId, skillId);
        return reloadStudent(studentId);
    }
}
