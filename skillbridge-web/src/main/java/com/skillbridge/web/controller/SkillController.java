package com.skillbridge.web.controller;

import com.skillbridge.dao.SkillDao;
import com.skillbridge.model.Skill;
import com.skillbridge.service.ValidationException;
import com.skillbridge.web.dto.SkillCatalogResponse;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

/**
 * Authenticated REST endpoint for querying the SkillBridge skills catalog
 * using {@link SkillDao} without loading student records.
 */
@RestController
@RequestMapping("/api/skills")
public class SkillController {

    private static final int MAX_SEARCH_LENGTH = 100;
    private static final int MAX_CATEGORY_LENGTH = 60;

    private final SkillDao skillDao;

    public SkillController(SkillDao skillDao) {
        this.skillDao = skillDao;
    }

    @GetMapping
    public ResponseEntity<List<SkillCatalogResponse>> listSkills(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        String normalizedSearch = validateOptionalParam(search, "search", MAX_SEARCH_LENGTH).toLowerCase();
        String normalizedCategory = validateOptionalParam(category, "category", MAX_CATEGORY_LENGTH);

        Comparator<Skill> deterministicOrder = Comparator
                .comparing((Skill s) -> safe(s.getCategory()), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(s -> safe(s.getName()), String.CASE_INSENSITIVE_ORDER)
                .thenComparingLong(Skill::getId);

        List<SkillCatalogResponse> results = skillDao.findAll().stream()
                .filter(s -> normalizedCategory.isEmpty() || safe(s.getCategory()).equalsIgnoreCase(normalizedCategory))
                .filter(s -> normalizedSearch.isEmpty() || matchesSearch(s, normalizedSearch))
                .sorted(deterministicOrder)
                .map(SkillCatalogResponse::from)
                .toList();
        return ResponseEntity.ok(results);
    }

    private static boolean matchesSearch(Skill skill, String query) {
        return safe(skill.getName()).toLowerCase().contains(query)
                || safe(skill.getCategory()).toLowerCase().contains(query)
                || safe(skill.getDescription()).toLowerCase().contains(query);
    }

    private static String validateOptionalParam(String value, String paramName, int maxLength) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ValidationException(paramName + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
