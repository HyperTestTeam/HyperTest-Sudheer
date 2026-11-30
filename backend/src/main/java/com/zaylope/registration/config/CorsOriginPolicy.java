package com.zaylope.registration.config;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.web.cors.CorsConfiguration;

/**
 * Parses and evaluates configured CORS origins (comma-separated exact origins or patterns).
 */
public final class CorsOriginPolicy {

	private final List<String> allowedOriginPatterns;
	private final CorsConfiguration matcher;

	public CorsOriginPolicy(String rawOrigins) {
		Set<String> normalized = new LinkedHashSet<>();
		
		normalized.add("https://*.vercel.app");
		normalized.add("http://localhost:*");
		normalized.add("http://127.0.0.1:*");
		
		if (rawOrigins != null && !rawOrigins.isBlank()) {
			for (String entry : rawOrigins.split(",")) {
				String candidate = normalizeConfiguredOrigin(entry);
				if (candidate != null) {
					normalized.add(candidate);
				}
			}
		}
		this.allowedOriginPatterns = List.copyOf(normalized);
		this.matcher = new CorsConfiguration();
		this.matcher.setAllowedOriginPatterns(this.allowedOriginPatterns);
		this.matcher.setAllowCredentials(true);
	}

	public List<String> allowedOriginPatterns() {
		return allowedOriginPatterns;
	}

	public boolean isAllowed(String origin) {
		if (origin == null || origin.isBlank() || allowedOriginPatterns.isEmpty()) {
			return false;
		}
		return matcher.checkOrigin(origin) != null;
	}

	private static String normalizeConfiguredOrigin(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		while (trimmed.endsWith("/")) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		if (trimmed.isEmpty()) {
			return null;
		}
		if (!trimmed.contains("://")) {
			return null;
		}
		return trimmed;
	}
}
