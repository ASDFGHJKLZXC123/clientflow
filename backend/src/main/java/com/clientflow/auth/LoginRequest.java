package com.clientflow.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Credentials submitted to {@code POST /api/auth/login}. Bean Validation rejects
 * blank fields and malformed email addresses before the service is reached.
 */
public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password) {
}
