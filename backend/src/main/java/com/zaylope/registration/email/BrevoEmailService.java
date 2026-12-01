package com.zaylope.registration.email;

import com.zaylope.registration.config.BrevoProperties;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException.Reason;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Transactional email service backed by Brevo's v3 REST API.
 * Never logs API keys, recipient addresses, OTP codes, or message contents.
 */
@Service
public class BrevoEmailService {

	private static final Logger LOGGER = LoggerFactory.getLogger(BrevoEmailService.class);

	private final BrevoProperties properties;
	private final ObjectMapper objectMapper;
	private volatile HttpClient httpClient;

	@Autowired
	public BrevoEmailService(BrevoProperties properties, ObjectMapper objectMapper) {
		this.properties = properties;
		this.objectMapper = Objects.requireNonNullElseGet(objectMapper, ObjectMapper::new);
	}

	public BrevoEmailService(BrevoProperties properties, ObjectMapper objectMapper, HttpClient httpClient) {
		this.properties = properties;
		this.objectMapper = Objects.requireNonNullElseGet(objectMapper, ObjectMapper::new);
		this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
	}

	public boolean isConfigured() {
		return properties != null && properties.isConfigured() && parseEndpointUri() != null;
	}

	public void sendEmail(String toEmail, String subject, String textContent) {
		if (!isConfigured()) {
			throw new VerificationDeliveryUnavailableException(Reason.NOT_CONFIGURED);
		}
		if (toEmail == null || toEmail.isBlank()
				|| subject == null || subject.isBlank()
				|| textContent == null || textContent.isBlank()) {
			throw new IllegalArgumentException("Recipient email, subject, and text content are required.");
		}

		URI endpoint = parseEndpointUri();
		if (endpoint == null) {
			throw new VerificationDeliveryUnavailableException(Reason.NOT_CONFIGURED);
		}

		String payload = buildRequestPayload(toEmail.trim(), subject, textContent);
		HttpRequest request = HttpRequest.newBuilder(endpoint)
				.header("accept", "application/json")
				.header("content-type", "application/json")
				.header("api-key", properties.apiKey())
				.timeout(properties.requestTimeout())
				.POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
				.build();

		try {
			HttpResponse<String> response =
					client().send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			handleResponse(response);
		} catch (VerificationDeliveryUnavailableException failure) {
			throw failure;
		} catch (HttpTimeoutException timeout) {
			LOGGER.warn("Brevo email request timed out after {} ms", properties.requestTimeout().toMillis());
			throw new VerificationDeliveryUnavailableException(Reason.TEMPORARY_UNAVAILABLE);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			LOGGER.warn("Brevo email request was interrupted");
			throw new VerificationDeliveryUnavailableException(Reason.TEMPORARY_UNAVAILABLE);
		} catch (IOException | RuntimeException failure) {
			LOGGER.warn("Brevo email request failed: exceptionType={}", failure.getClass().getSimpleName());
			throw new VerificationDeliveryUnavailableException(Reason.TEMPORARY_UNAVAILABLE);
		}
	}

	private HttpClient client() {
		HttpClient existing = httpClient;
		if (existing != null) {
			return existing;
		}
		synchronized (this) {
			if (httpClient == null) {
				Duration connectTimeout = properties != null
						? properties.connectTimeout()
						: BrevoProperties.DEFAULT_CONNECT_TIMEOUT;
				httpClient = HttpClient.newBuilder()
						.connectTimeout(connectTimeout)
						.followRedirects(HttpClient.Redirect.NEVER)
						.build();
			}
			return httpClient;
		}
	}

	private String buildRequestPayload(String toEmail, String subject, String textContent) {
		Map<String, Object> sender = new LinkedHashMap<>();
		sender.put("name", properties.senderName());
		sender.put("email", properties.senderEmail());

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("sender", sender);
		body.put("to", List.of(Map.of("email", toEmail)));
		body.put("subject", subject);
		body.put("textContent", textContent);

		return objectMapper.writeValueAsString(body);
	}

	private void handleResponse(HttpResponse<String> response) {
		int status = response.statusCode();
		if (status >= 200 && status < 300) {
			String messageId = extractField(response.body(), "messageId");
			LOGGER.info("Brevo email accepted: status={} messageIdPresent={}", status, !messageId.isBlank());
			return;
		}

		String errorCode = sanitizeErrorCode(extractField(response.body(), "code"));
		if (status == 401 || status == 403) {
			LOGGER.warn("Brevo email authentication rejected: status={} errorCode={}", status, errorCode);
			throw new VerificationDeliveryUnavailableException(Reason.PROVIDER_REJECTED);
		}
		if (status == 408 || status == 429 || status >= 500) {
			LOGGER.warn("Brevo email delivery temporarily unavailable: status={} errorCode={}", status, errorCode);
			throw new VerificationDeliveryUnavailableException(Reason.TEMPORARY_UNAVAILABLE);
		}
		if (status >= 400 && status < 500) {
			LOGGER.warn("Brevo email delivery rejected: status={} errorCode={}", status, errorCode);
			throw new VerificationDeliveryUnavailableException(Reason.PROVIDER_REJECTED);
		}

		LOGGER.warn("Brevo email delivery returned unexpected status={}", status);
		throw new VerificationDeliveryUnavailableException(Reason.TEMPORARY_UNAVAILABLE);
	}

	private URI parseEndpointUri() {
		try {
			URI uri = URI.create(properties.apiUrl());
			String scheme = uri.getScheme();
			if (scheme == null || (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme))) {
				return null;
			}
			if (uri.getHost() == null || uri.getHost().isBlank()) {
				return null;
			}
			return uri;
		} catch (IllegalArgumentException invalid) {
			return null;
		}
	}

	private String extractField(String body, String fieldName) {
		if (body == null || body.isBlank()) {
			return "";
		}
		try {
			JsonNode node = objectMapper.readTree(body);
			return node.path(fieldName).asText("");
		} catch (RuntimeException ignored) {
			return "";
		}
	}

	private static String sanitizeErrorCode(String rawCode) {
		if (rawCode == null || rawCode.isBlank()) {
			return "none";
		}
		String sanitized = rawCode.replaceAll("[^A-Za-z0-9_.-]", "");
		return sanitized.isBlank() ? "none" : sanitized;
	}
}
