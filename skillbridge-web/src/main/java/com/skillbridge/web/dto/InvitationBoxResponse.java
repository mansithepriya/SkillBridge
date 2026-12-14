package com.skillbridge.web.dto;

import com.skillbridge.model.InvitationBoxView;
import com.skillbridge.model.InvitationSummary;

import java.util.List;
import java.util.Objects;

/**
 * Aggregated incoming or sent invitation box response with summary counts.
 */
public record InvitationBoxResponse(
        InvitationSummaryDto summary,
        List<InvitationResponse> invitations
) {

    public record InvitationSummaryDto(
            int total,
            int pending,
            int accepted,
            int declined
    ) {
        public static InvitationSummaryDto from(InvitationSummary summary) {
            Objects.requireNonNull(summary, "summary must not be null");
            return new InvitationSummaryDto(
                    summary.total(),
                    summary.pending(),
                    summary.accepted(),
                    summary.declined()
            );
        }
    }

    public static InvitationBoxResponse from(InvitationBoxView view) {
        Objects.requireNonNull(view, "view must not be null");
        List<InvitationResponse> items = view.invitations().stream()
                .map(InvitationResponse::from)
                .toList();
        return new InvitationBoxResponse(InvitationSummaryDto.from(view.summary()), items);
    }
}
