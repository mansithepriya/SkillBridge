package com.skillbridge.web.controller;

import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.service.ResourceNotFoundException;
import com.skillbridge.service.SkillBridgeException;
import com.skillbridge.service.StudentService;
import com.skillbridge.service.ValidationException;
import com.skillbridge.web.dto.ApiMessageResponse;
import com.skillbridge.web.dto.StudentProfileResponse;
import com.skillbridge.web.dto.StudentSkillResponse;
import com.skillbridge.web.dto.UpdateProfileRequest;
import com.skillbridge.web.dto.UpsertStudentSkillRequest;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Authenticated REST endpoints for viewing and managing the current student's profile and skills.
 * Actor identity is always derived from {@link SkillBridgeUserPrincipal}.
 */
@RestController
@RequestMapping("/api/students/me")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @GetMapping
    public ResponseEntity<StudentProfileResponse> getMyProfile(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal) {
        long studentId = requireStudentId(principal);
        Student student = studentService.reloadStudent(studentId);
        return ResponseEntity.ok(StudentProfileResponse.from(student));
    }

    @PutMapping
    public ResponseEntity<StudentProfileResponse> updateMyProfile(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        long studentId = requireStudentId(principal);
        Student current = studentService.reloadStudent(studentId);
        Student updated = studentService.updateProfile(
                current,
                request.fullName(),
                request.department(),
                request.academicYear(),
                request.availabilityHours(),
                request.preferredRole(),
                request.bio()
        );
        return ResponseEntity.ok(StudentProfileResponse.from(updated));
    }

    @GetMapping("/skills")
    public ResponseEntity<List<StudentSkillResponse>> getMySkills(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal) {
        long studentId = requireStudentId(principal);
        Student student = studentService.reloadStudent(studentId);
        List<StudentSkillResponse> skills = student.getSkills().stream()
                .map(StudentSkillResponse::from)
                .toList();
        return ResponseEntity.ok(skills);
    }

    @PostMapping("/skills")
    public ResponseEntity<StudentSkillResponse> addOrUpdateMySkill(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @Valid @RequestBody UpsertStudentSkillRequest request) {
        long studentId = requireStudentId(principal);
        Student updated = studentService.addOrUpdateSkill(
                studentId,
                request.skillName(),
                request.category(),
                request.proficiencyLevel(),
                request.yearsExperience()
        );
        String targetName = request.skillName().trim();
        StudentSkill saved = updated.getSkills().stream()
                .filter(s -> s.getSkill() != null && s.getSkill().getName() != null
                        && s.getSkill().getName().equalsIgnoreCase(targetName))
                .findFirst()
                .orElseThrow(() -> new SkillBridgeException("Saved skill could not be reloaded."));
        return ResponseEntity.ok(StudentSkillResponse.from(saved));
    }

    @DeleteMapping("/skills/{skillId}")
    public ResponseEntity<ApiMessageResponse> removeMySkill(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @PathVariable long skillId) {
        long studentId = requireStudentId(principal);
        if (skillId <= 0) {
            throw new ValidationException("skillId must be a positive identifier.");
        }
        Student current = studentService.reloadStudent(studentId);
        if (current.findSkillById(skillId).isEmpty()) {
            throw new ResourceNotFoundException("Student skill not found (skillId=" + skillId + ").");
        }
        studentService.removeSkill(studentId, skillId);
        return ResponseEntity.ok(new ApiMessageResponse("Skill removed successfully."));
    }

    private static long requireStudentId(SkillBridgeUserPrincipal principal) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        return principal.getStudentId();
    }
}
