package com.clientflow.common;

import java.time.Instant;

/**
 * Immutable error payload returned by {@link GlobalExceptionHandler}.
 *
 * @param timestamp when the error was produced
 * @param status    HTTP status code
 * @param error     HTTP status reason phrase
 * @param message   human-readable error detail
 * @param path      request URI that produced the error
 */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path) {
}
