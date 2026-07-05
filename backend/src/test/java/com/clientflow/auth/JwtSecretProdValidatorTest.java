package com.clientflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Phase 1.4: proves the prod-profile JWT-secret fail-fast guard without a live
 * {@code prod} boot (which would require a real Postgres datasource + Flyway and
 * fail for reasons unrelated to the JWT guard).
 *
 * <p>Uses an {@link ApplicationContextRunner} that registers only
 * {@link JwtProperties} and {@link JwtSecretProdValidator} with the {@code prod}
 * profile active — no datasource involved. The context must fail to start with
 * the default (or a too-short) secret and start cleanly with a supplied 32+ byte
 * secret.
 */
class JwtSecretProdValidatorTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles("prod"))
            .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(TestConfig.class);

    @Test
    void contextFailsWithDefaultPlaceholderSecret() {
        runner.withPropertyValues(
                        "clientflow.security.jwt.secret=" + JwtProperties.DEFAULT_DEV_SECRET)
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("placeholder"));
    }

    @Test
    void contextFailsWithTooShortSecret() {
        runner.withPropertyValues("clientflow.security.jwt.secret=short-secret")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("too short"));
    }

    @Test
    void contextFailsWithBlankSecret() {
        runner.withPropertyValues("clientflow.security.jwt.secret=")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void contextStartsWithSuppliedStrongSecret() {
        // 48 bytes, clearly not the placeholder.
        String strong = "0123456789abcdef0123456789abcdef0123456789abcdef";
        runner.withPropertyValues("clientflow.security.jwt.secret=" + strong)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(JwtSecretProdValidator.class);
                    assertThat(context.getBean(JwtProperties.class).getSecret()).isEqualTo(strong);
                });
    }

    @Configuration
    @EnableConfigurationProperties(JwtProperties.class)
    static class TestConfig {
        // The validator is @Profile("prod"); the runner activates that profile so
        // it is registered and its @PostConstruct guard runs.
        @org.springframework.context.annotation.Bean
        JwtSecretProdValidator jwtSecretProdValidator(JwtProperties properties) {
            return new JwtSecretProdValidator(properties);
        }
    }
}
