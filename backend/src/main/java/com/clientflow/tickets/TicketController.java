package com.clientflow.tickets;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.tickets.dto.AssignTicketRequest;
import com.clientflow.tickets.dto.CommentResponse;
import com.clientflow.tickets.dto.CreateCommentRequest;
import com.clientflow.tickets.dto.CreateTicketRequest;
import com.clientflow.tickets.dto.StatusTransitionRequest;
import com.clientflow.tickets.dto.TicketResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final CommentService commentService;

    public TicketController(TicketService ticketService, CommentService commentService) {
        this.ticketService = ticketService;
        this.commentService = commentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse create(
            @Valid @RequestBody CreateTicketRequest request, Authentication authentication) {
        return ticketService.createTicket(principal(authentication), request);
    }

    @GetMapping
    public List<TicketResponse> list(Authentication authentication) {
        return ticketService.listTickets(principal(authentication));
    }

    @GetMapping("/{id}")
    public TicketResponse get(@PathVariable UUID id, Authentication authentication) {
        return ticketService.getTicket(principal(authentication), id);
    }

    @PostMapping("/{id}/assign")
    public TicketResponse assign(
            @PathVariable UUID id,
            @Valid @RequestBody AssignTicketRequest request,
            Authentication authentication) {
        return ticketService.assignTicket(principal(authentication), id, request.assigneeId());
    }

    @PostMapping("/{id}/status")
    public TicketResponse transition(
            @PathVariable UUID id,
            @Valid @RequestBody StatusTransitionRequest request,
            Authentication authentication) {
        return ticketService.transitionStatus(principal(authentication), id, request.status());
    }

    @GetMapping("/{ticketId}/comments")
    public List<CommentResponse> listComments(
            @PathVariable UUID ticketId, Authentication authentication) {
        return commentService.listComments(principal(authentication), ticketId);
    }

    @PostMapping("/{ticketId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse createComment(
            @PathVariable UUID ticketId,
            @Valid @RequestBody CreateCommentRequest request,
            Authentication authentication) {
        return commentService.createComment(principal(authentication), ticketId, request);
    }

    private AuthenticatedUser principal(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        return principal;
    }
}
