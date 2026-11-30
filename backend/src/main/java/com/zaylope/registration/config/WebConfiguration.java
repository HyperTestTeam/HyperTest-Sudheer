package com.zaylope.registration.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

@Configuration
public class WebConfiguration {

	private static final List<String> CREDENTIAL_METHODS =
			List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS");
	private static final List<String> PUBLIC_METHODS = List.of("GET", "HEAD", "OPTIONS");
	private static final List<String> CREDENTIAL_HEADERS = List.of(
			"Accept", "Content-Type", "X-Zaylope-Request", "Authorization", "X-Admin-Token",
			"X-XSRF-TOKEN", "X-CSRF-TOKEN");
	private static final List<String> PUBLIC_HEADERS =
			List.of("Accept", "Content-Type", "X-Zaylope-Request");

	@Bean
	public CorsOriginPolicy corsOriginPolicy(
			@Value("${app.cors.allowed-origin:http://localhost:5173}") String allowedOrigins,
			@Value("${app.cors.credential-origin-patterns:}") String credentialedPatterns,
			@Value("${app.cors.public-origin-patterns:https://*.vercel.app}") String publicPatterns,
			@Value("${app.cors.allow-unrestricted-origins:false}") boolean allowUnrestrictedOrigins,
			Environment environment) {
		boolean isolatedDevelopmentOptIn = allowUnrestrictedOrigins
				&& environment.matchesProfiles("dev & !prod & !production & !test");
		boolean developmentProfile = environment.matchesProfiles("dev & !prod & !production & !test");
		return new CorsOriginPolicy(
				allowedOrigins,
				credentialedPatterns,
				publicPatterns,
				developmentProfile,
				isolatedDevelopmentOptIn);
	}

	@Bean
	public FilterRegistrationBean<CorsFilter> applicantCorsFilter(CorsOriginPolicy originPolicy) {
		CorsConfigurationSource source = request -> corsConfiguration(originPolicy, request);
		FilterRegistrationBean<CorsFilter> registration =
				new FilterRegistrationBean<>(new CorsFilter(source));
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 5);
		return registration;
	}

	private static CorsConfiguration corsConfiguration(
			CorsOriginPolicy originPolicy, HttpServletRequest request) {
		if (!request.getServletPath().startsWith("/api/v1/")) {
			return null;
		}
		String origin = request.getHeader(HttpHeaders.ORIGIN);
		if (origin == null || origin.isBlank()) {
			return null;
		}

		boolean credentialedOrigin = originPolicy.isCredentialedOriginAllowed(origin);
		boolean publicOrigin = !credentialedOrigin
				&& originPolicy.isPublicNonCredentialedOriginAllowed(origin);
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(credentialedOrigin || publicOrigin ? List.of(origin) : List.of());
		cors.setAllowedMethods(credentialedOrigin ? CREDENTIAL_METHODS : PUBLIC_METHODS);
		cors.setAllowedHeaders(credentialedOrigin ? CREDENTIAL_HEADERS : PUBLIC_HEADERS);
		cors.setExposedHeaders(List.of("Retry-After"));
		cors.setAllowCredentials(credentialedOrigin);
		cors.setMaxAge(3600L);
		return cors;
	}
}
