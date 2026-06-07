package com.clientflow.auth;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Reusable authentication beans. Exposes a {@link PasswordEncoder} for password
 * hashing and enables binding of {@link JwtProperties}. Intentionally does not
 * define a {@code SecurityFilterChain} — HTTP security lives in
 * {@code com.clientflow.common.SecurityConfig}.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityBeans {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
