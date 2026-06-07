package com.clientflow.auth;

import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserStatus;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Authenticates credentials and mints JWTs. Missing accounts, non-active
 * accounts, and bad passwords all fail with the same opaque 401 so callers
 * cannot probe which emails exist.
 */
@Service
public class AuthService {

    private static final String INVALID_CREDENTIALS = "Invalid email or password";

    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final JwtProperties jwtProperties;

    public AuthService(
            UserAccountRepository users,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            JwtProperties jwtProperties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.jwtProperties = jwtProperties;
    }

    /** Verifies credentials and returns a signed token plus the user profile. */
    public LoginResponse login(String email, String password) {
        UserAccount user = users.findByEmailIgnoreCase(email)
                .orElseThrow(AuthService::unauthorized);
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw unauthorized();
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw unauthorized();
        }
        String token = jwtTokenService.createToken(user);
        return new LoginResponse(
                token, "Bearer", jwtProperties.getExpirationSeconds(), profileFor(user));
    }

    /**
     * Re-loads the account behind a validated token and confirms it still exists
     * and is active, returning its current profile. Tokens for accounts deleted
     * or deactivated after issuance are rejected with the same opaque 401.
     */
    public AuthUserProfile currentUserProfile(AuthenticatedUser principal) {
        UserAccount user = users.findWithOrganizationById(principal.userId())
                .orElseThrow(AuthService::unauthorized);
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw unauthorized();
        }
        return profileFor(user);
    }

    /** Maps an account to its public-facing profile, including tenant context. */
    public AuthUserProfile profileFor(UserAccount user) {
        return new AuthUserProfile(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getOrganization().getId(),
                user.getOrganization().getName());
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS);
    }
}
