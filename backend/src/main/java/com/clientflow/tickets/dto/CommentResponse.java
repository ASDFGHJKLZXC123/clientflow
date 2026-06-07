package com.clientflow.tickets.dto;

import com.clientflow.tickets.CommentVisibility;
import com.clientflow.users.UserRole;
import java.time.Instant;
import java.util.UUID;

public record CommentResponse(
        UUID id,
        UUID ticketId,
        UUID authorId,
        String authorName,
        String authorEmail,
        UserRole authorRole,
        CommentVisibility visibility,
        String body,
        Instant createdAt,
        Instant updatedAt) {
}
