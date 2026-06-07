package com.clientflow.attachments;

import java.time.Instant;
import java.util.UUID;

public record AttachmentResponse(
        UUID id,
        UUID organizationId,
        UUID ticketId,
        UUID uploadedById,
        String uploadedByName,
        String fileName,
        String contentType,
        long sizeBytes,
        String storagePath,
        Instant createdAt) {
}
