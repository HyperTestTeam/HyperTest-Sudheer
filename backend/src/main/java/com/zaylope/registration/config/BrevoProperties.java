package com.zaylope.registration.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for Brevo Transactional Email REST API delivery.
 */
@ConfigurationProperties(prefix = "brevo")
public record BrevoProperties(
		String apiUrl,
		String apiKey,
		String senderEmail,
		String senderName,
		Duration connectTimeout,
		Duration requestTimeout) {

	public static final String DEFAULT_API_URL = "https://api.brevo.com/v3/smtp/email";
	public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(5);
	public static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(10);

	public BrevoProperties {
		apiUrl = apiUrl == null || apiUrl.isBlank() ? DEFAULT_API_URL : apiUrl.trim();
		apiKey = apiKey == null ? "" : apiKey.trim();
		senderEmail = senderEmail == null ? "" : senderEmail.trim();
		senderName = senderName == null ? "" : senderName.trim();
		if (connectTimeout == null || connectTimeout.isNegative() || connectTimeout.isZero()) {
			connectTimeout = DEFAULT_CONNECT_TIMEOUT;
		}
		if (requestTimeout == null || requestTimeout.isNegative() || requestTimeout.isZero()) {
			requestTimeout = DEFAULT_REQUEST_TIMEOUT;
		}
	}

	public boolean isConfigured() {
		return !apiUrl.isBlank()
				&& !apiKey.isBlank()
				&& !senderEmail.isBlank()
				&& !senderName.isBlank();
	}

	@Override
	public String toString() {
		return "BrevoProperties[apiUrl=" + apiUrl
				+ ", apiKey=REDACTED"
				+ ", senderEmail=" + senderEmail
				+ ", senderName=" + senderName
				+ ", connectTimeout=" + connectTimeout
				+ ", requestTimeout=" + requestTimeout + "]";
	}
}
