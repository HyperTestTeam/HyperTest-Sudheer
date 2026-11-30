package com.zaylope.registration.credentials;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

@Configuration
public class PasswordCreationConfiguration {
    @Bean PasswordCreationFeature passwordCreationFeature(
            @Value("${app.password-creation.enabled:false}") boolean enabled) { return new PasswordCreationFeature(enabled); }
    @Bean InitializingBean validatePasswordCreationRelease(
            PasswordCreationFeature feature,
            PasswordLoginConfiguration.Feature login,
            PasswordRecoveryConfiguration.Feature recovery,
            Environment environment) {
        return () -> {
            if (feature.enabled() && (!login.enabled() || !recovery.enabled())) {
                throw new IllegalStateException("Password creation requires password login and recovery to be enabled together.");
            }
        };
    }
    @Bean InitializingBean restrictShortStandalonePasswordInProduction(
            PasswordCreationFeature feature,
            @Value("${app.password-policy.min-length:8}") int minLength,
            @Value("${app.password-policy.short-standalone-approved:false}") boolean approved,
            Environment environment) {
        return () -> {
            if (feature.enabled() && minLength < 15 && !approved
                    && (environment.matchesProfiles("prod", "production") || !environment.matchesProfiles("dev", "test"))) {
                throw new IllegalStateException("Standalone passwords under 15 characters require production security approval or mandatory MFA.");
            }
        };
    }
    @Bean Argon2PasswordEncoder applicantPasswordEncoder() {
        return new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
    }
    public record PasswordCreationFeature(boolean enabled) {}
}
