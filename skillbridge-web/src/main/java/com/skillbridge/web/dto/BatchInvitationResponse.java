package com.skillbridge.web.dto;

import com.skillbridge.model.BatchInvitationResult;

import java.util.List;
import java.util.Objects;

/**
 * Response DTO separating successfully sent invitations from per-candidate failures.
 */
public record BatchInvitationResponse(
        List<InvitationResponse> succeeded,
        List<BatchInvitationFailureDto> failed
) {

    public record BatchInvitationFailureDto(
            long recipientId,
            String recipientName,
            String reason
    ) {
        public static BatchInvitationFailureDto from(BatchInvitationResult.BatchInvitationFailure failure) {
            Objects.requireNonNull(failure, "failure must not be null");
            return new BatchInvitationFailureDto(failure.studentId(), failure.studentName(), failure.reason());
        }
    }

    public static BatchInvitationResponse from(List<InvitationResponse> succeeded,
                                               List<BatchInvitationFailureDto> failed) {
        return new BatchInvitationResponse(List.copyOf(succeeded), List.copyOf(failed));
    }
}
