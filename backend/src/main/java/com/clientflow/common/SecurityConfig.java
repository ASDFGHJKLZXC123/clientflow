package com.clientflow.common;

import com.clientflow.auth.JwtAuthenticationFilter;
import com.clientflow.auth.RestSecurityErrorHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.ArrayList;
import java.util.List;

@Configuration
public class SecurityConfig {

    // Always public: health checks.
    private static final String[] HEALTH_PATHS = {
            "/api/health",
            "/actuator/health"
    };

    // OpenAPI/Swagger UI. Only exposed without authentication when
    // clientflow.security.public-api-docs is true. Default true keeps the
    // local Capstone usable; production sets it false (see application-prod.yml)
    // so the API docs are not publicly reachable.
    private static final String[] API_DOCS_PATHS = {
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html"
    };

    private final boolean publicApiDocs;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestSecurityErrorHandler securityErrorHandler;

    public SecurityConfig(
            @Value("${clientflow.security.public-api-docs:true}") boolean publicApiDocs,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            RestSecurityErrorHandler securityErrorHandler) {
        this.publicApiDocs = publicApiDocs;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.securityErrorHandler = securityErrorHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        List<String> publicPaths = new ArrayList<>(List.of(HEALTH_PATHS));
        if (publicApiDocs) {
            publicPaths.addAll(List.of(API_DOCS_PATHS));
        }

        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(publicPaths.toArray(new String[0])).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * The JWT filter is wired into the security chain via {@code addFilterBefore}.
     * Disable its automatic registration as a plain servlet filter so it does not
     * also run, redundantly, outside Spring Security on every request.
     */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtAuthenticationFilterRegistration(
            JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration =
                new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
