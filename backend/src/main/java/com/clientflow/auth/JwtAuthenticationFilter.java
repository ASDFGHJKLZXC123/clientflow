package com.clientflow.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates requests that carry a {@code Bearer} JWT.
 *
 * <ul>
 *   <li>No {@code Authorization: Bearer ...} header — the chain continues
 *       unauthenticated; downstream authorization decides if the route is open.</li>
 *   <li>A Bearer token that is malformed, has a bad signature, or is expired —
 *       the request is rejected immediately with a JSON 401 so protected routes
 *       never surface a 500.</li>
 *   <li>A valid token — an {@link AuthenticatedUser} principal is placed in the
 *       {@link SecurityContextHolder} with a single {@code ROLE_<role>} authority.</li>
 * </ul>
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final RestSecurityErrorHandler errorHandler;

    public JwtAuthenticationFilter(JwtTokenService jwtTokenService, RestSecurityErrorHandler errorHandler) {
        this.jwtTokenService = jwtTokenService;
        this.errorHandler = errorHandler;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        AuthenticatedUser principal;
        try {
            principal = jwtTokenService.parseToken(header.substring(BEARER_PREFIX.length()));
        } catch (IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
            errorHandler.writeError(request, response, HttpStatus.UNAUTHORIZED, "Invalid or expired token");
            return;
        }

        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name())));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        filterChain.doFilter(request, response);
    }
}
