package com.zaylope.registration.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CorsOriginPolicyTest {

	private final ApplicationContextRunner contextRunner =
			new ApplicationContextRunner().withUserConfiguration(WebConfiguration.class);

	@Test
	void acceptsExactCredentialOriginsAndConfiguredProjectPatterns() {
		contextRunner
				.withPropertyValues(
						"spring.profiles.active=prod",
						"app.cors.allowed-origin=https://hyper-test-sudheer.vercel.app",
						"app.cors.credential-origin-patterns=https://zaylope-*-team.vercel.app",
						"app.cors.public-origin-patterns=https://*.vercel.app")
				.run(context -> {
					assertThat(context).hasNotFailed();
					CorsOriginPolicy policy = context.getBean(CorsOriginPolicy.class);
					assertThat(policy.isCredentialedOriginAllowed(
							"https://zaylope-git-main-team.vercel.app")).isTrue();
					assertThat(policy.isCredentialedOriginAllowed(
							"https://another-project-git-main-team.vercel.app")).isFalse();
					assertThat(policy.isPublicNonCredentialedOriginAllowed(
							"https://zaylope-git-main-team.vercel.app")).isFalse();
					assertThat(policy.isPublicNonCredentialedOriginAllowed(
							"https://another-project.vercel.app")).isTrue();
				});
	}

	@Test
	void broadVercelPatternIsNotAcceptedForCredentialedRequests() {
		assertThrows(IllegalArgumentException.class,
				() -> new CorsOriginPolicy(
						"https://hyper-test-sudheer.vercel.app",
						"https://*.vercel.app",
						"https://*.vercel.app",
						false,
						false));
	}

	@Test
	void publicVercelPatternDoesNotGrantCredentialAuthorization() {
		CorsOriginPolicy policy = new CorsOriginPolicy(
				"https://hyper-test-sudheer.vercel.app",
				"",
				"https://*.vercel.app",
				false,
				false);

		assertThat(policy.isPublicNonCredentialedOriginAllowed(
				"https://unrelated-project.vercel.app")).isTrue();
		assertThat(policy.isCredentialedOriginAllowed(
				"https://unrelated-project.vercel.app")).isFalse();
		assertThat(policy.isPublicNonCredentialedOriginAllowed(
				"http://unrelated-project.vercel.app")).isFalse();
	}

	@Test
	void rejectsPathsMalformedOriginsAndUnscopedCredentialPatterns() {
		assertThrows(IllegalArgumentException.class,
				() -> new CorsOriginPolicy(
						"https://hyper-test-sudheer.vercel.app/api",
						"",
						"https://*.vercel.app",
						false,
						false));
		assertThrows(IllegalArgumentException.class,
				() -> new CorsOriginPolicy(
						"https://hyper-test-sudheer.vercel.app",
						"https://*.example.com",
						"https://*.vercel.app",
						false,
						false));
		assertThrows(IllegalArgumentException.class,
				() -> new CorsOriginPolicy(
						"http://localhost:5173",
						"",
						"https://*.vercel.app",
						false,
						false));
	}

	@Test
	void localhostPortPatternsAreConfigurableOnlyForDevelopment() {
		CorsOriginPolicy developmentPolicy = new CorsOriginPolicy(
				"http://localhost:5173",
				"http://localhost:*,http://127.0.0.1:*",
				"https://*.vercel.app",
				true,
				false);

		assertThat(developmentPolicy.isCredentialedOriginAllowed(
				"http://localhost:4173")).isTrue();
		assertThat(developmentPolicy.isCredentialedOriginAllowed(
				"http://127.0.0.1:8080")).isTrue();
		assertThrows(IllegalArgumentException.class,
				() -> new CorsOriginPolicy(
						"https://hyper-test-sudheer.vercel.app",
						"http://localhost:*",
						"https://*.vercel.app",
						false,
						false));
	}

	@Test
	void unrestrictedDevelopmentOptInRemainsIsolated() {
		assertThrows(IllegalArgumentException.class,
				() -> new CorsOriginPolicy(
						"*", "", "https://*.vercel.app", false, true));
		assertThrows(IllegalArgumentException.class,
				() -> new CorsOriginPolicy(
						"*", "", "https://*.vercel.app", true, false));

		CorsOriginPolicy developmentPolicy = new CorsOriginPolicy(
				"*", "", "https://*.vercel.app", true, true);
		assertThat(developmentPolicy.isCredentialedOriginAllowed(
				"https://local-test.example")).isTrue();
	}
}
