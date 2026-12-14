package com.skillbridge.model;

/**
 * Aggregated counts for an incoming or sent invitation collection.
 */
public record InvitationSummary(
        int total,
        int pending,
        int accepted,
        int declined
) {
}
