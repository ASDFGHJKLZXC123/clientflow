package com.clientflow.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Phase 3.1 — request-id tracing.
 *
 * <p>Establishes a correlatable request id in the SLF4J {@link MDC} for the whole
 * lifetime of each HTTP request, so every log line emitted while handling a
 * request can be tied back to that request (the log pattern in
 * {@code logback-spring.xml} renders {@code %X{requestId}}). The id is also echoed
 * back on the response as {@code X-Request-Id} so clients and upstream proxies can
 * correlate too.
 *
 * <p>If the caller supplies an {@code X-Request-Id} header it is honoured (trimmed,
 * length-capped to avoid log-injection / unbounded MDC values); otherwise a fresh
 * UUID is generated. Runs at highest precedence — before Spring Security — so the
 * id is present even for authentication/authorization failures.
 *
 * <p>This same MDC key is the intended source for the deferred audit-log
 * {@code request_id} column (BUILDING_PLAN Phase 2.1); the filter is here now
 * because request-id tracing is part of the Phase 3 core-gate hardening.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    /** Incoming/outgoing correlation header. */
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    /** MDC key referenced by the logback pattern. */
    public static final String REQUEST_ID_MDC_KEY = "requestId";

    /** Cap on an accepted client-supplied id to bound MDC/log size. */
    private static final int MAX_REQUEST_ID_LENGTH = 64;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String requestId = resolveRequestId(request.getHeader(REQUEST_ID_HEADER));
        MDC.put(REQUEST_ID_MDC_KEY, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            // Always clear so the id never leaks onto a pooled thread's next request.
            MDC.remove(REQUEST_ID_MDC_KEY);
        }
    }

    private static String resolveRequestId(String supplied) {
        if (supplied != null) {
            String trimmed = supplied.trim();
            if (!trimmed.isEmpty()) {
                // Keep only safe characters and cap the length to prevent log injection.
                String sanitized = trimmed.replaceAll("[^A-Za-z0-9._-]", "");
                if (!sanitized.isEmpty()) {
                    return sanitized.length() > MAX_REQUEST_ID_LENGTH
                            ? sanitized.substring(0, MAX_REQUEST_ID_LENGTH)
                            : sanitized;
                }
            }
        }
        return UUID.randomUUID().toString();
    }
}
