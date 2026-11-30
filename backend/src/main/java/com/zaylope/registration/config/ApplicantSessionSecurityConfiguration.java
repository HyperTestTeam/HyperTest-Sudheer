package com.zaylope.registration.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
public class ApplicantSessionSecurityConfiguration {
    @Bean
    InitializingBean requireSecureProductionSessionCookies(ApplicantSessionProperties sessions, Environment environment) {
        return () -> {
            if (environment.matchesProfiles("prod", "production") && !sessions.secureCookie()) {
                throw new IllegalStateException("Production applicant session cookies require Secure=true and HTTPS.");
            }
        };
    }
}
