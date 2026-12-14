package com.skillbridge.web.dto;

import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;

import java.util.List;
import java.util.Objects;

/**
 * Safe candidate ranking DTO encapsulating weighted fit score and per-skill explanations.
 */
public record CandidateMatchResponse(
        CandidateSummaryDto candidate,
        double weightedScorePercent,
        int mandatoryMet,
        int mandatoryTotal,
        boolean allMandatoryMet,
        String explanationSummary,
        String matchedSkillsText,
        String missingSkillsText,
        List<SkillMatchDetailResponse> details
) {

    public static CandidateMatchResponse from(MatchResult result, Project project) {
        Objects.requireNonNull(result, "matchResult must not be null");
        List<SkillMatchDetailResponse> breakdown = result.getDetails().stream()
                .map(SkillMatchDetailResponse::from)
                .toList();
        return new CandidateMatchResponse(
                CandidateSummaryDto.from(result.getStudent(), project),
                result.getWeightedScorePercent(),
                result.getMandatoryMet(),
                result.getMandatoryTotal(),
                result.allMandatoryMet(),
                result.getExplanationSummary(),
                result.getMatchedSkillsText(),
                result.getMissingSkillsText(),
                breakdown
        );
    }
}
