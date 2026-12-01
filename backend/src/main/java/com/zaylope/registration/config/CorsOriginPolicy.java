package com.zaylope.registration.config;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.web.cors.CorsConfiguration;

/** Separates credentialed application origins from public, non-credentialed origins. */
public final class CorsOriginPolicy {

	private static final String VERCEL_ORIGIN_PATTERN = "https://*.vercel.app";
	private static final String VERCEL_SUFFIX = ".vercel.app";

	private final List<String> credentialedOriginPatterns;
	private final List<String> publicOriginPatterns;
	private final CorsConfiguration credentialedMatcher;
	private final CorsConfiguration publicMatcher;

	public CorsOriginPolicy(
			String allowedOrigins,
			String credentialedPatterns,
			String publicPatterns,
			boolean developmentProfile,
			boolean allowUnrestrictedDevelopmentOrigins) {
		boolean developmentWildcardOptIn = developmentProfile && allowUnrestrictedDevelopmentOrigins;
		Set<String> credentialed = new LinkedHashSet<>();
		addAllowedOrigins(credentialed, allowedOrigins, developmentProfile, developmentWildcardOptIn);
		addCredentialedPatterns(credentialed, credentialedPatterns, developmentProfile,
				developmentWildcardOptIn);

		Set<String> publicOrigins = new LinkedHashSet<>();
		addPublicPatterns(publicOrigins, publicPatterns, developmentProfile, developmentWildcardOptIn);

		if (credentialed.isEmpty() && publicOrigins.isEmpty()) {
			throw new IllegalArgumentException("At least one valid CORS origin or pattern is required.");
		}

		this.credentialedOriginPatterns = List.copyOf(credentialed);
		this.publicOriginPatterns = List.copyOf(publicOrigins);
		this.credentialedMatcher = matcher(this.credentialedOriginPatterns);
		this.publicMatcher = matcher(this.publicOriginPatterns);
	}

	public List<String> credentialedOriginPatterns() {
		return credentialedOriginPatterns;
	}

	public List<String> publicOriginPatterns() {
		return publicOriginPatterns;
	}

	public boolean isCredentialedOriginAllowed(String origin) {
		return matches(credentialedMatcher, origin);
	}

	public boolean isPublicNonCredentialedOriginAllowed(String origin) {
		return !isCredentialedOriginAllowed(origin) && matches(publicMatcher, origin);
	}

	public boolean isAllowed(String origin) {
		return isCredentialedOriginAllowed(origin) || isPublicNonCredentialedOriginAllowed(origin);
	}

	private static void addAllowedOrigins(
			Set<String> origins, String rawOrigins, boolean developmentProfile, boolean developmentWildcardOptIn) {
		for (String entry : entries(rawOrigins)) {
			String candidate = normalize(entry);
			if (candidate.contains("*")) {
				if (!developmentWildcardOptIn || !isValidDevelopmentPattern(candidate)) {
					throw invalidOrigin("app.cors.allowed-origin");
				}
				origins.add(candidate);
			} else if (isValidExactOrigin(candidate, developmentProfile)) {
				origins.add(candidate);
			} else {
				throw invalidOrigin("app.cors.allowed-origin");
			}
		}
	}

	private static void addCredentialedPatterns(
			Set<String> origins, String rawPatterns, boolean developmentProfile,
			boolean developmentWildcardOptIn) {
		for (String entry : entries(rawPatterns)) {
			String candidate = normalize(entry);
			if (candidate.contains("*")) {
				boolean projectPattern = isProjectScopedVercelPattern(candidate);
				boolean localhostPattern = developmentProfile && isLocalhostPortPattern(candidate);
				boolean unrestrictedDevelopmentPattern =
						developmentWildcardOptIn && isValidDevelopmentPattern(candidate);
				if (!projectPattern && !localhostPattern && !unrestrictedDevelopmentPattern) {
					throw invalidOrigin("app.cors.credential-origin-patterns");
				}
				origins.add(candidate);
			} else if (isValidExactOrigin(candidate, developmentProfile)) {
				origins.add(candidate);
			} else {
				throw invalidOrigin("app.cors.credential-origin-patterns");
			}
		}
	}

