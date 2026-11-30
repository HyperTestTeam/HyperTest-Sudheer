package com.zaylope.registration.config;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

class VerificationDeliveryConfigurationTest {
    @Test void developmentPropertiesDefaultToMockDisabled() throws Exception {
        var properties=new java.util.Properties();
        try(var stream=new org.springframework.core.io.ClassPathResource("application-dev.properties").getInputStream()){properties.load(stream);}
        assertThat(properties.getProperty("app.verification.mock-delivery")).isEqualTo("${OTP_MOCK_DELIVERY:false}");
        try(var stream=new org.springframework.core.io.ClassPathResource("application.properties").getInputStream()){properties.load(stream);}
        assertThat(properties.getProperty("app.verification.mock-delivery")).isEqualTo("${OTP_MOCK_DELIVERY:false}");
        assertThat(properties.getProperty("app.verification.mock-console-enabled")).isEqualTo("${OTP_MOCK_CONSOLE_ENABLED:false}");
    }
    private ApplicationContextRunner runner(String profile, String secret) {
        return new ApplicationContextRunner().withUserConfiguration(VerificationDeliveryConfiguration.class)
            .withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
            .withPropertyValues("app.verification.mock-delivery=true", "app.verification.email-enabled=true", "server.address=127.0.0.1")
            .withBean(VerificationProperties.class, () -> new VerificationProperties(true, true, secret, Duration.ofMinutes(5), Duration.ofMinutes(1), Duration.ofHours(1), 5, 5));
    }

    @Test void productionRejectsMockDelivery() { runner("prod", "test-only-strong-key-with-at-least-32-bytes").run(context -> assertThat(context).hasFailed()); }
    @Test void productionAliasRejectsMockDelivery() { runner("production", "test-only-strong-key-with-at-least-32-bytes").run(context -> assertThat(context).hasFailed()); }
    @Test void noExplicitLocalProfileRejectsMockDelivery() { runner("default", "test-only-strong-key-with-at-least-32-bytes").run(context -> assertThat(context).hasFailed()); }
    @Test void enabledVerificationRejectsMissingSecret() { runner("test", "").run(context -> assertThat(context).hasFailed()); }

    @Test void explicitDevelopmentAllowsMockWithoutSmtp() {
        runner("dev", "test-only-strong-key-with-at-least-32-bytes").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(com.zaylope.registration.verification.DevelopmentOtpDelivery.class);
            assertThat(context.getBean(com.zaylope.registration.verification.DevelopmentOtpDelivery.class).isConsoleDisplayEnabled()).isFalse();
        });
    }

    @Test void consoleDisplayRejectsProductionAndStaging() {
        for (String profile : new String[]{"prod", "production", "staging"}) {
            runner(profile, "test-only-strong-key-with-at-least-32-bytes")
                .withPropertyValues("app.verification.mock-console-enabled=true", "spring.datasource.url=jdbc:mysql://localhost:3306/zaylope_auth_test")
                .run(context -> assertThat(context).hasFailed());
        }
    }

    @Test void consoleDisplayRejectsMainDatabaseAndAllowsIsolatedTestDatabase() {
        runner("dev", "test-only-strong-key-with-at-least-32-bytes")
            .withPropertyValues("app.verification.mock-console-enabled=true", "spring.datasource.url=jdbc:mysql://localhost:3306/zaylope")
            .run(context -> assertThat(context).hasFailed());
        runner("dev", "test-only-strong-key-with-at-least-32-bytes")
            .withPropertyValues("app.verification.mock-console-enabled=true", "spring.datasource.url=jdbc:mysql://localhost:3306/zaylope_auth_test")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(com.zaylope.registration.verification.DevelopmentOtpDelivery.class).isConsoleDisplayEnabled()).isTrue();
            });
    }
    @Test void explicitLoopbackLocalApplicationAllowsMainDatabaseWithoutReplacingIt() {
        runner("dev", "test-only-strong-key-with-at-least-32-bytes")
            .withPropertyValues("app.verification.mock-console-enabled=true", "app.verification.mock-local-application=true",
                "app.verification.mock-synthetic-accounts=true",
                "server.address=127.0.0.1", "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/zaylope")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(com.zaylope.registration.verification.DevelopmentOtpDelivery.class).isConsoleDisplayEnabled()).isTrue();
            });
    }
    @Test void localApplicationRejectsRemoteDatabaseAndNonLoopbackBinding() {
        for (String[] settings : new String[][]{{"0.0.0.0", "127.0.0.1"}, {"127.0.0.1", "db.example.com"}}) {
            runner("dev", "test-only-strong-key-with-at-least-32-bytes")
                .withPropertyValues("app.verification.mock-console-enabled=true", "app.verification.mock-local-application=true",
                    "app.verification.mock-synthetic-accounts=true",
                    "server.address="+settings[0], "spring.datasource.url=jdbc:mysql://"+settings[1]+":3306/zaylope")
                .run(context -> assertThat(context).hasFailed());
        }
    }
    @Test void mainConsoleRequiresExplicitSyntheticAccountAcknowledgement() {
        runner("dev", "test-only-strong-key-with-at-least-32-bytes")
            .withPropertyValues("app.verification.mock-console-enabled=true", "app.verification.mock-local-application=true",
                "server.address=127.0.0.1", "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/zaylope")
            .run(context -> assertThat(context).hasFailed());
    }
    @Test void testNameInRemoteUrlOrQueryCannotAuthorizeConsoleDisplay() {
        for (String url : new String[]{"jdbc:mysql://remote.example:3306/zaylope_test", "jdbc:mysql://localhost:3306/zaylope?comment=_test"}) {
            runner("dev", "test-only-strong-key-with-at-least-32-bytes")
                .withPropertyValues("app.verification.mock-console-enabled=true", "spring.datasource.url="+url)
                .run(context -> assertThat(context).hasFailed());
        }
    }
}
