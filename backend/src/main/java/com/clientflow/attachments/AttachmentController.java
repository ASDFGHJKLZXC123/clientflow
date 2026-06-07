package com.clientflow.attachments;

import com.clientflow.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets/{ticketId}/attachments")
public class AttachmentController {

    private final AttachmentService service;

    public AttachmentController(AttachmentService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<AttachmentResponse> create(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID ticketId,
            @Valid @RequestBody CreateAttachmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(principal, ticketId, request));
    }

    @GetMapping
    public ResponseEntity<List<AttachmentResponse>> list(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID ticketId) {
        return ResponseEntity.ok(service.list(principal, ticketId));
    }
}
