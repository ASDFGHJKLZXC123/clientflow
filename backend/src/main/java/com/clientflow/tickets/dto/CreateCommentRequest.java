package com.clientflow.tickets.dto;

import com.clientflow.tickets.CommentVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateCommentRequest(
        @NotBlank String body,
        @NotNull CommentVisibility visibility) {
}