	private static void addPublicPatterns(
			Set<String> origins, String rawPatterns, boolean developmentProfile,
			boolean developmentWildcardOptIn) {
		for (String entry : entries(rawPatterns)) {
			String candidate = normalize(entry);
			if ("*".equals(candidate)) {
				if (!developmentWildcardOptIn) {
					throw invalidOrigin("app.cors.public-origin-patterns");
				}
				origins.add(candidate);
			} else if (candidate.contains("*")) {
				boolean vercelWildcard = VERCEL_ORIGIN_PATTERN.equalsIgnoreCase(candidate);
				boolean projectVercelPattern = isProjectScopedVercelPattern(candidate);
				boolean httpsSubdomainPattern = isValidHttpsSubdomainPattern(candidate);
				boolean localhostPattern = developmentProfile && isLocalhostPortPattern(candidate);
				boolean unrestrictedDevelopmentPattern =
						developmentWildcardOptIn && isValidDevelopmentPattern(candidate);
				if (!vercelWildcard && !projectVercelPattern && !httpsSubdomainPattern
						&& !localhostPattern && !unrestrictedDevelopmentPattern) {
					throw invalidOrigin("app.cors.public-origin-patterns");
				}
				origins.add(candidate);
			} else if (isValidExactOrigin(candidate, developmentProfile)) {
				origins.add(candidate);
			} else {
				throw invalidOrigin("app.cors.public-origin-patterns");
			}
		}
	}

	private static List<String> entries(String raw) {
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		return List.of(raw.split(","));
	}

	private static String normalize(String value) {
		String candidate = value.trim();
		if (candidate.endsWith("/")) {
			return candidate.substring(0, candidate.length() - 1);
		}
		return candidate;
	}

	private static IllegalArgumentException invalidOrigin(String property) {
		return new IllegalArgumentException("Invalid entry in " + property + ".");
	}

	private static boolean isValidExactOrigin(String value, boolean developmentProfile) {
		try {
			URI uri = URI.create(value);
			String scheme = uri.getScheme();
			if (uri.getHost() == null || uri.getRawUserInfo() != null
					|| (uri.getRawPath() != null && !uri.getRawPath().isEmpty())
					|| uri.getRawQuery() != null || uri.getRawFragment() != null
					|| uri.getPort() > 65535) {
				return false;
			}
			if ("https".equalsIgnoreCase(scheme)) {
				return true;
			}
			return developmentProfile && "http".equalsIgnoreCase(scheme)
					&& isLocalhost(uri.getHost());
		} catch (IllegalArgumentException invalidOrigin) {
			return false;
		}
	}

	private static boolean isProjectScopedVercelPattern(String pattern) {
		if (!pattern.regionMatches(true, 0, "https://", 0, "https://".length())) {
			return false;
		}
		String hostPattern = pattern.substring("https://".length());
		int wildcard = hostPattern.indexOf('*');
		if (wildcard <= 0 || wildcard != hostPattern.lastIndexOf('*')
				|| !hostPattern.toLowerCase(Locale.ROOT).endsWith(VERCEL_SUFFIX)
				|| hostPattern.indexOf('/') >= 0 || hostPattern.indexOf(':') >= 0
				|| hostPattern.indexOf('?') >= 0 || hostPattern.indexOf('#') >= 0
				|| hostPattern.indexOf('@') >= 0) {
			return false;
		}
		String projectPrefix = hostPattern.substring(0, wildcard);
		if (!projectPrefix.matches("[A-Za-z0-9][A-Za-z0-9-]*")) {
			return false;
		}
		return isValidExactOrigin("https://" + hostPattern.replace("*", "branch"), false);
	}

	private static boolean isValidHttpsSubdomainPattern(String pattern) {
		if (!pattern.regionMatches(true, 0, "https://*.", 0, "https://*.".length())
				|| pattern.indexOf('*', "https://*.".length()) >= 0) {
			return false;
		}
		String host = pattern.substring("https://*.".length());
		return isValidExactOrigin("https://cors-policy-check." + host, false);
	}

	private static boolean isLocalhostPortPattern(String pattern) {
		return "http://localhost:*".equalsIgnoreCase(pattern)
				|| "http://127.0.0.1:*".equalsIgnoreCase(pattern);
	}

	private static boolean isLocalhost(String host) {
		return "localhost".equalsIgnoreCase(host)
				|| "127.0.0.1".equals(host)
				|| "::1".equals(host);
	}

	private static boolean isValidDevelopmentPattern(String pattern) {
		if ("*".equals(pattern)) {
			return true;
		}
		if (isLocalhostPortPattern(pattern)) {
			return true;
		}
		int schemeSeparator = pattern.indexOf("://");
		if (schemeSeparator < 0) {
			return false;
		}
		String scheme = pattern.substring(0, schemeSeparator);
		String authority = pattern.substring(schemeSeparator + 3);
		if (!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
				|| !authority.startsWith("*.")
				|| authority.indexOf('*', 1) >= 0) {
			return false;
		}
		return isValidExactOrigin(scheme + "://cors-policy-check." + authority.substring(2), true);
	}

	private static CorsConfiguration matcher(List<String> patterns) {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOriginPatterns(patterns);
		return configuration;
	}

	private static boolean matches(CorsConfiguration matcher, String origin) {
		return origin != null && !origin.isBlank() && matcher.checkOrigin(origin) != null;
	}
}
