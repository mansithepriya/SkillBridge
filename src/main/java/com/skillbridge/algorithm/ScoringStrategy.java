package com.skillbridge.algorithm;

/**
 * Functional strategy interface defining how an actual skill proficiency level
 * satisfies a target required proficiency level on a normalized [0.0, 1.0] scale.
 */
@FunctionalInterface
public interface ScoringStrategy {

    double score(int actualLevel, int requiredLevel);

    /**
     * Default linear ratio capped at 1.0 when actualLevel >= requiredLevel.
     */
    static ScoringStrategy linearCapped() {
        return (actual, required) -> {
            if (actual <= 0) {
                return 0.0;
            }
            if (required <= 0) {
                return 1.0;
            }
            return Math.min(1.0, (double) actual / required);
        };
    }

    /**
     * Strict binary strategy: 1.0 only if actualLevel >= requiredLevel, else 0.0.
     */
    static ScoringStrategy strictThreshold() {
        return (actual, required) -> actual >= required && actual > 0 ? 1.0 : 0.0;
    }
}
