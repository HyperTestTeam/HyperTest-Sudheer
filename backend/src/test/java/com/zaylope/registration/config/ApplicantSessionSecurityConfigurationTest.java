package com.zaylope.registration.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.time.Duration;
import static org.assertj.core.api.Assertions.assertThat;

class ApplicantSessionSecurityConfigurationTest {
    ApplicationContextRunner runner(boolean secure, String profile) {
        return new ApplicationContextRunner().withUserConfiguration(ApplicantSessionSecurityConfiguration.class)
            .withPropertyValues("spring.profiles.active=" + profile)
            .withBean(ApplicantSessionProperties.class, () -> new ApplicantSessionProperties("SESSION", Duration.ofMinutes(30), secure));
    }
    @Test void rejectsInsecureCookiesForBothProductionProfileNames() {
        for (String profile : new String[]{"prod", "production"}) runner(false, profile).run(c -> assertThat(c).hasFailed());
    }
    @Test void permitsSecureProductionAndCompatibleLocalDevelopment() {
        runner(true, "prod").run(c -> assertThat(c).hasNotFailed());
        runner(true, "production").run(c -> assertThat(c).hasNotFailed());
        runner(false, "dev").run(c -> assertThat(c).hasNotFailed());
    }
}
