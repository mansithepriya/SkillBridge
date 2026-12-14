package com.skillbridge.web.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillbridge.service.ValidationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Validated request payload for inviting up to 12 selected candidates to a project.
 * Rejects protected fields such as senderId or ownerId.
 */
public final class BatchInvitationRequest {

    @JsonProperty("projectId")
    @NotNull(message = "projectId is required.")
    @Positive(message = "projectId must be a positive identifier.")
    private Long projectId;

    @JsonProperty("recipients")
    @NotEmpty(message = "At least one recipient is required.")
    @Size(max = 12, message = "Batch invitations cannot exceed 12 recipients per request.")
    @Valid
    private List<BatchInvitationCandidateRequest> recipients;

    @JsonAnySetter
    void rejectUnknownField(String fieldName, Object ignoredValue) {
        throw new ValidationException("Protected or unrecognized field is not allowed: " + fieldName);
    }

    public Long projectId() {
        return projectId;
    }

    public List<BatchInvitationCandidateRequest> recipients() {
        return recipients;
    }

    public static final class BatchInvitationCandidateRequest {

        @JsonProperty("recipientId")
        @NotNull(message = "recipientId is required.")
        @Positive(message = "recipientId must be a positive identifier.")
        private Long recipientId;

        @JsonProperty("proposedRole")
        @Size(max = 80, message = "Proposed role must not exceed 80 characters.")
        private String proposedRole;

        @JsonProperty("message")
        @Size(max = 2000, message = "Invitation message must not exceed 2000 characters.")
        private String message;

        @JsonAnySetter
        void rejectUnknownField(String fieldName, Object ignoredValue) {
            throw new ValidationException("Protected or unrecognized field is not allowed: " + fieldName);
        }

        public Long recipientId() {
            return recipientId;
        }

        public String proposedRole() {
            return proposedRole;
        }

        public String message() {
            return message;
        }
    }
}
