package com.zaylope.registration.config;

import com.zaylope.registration.email.BrevoEmailService;
import com.zaylope.registration.verification.BrevoEmailOtpDelivery;
import com.zaylope.registration.verification.EmailOtpDelivery;
import com.zaylope.registration.verification.MobileOtpDelivery;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties(BrevoProperties.class)
public class VerificationDeliveryConfiguration {
    @Bean
    org.springframework.beans.factory.InitializingBean validateVerificationConfiguration(VerificationProperties properties,
            org.springframework.core.env.Environment environment) {
        return () -> {
            boolean mock = environment.getProperty("app.verification.mock-delivery", Boolean.class, false);
            boolean consoleEnabled = environment.getProperty("app.verification.mock-console-enabled", Boolean.class, false);
            boolean local = environment.matchesProfiles("dev", "test");
            boolean restricted = environment.matchesProfiles("prod", "production", "staging");
            boolean localApplication = environment.getProperty("app.verification.mock-local-application", Boolean.class, false);
            boolean synthetic = environment.getProperty("app.verification.mock-synthetic-accounts", Boolean.class, false);
            if (localApplication && (!synthetic || !mock || !consoleEnabled || !local || restricted || !isLocalApplication(environment))) {
                throw new IllegalStateException("Local application OTP preview requires explicit mock/console opt-in, dev/test, loopback binding and the loopback zaylope database.");
            }
            if (mock && (!local || restricted)) throw new IllegalStateException("Mock OTP delivery requires only explicit dev/test profiles.");
            if (consoleEnabled) {
                if (!mock || !local || restricted || !isLoopbackBinding(environment)) {
                    throw new IllegalStateException("Console OTP display requires a dev/test profile, mock-delivery=true, and loopback server binding; production, staging, and unrestricted bindings are forbidden.");
                }
                String dbUrl = environment.getProperty("spring.datasource.url", "");
                if (!isIsolatedTestDatasource(dbUrl) && !(localApplication && isLocalApplication(environment))) {
                    throw new IllegalStateException("Console OTP display requires an isolated test datasource or explicit loopback-only local application preview with synthetic-account acknowledgement.");
                }
            }
            if ((properties.mobileEnabled() || properties.emailEnabled() || mock) && !properties.hasOtpHashKey())
                throw new IllegalStateException("Enabled OTP verification requires an environment OTP_HASH_KEY of at least 32 bytes.");
        };
    }

    private static boolean isLocalApplication(org.springframework.core.env.Environment environment) {
        if (!isLoopbackBinding(environment)) return false;
        try {
            String jdbc = environment.getProperty("spring.datasource.url", "");
            if (!jdbc.startsWith("jdbc:mysql://")) return false;
            var target = java.net.URI.create(jdbc.substring(5));
            return java.util.Set.of("127.0.0.1", "localhost", "[::1]", "::1").contains(target.getHost()) && "/zaylope".equals(target.getPath());
        } catch (RuntimeException invalid) { return false; }
    }
    private static boolean isLoopbackBinding(org.springframework.core.env.Environment environment) {
        return java.util.Set.of("127.0.0.1", "::1", "localhost").contains(environment.getProperty("server.address", ""));
    }

    static boolean isIsolatedTestDatasource(String dbUrl) {
        if (dbUrl == null || dbUrl.isBlank()) {
            return false;
        }
        try {
            if (!dbUrl.startsWith("jdbc:mysql://")) return false;
            var target = java.net.URI.create(dbUrl.substring(5));
            String schema = target.getPath().substring(1);
            return java.util.Set.of("127.0.0.1", "localhost", "::1", "[::1]").contains(target.getHost())
                && (schema.endsWith("_test") || schema.contains("_test_"));
        } catch (RuntimeException invalid) { return false; }
    }

    @Bean
    @ConditionalOnProperty(name="app.verification.mock-delivery", havingValue="true")
    com.zaylope.registration.verification.DevelopmentOtpDelivery developmentOtpDelivery(
            org.springframework.core.env.Environment environment) {
        boolean mock = environment.getProperty("app.verification.mock-delivery", Boolean.class, false);
        boolean consoleEnabled = environment.getProperty("app.verification.mock-console-enabled", Boolean.class, false);
        boolean local = environment.matchesProfiles("dev", "test");
        boolean restricted = environment.matchesProfiles("prod", "production", "staging");
        String dbUrl = environment.getProperty("spring.datasource.url", "");
        boolean localApplication = environment.getProperty("app.verification.mock-local-application", Boolean.class, false);
        boolean synthetic = environment.getProperty("app.verification.mock-synthetic-accounts", Boolean.class, false);
        boolean allowConsole = consoleEnabled && mock && local && !restricted && isLoopbackBinding(environment)
            && (isIsolatedTestDatasource(dbUrl) || localApplication && synthetic && isLocalApplication(environment));
        return new com.zaylope.registration.verification.DevelopmentOtpDelivery(java.time.Clock.systemUTC(), allowConsole);
    }

	@Bean
	@ConditionalOnProperty(name="app.verification.mock-delivery", havingValue="false", matchIfMissing=true)
	@ConditionalOnMissingBean(MobileOtpDelivery.class)
	MobileOtpDelivery unconfiguredMobileOtpDelivery() {
		return (mobileNumber, code) -> {
			throw new VerificationDeliveryUnavailableException(
					VerificationDeliveryUnavailableException.Reason.NOT_CONFIGURED);
		};
	}

	@Bean
	@org.springframework.boot.autoconfigure.condition.ConditionalOnExpression("!${app.verification.email-enabled:false} and !${app.verification.mock-delivery:false}")
	@ConditionalOnMissingBean(EmailOtpDelivery.class)
	EmailOtpDelivery disabledEmailOtpDelivery() {
		return (emailAddress, code) -> {
			throw new VerificationDeliveryUnavailableException(
					VerificationDeliveryUnavailableException.Reason.NOT_CONFIGURED);
		};
	}

	@Bean
	@org.springframework.boot.autoconfigure.condition.ConditionalOnExpression("${app.verification.email-enabled:false} and !${app.verification.mock-delivery:false}")
	@ConditionalOnMissingBean(EmailOtpDelivery.class)
	EmailOtpDelivery brevoEmailOtpDelivery(
			BrevoProperties brevoProperties,
			ObjectProvider<BrevoEmailService> brevoEmailServiceProvider,
			ObjectProvider<ObjectMapper> objectMapperProvider) {
		BrevoEmailService emailService = brevoEmailServiceProvider.getIfAvailable(
				() -> new BrevoEmailService(brevoProperties, objectMapperProvider.getIfAvailable(ObjectMapper::new)));
		return new BrevoEmailOtpDelivery(emailService);
	}
}

